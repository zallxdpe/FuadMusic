/*
 * FuadMusic Project (C) 2026
 * Based on Metrolist (C) MetrolistGroup, GPL-3.0 | See git history for contributors
 *
 * Android bridge to the Rust core crate (rust/fuadmusic-core).
 *
 * The native library is built with cargo-ndk into jniLibs; when the library is
 * absent (e.g. a build without the Rust toolchain) every call falls back to a
 * pure-Kotlin path so the app never crashes on a missing .so.
 */
package com.metrolist.shared.core

object FuadMusicCore {
    val isAvailable: Boolean by lazy {
        runCatching { System.loadLibrary("fuadmusic_core") }.isSuccess
    }

    fun planCacheEviction(
        ids: LongArray,
        sizes: LongArray,
        lastUsedMs: LongArray,
        budgetBytes: Long,
    ): LongArray =
        if (isAvailable) {
            planCacheEvictionNative(ids, sizes, lastUsedMs, budgetBytes)
        } else {
            kotlinPlanEviction(ids, sizes, lastUsedMs, budgetBytes)
        }

    fun parseDuration(text: String): Long =
        if (isAvailable) parseDurationNative(text) else parseDurationKotlin(text)

    fun retryBackoffMs(attempt: Int, baseMs: Long, maxMs: Long): Long =
        if (isAvailable) retryBackoffNative(attempt, baseMs, maxMs) else retryBackoffKotlin(attempt, baseMs, maxMs)

    // Native bindings (implemented in rust/fuadmusic-core/src/jni.rs)
    private external fun planCacheEvictionNative(
        ids: LongArray,
        sizes: LongArray,
        lastUsedMs: LongArray,
        budgetBytes: Long,
    ): LongArray

    private external fun parseDurationNative(text: String): Long

    private external fun retryBackoffNative(
        attempt: Int,
        baseMs: Long,
        maxMs: Long,
    ): Long

    // Pure-Kotlin fallbacks (kept in lockstep with the Rust implementation)

    private fun kotlinPlanEviction(
        ids: LongArray,
        sizes: LongArray,
        lastUsedMs: LongArray,
        budgetBytes: Long,
    ): LongArray {
        if (budgetBytes <= 0) return ids.copyOf()
        data class E(val id: Long, val size: Long, val used: Long)
        val order = ids.mapIndexed { i, id -> E(id, sizes.getOrElse(i) { 0 }, lastUsedMs.getOrElse(i) { 0 }) }
            .sortedWith(compareByDescending<E> { it.used }.thenBy { it.id })
        val evict = mutableListOf<Long>()
        var kept = 0L
        for (e in order) {
            if (kept + e.size <= budgetBytes) kept += e.size else evict += e.id
        }
        return evict.toLongArray()
    }

    private fun parseDurationKotlin(text: String): Long {
        val parts = text.trim().split(':')
        if (text.isBlank() || parts.any { it.isBlank() }) return -1
        var total = 0L
        parts.forEachIndexed { i, part ->
            val v = part.trim().toLongOrNull() ?: return -1
            if (v < 0 || (i > 0 && v >= 60)) return -1
            total = total * 60 + v
        }
        return total
    }

    private fun retryBackoffKotlin(attempt: Int, baseMs: Long, maxMs: Long): Long {
        val base = if (baseMs <= 0) 1L else baseMs
        val max = if (maxMs < base) base else maxMs
        var wait = base
        repeat(attempt.coerceIn(0, 62)) {
            wait = if (wait <= max / 2) wait * 2 else return max
        }
        return wait.coerceAtMost(max)
    }
}
