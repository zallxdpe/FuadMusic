# FuadMusic

FuadMusic is a music player for Android, based on [Metrolist](https://github.com/metrolistgroup/metrolist) (Kotlin Multiplatform + Compose Multiplatform).

## What changed vs upstream Metrolist

- **Rebrand** to FuadMusic (`com.fuadmusic.app` on Android, `com.fuadmusic.app` bundle id on iOS).
- **Liquid glass** player background style (blurred artwork, translucent glass gradient, animated specular highlight).
- **Music alarm** on Android: schedule an exact alarm that starts playback of the last queue (hour/minute/repeat settings, survives reboot).
- **Rust core** (`rust/fuadmusic-core`): budgeted LRU cache eviction planner, duration parsing, retry backoff — wired through JNI on Android with a pure-Kotlin fallback.
- Performance-oriented release profile for the Rust core (LTO fat, codegen-units=1, panic=abort, strip).

## Status (v0.1.0)

- Android debug APK built and verified (`com.fuadmusic.app.debug`, minSdk 24, targetSdk 37, ARM64/ARMv7/x86/x86_64).
- Rust core: `cargo test` 6/6 passed; release build ~354 KB (host build).
- iOS: source tree is rebranded and ready, but building/signing requires macOS + Xcode (see `fuadmusic-plan.md`).

## Building

See `fuadmusic-plan.md` for full build steps (Android SDK 37.2 + NDK 30.0.16248370 + CMake 4.1.2; JDK 25).

## License

This project is licensed under **GPL-3.0**.

Based on [Metrolist](https://github.com/metrolistgroup/metrolist) by MetrolistGroup — all original credits apply.
