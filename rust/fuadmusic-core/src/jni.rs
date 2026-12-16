/*
 * FuadMusic Project (C) 2026
 * Based on Metrolist (C) MetrolistGroup, GPL-3.0 | See git history for contributors
 *
 * JNI bridge for Android. Build for the app's ARM targets with cargo-ndk:
 *
 *   cargo ndk -t arm64-v8a -t armeabi-v7a -o ../androidApp/src/main/jniLibs build --release
 *
 * The Kotlin side then loads "fuadmusic_core" and calls the native methods below.
 */

use jni::objects::{JClass, JLongArray, JString};
use jni::sys::{jlong, jint};
use jni::JNIEnv;

use crate::{plan_eviction, CacheEntry};

/// Native method: com.metrolist.shared.core.FuadMusicCore.planCacheEvictionNative
///
/// Inputs: parallel arrays (ids, sizes, lastUsedMs) and a total byte budget.
/// Output: ids to evict, in caller order, as a jlongArray.
#[no_mangle]
pub extern "system" fn Java_com_metrolist_shared_core_FuadMusicCore_planCacheEvictionNative<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    ids: JLongArray<'a>,
    sizes: JLongArray<'a>,
    last_used_ms: JLongArray<'a>,
    budget_bytes: jlong,
) -> JLongArray<'a> {
    let mut entries: Vec<CacheEntry> = Vec::new();
    let ok = (|| -> Option<()> {
        let n = env.get_array_length(&ids).ok()? as usize;
        let mut id_buf = vec![0i64; n];
        env.get_long_array_region(&ids, 0, &mut id_buf).ok()?;
        let mut size_buf = vec![0i64; n];
        env.get_long_array_region(&sizes, 0, &mut size_buf).ok()?;
        let mut used_buf = vec![0i64; n];
        env.get_long_array_region(&last_used_ms, 0, &mut used_buf).ok()?;
        for i in 0..n {
            entries.push(CacheEntry {
                id: id_buf[i],
                size_bytes: size_buf[i],
                last_used_ms: used_buf[i],
            });
        }
        Some(())
    })();

    let evict_ids = match ok {
        Some(()) => plan_eviction(&entries, budget_bytes).evict,
        None => Vec::new(),
    };

    match env.new_long_array(evict_ids.len() as jint) {
        Ok(out) => {
            if !evict_ids.is_empty() {
                let buf: Vec<jlong> = evict_ids.iter().map(|&v| v as jlong).collect();
                let _ = env.set_long_array_region(&out, 0, &buf);
            }
            out
        }
        Err(_) => unsafe { JLongArray::from_raw(std::ptr::null_mut()) },
    }
}

/// Native method: com.metrolist.shared.core.FuadMusicCore.parseDurationNative
/// Returns total seconds, or -1 when the input is malformed.
#[no_mangle]
pub extern "system" fn Java_com_metrolist_shared_core_FuadMusicCore_parseDurationNative<'a>(
    mut env: JNIEnv<'a>,
    _class: JClass<'a>,
    text: JString<'a>,
) -> jlong {
    let s = match env.get_string(&text) {
        Ok(s) => s,
        Err(_) => return -1,
    };
    crate::parse_duration(&s.to_string_lossy()).unwrap_or(-1)
}

/// Native method: com.metrolist.shared.core.FuadMusicCore.retryBackoffNative
#[no_mangle]
pub extern "system" fn Java_com_metrolist_shared_core_FuadMusicCore_retryBackoffNative(
    _env: JNIEnv<'_>,
    _class: JClass,
    attempt: jint,
    base_ms: jlong,
    max_ms: jlong,
) -> jlong {
    crate::retry_backoff_ms(attempt.max(0) as u32, base_ms, max_ms)
}
