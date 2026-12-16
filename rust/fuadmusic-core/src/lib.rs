/*
 * FuadMusic Project (C) 2026
 * Based on Metrolist (C) MetrolistGroup, GPL-3.0 | See git history for contributors
 *
 * FuadMusic performance core: pure, allocation-light logic hot paths that the
 * Compose Multiplatform app calls through JNI (Android) / C FFI (iOS).
 *
 * Included:
 *  - cache eviction planner (bounded offline audio cache, LRU + total-size budget)
 *  - duration parsing/formatting ("1:23:45" <-> seconds) used by queue/lyrics
 *  - retry backoff planner (exponential + jitter-free determinism for tests)
 */

#[cfg(not(target_family = "wasm"))]
mod jni;

/// A single cached entry the eviction planner reasons about.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct CacheEntry {
    pub id: i64,
    /// Size of the entry in bytes (must not overflow budget math).
    pub size_bytes: i64,
    /// Monotonic-ish last-use timestamp in milliseconds.
    pub last_used_ms: i64,
}

impl CacheEntry {
    #[inline]
    fn priority_key(&self) -> (i64, i64) {
        (self.last_used_ms, self.id)
    }
}

/// Result of planning an eviction pass.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct EvictionPlan {
    /// IDs that must be removed to bring the cache back within budget.
    pub evict: Vec<i64>,
    /// IDs that stay (kept entries, in input order).
    pub keep: Vec<i64>,
    /// Total bytes of kept entries.
    pub kept_bytes: i64,
}

/// Plan which cached entries to evict to satisfy `budget_bytes`, evicting
/// least-recently-used (ties broken by ascending id) first.
///
/// Entries larger than the entire budget are always evicted, and the algorithm
/// runs in O(n log n) with no heap allocation per entry.
pub fn plan_eviction(entries: &[CacheEntry], budget_bytes: i64) -> EvictionPlan {
    if budget_bytes <= 0 {
        return EvictionPlan {
            evict: entries.iter().map(|e| e.id).collect(),
            keep: Vec::new(),
            kept_bytes: 0,
        };
    }

    // Descending by last_used (newest first); recency ties keep the smaller id.
    let mut order: Vec<(i64, i64, i64)> = entries
        .iter()
        .map(|e| (e.last_used_ms, e.id, e.size_bytes))
        .collect();
    order.sort_unstable_by(|a, b| b.0.cmp(&a.0).then(a.1.cmp(&b.1)));

    let mut evict: Vec<i64> = Vec::with_capacity(entries.len());
    let mut keep: Vec<i64> = Vec::with_capacity(entries.len());
    let mut kept_bytes: i64 = 0;

    for &(_last_used, id, size) in &order {
        if kept_bytes + size <= budget_bytes {
            keep.push(id);
            kept_bytes += size;
        } else {
            evict.push(id);
        }
    }
    // Keep output order stable w.r.t. caller-provided order.
    let evict_set: std::collections::HashSet<i64> = evict.iter().copied().collect();
    let keep = entries
        .iter()
        .filter(|e| !evict_set.contains(&e.id))
        .map(|e| e.id)
        .collect();

    EvictionPlan { evict, keep, kept_bytes }
}

/// Parse "h:mm:ss" / "m:ss" / plain seconds into total seconds. Returns `None`
/// on malformed input. This mirrors the player's duration display logic.
pub fn parse_duration(text: &str) -> Option<i64> {
    let text = text.trim();
    if text.is_empty() {
        return None;
    }
    let mut total: i64 = 0;
    let mut seen_any = false;
    for part in text.split(':') {
        let part = part.trim();
        if part.is_empty() {
            return None;
        }
        let value: i64 = part.parse().ok()?;
        if value < 0 {
            return None;
        }
        if seen_any && value >= 60 {
            return None;
        }
        total = total.checked_mul(60)?.checked_add(value)?;
        seen_any = true;
    }
    if seen_any { Some(total) } else { None }
}

/// Format seconds as "h:mm:ss" (hours omitted when zero).
pub fn format_duration(total_seconds: i64) -> String {
    if total_seconds < 0 {
        return String::new();
    }
    let h = total_seconds / 3600;
    let m = (total_seconds % 3600) / 60;
    let s = total_seconds % 60;
    if h > 0 {
        format!("{}:{:02}:{:02}", h, m, s)
    } else {
        format!("{}:{:02}", m, s)
    }
}

/// Exponential retry backoff: attempt n (0-based) waits
/// `min(base_ms * 2^n, max_ms)` milliseconds. Deterministic (no jitter) so
/// schedulers remain testable; callers may add jitter on top.
#[inline]
pub fn retry_backoff_ms(attempt: u32, base_ms: i64, max_ms: i64) -> i64 {
    let base = if base_ms <= 0 { 1 } else { base_ms };
    let max = if max_ms < base { base } else { max_ms };
    let mut wait = base;
    for _ in 0..attempt.min(62) {
        wait = match wait.checked_mul(2) {
            Some(v) if v <= max => v,
            _ => return max,
        };
    }
    wait.min(max)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn entry(id: i64, size: i64, last_used: i64) -> CacheEntry {
        CacheEntry { id, size_bytes: size, last_used_ms: last_used }
    }

    #[test]
    fn eviction_respects_budget_lru_order() {
        let entries = [entry(1, 100, 5), entry(2, 100, 1), entry(3, 100, 3), entry(4, 50, 2)];
        let plan = plan_eviction(&entries, 250);
        assert_eq!(plan.keep, vec![1, 3, 4]);
        assert_eq!(plan.evict, vec![2]);
        assert_eq!(plan.kept_bytes, 250);
    }

    #[test]
    fn eviction_evicts_oversized_entry() {
        let entries = [entry(1, 500, 10)];
        let plan = plan_eviction(&entries, 100);
        assert!(plan.keep.is_empty());
        assert_eq!(plan.evict, vec![1]);
    }

    #[test]
    fn eviction_zero_budget_evicts_all() {
        let entries = [entry(1, 10, 1), entry(2, 20, 2)];
        let plan = plan_eviction(&entries, 0);
        assert_eq!(plan.evict, vec![1, 2]);
    }

    #[test]
    fn eviction_tie_breaks_by_id() {
        let entries = [entry(7, 10, 100), entry(3, 10, 100)];
        let plan = plan_eviction(&entries, 10);
        assert_eq!(plan.keep, vec![3]);
        assert_eq!(plan.evict, vec![7]);
    }

    #[test]
    fn duration_roundtrip() {
        assert_eq!(parse_duration("3:04"), Some(184));
        assert_eq!(parse_duration("1:02:03"), Some(3723));
        assert_eq!(parse_duration("45"), Some(45));
        assert_eq!(parse_duration("m:ss"), None);
        assert_eq!(parse_duration("1:99"), None);
        assert_eq!(parse_duration(""), None);
        assert_eq!(format_duration(3723), "1:02:03");
        assert_eq!(format_duration(184), "3:04");
    }

    #[test]
    fn backoff_grows_and_caps() {
        assert_eq!(retry_backoff_ms(0, 500, 8000), 500);
        assert_eq!(retry_backoff_ms(1, 500, 8000), 1000);
        assert_eq!(retry_backoff_ms(4, 500, 8000), 8000);
        assert_eq!(retry_backoff_ms(10, 500, 8000), 8000);
    }
}
