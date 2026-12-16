# FuadMusic v0.1.0 — binary assets

Release-asset uploads are blocked from this build environment (uploads.github.com unreachable with managed credentials), so files are stored as parts in this branch. Reassemble with `cat`, verify with SHA256SUMS.

| File | Reassemble command | SHA-256 |
|---|---|---|
| FuadMusic-standard-arm64-v8a-debug.apk | `cat FuadMusic-standard-arm64-v8a-debug.apk.0* > arm64.apk` | 654d2f3516b7475e28ab... |
| FuadMusic-standard-armeabi-v7a-debug.apk | `cat FuadMusic-standard-armeabi-v7a-debug.apk.0* > armv7.apk` | 79540681b6540c1b9cfa... |
| FuadMusic-standard-universal-debug.apk | `cat FuadMusic-standard-universal-debug.apk.0* > universal.apk` | b95ce3f20a1aeb4349ac... |
| fuadmusic-source.tar.gz | `cat fuadmusic-source.tar.gz.0* > source.tar.gz` | e9f01da8f2140e10c15b... |

Full hashes in SHA256SUMS. APKs: `com.fuadmusic.app.debug` v14.1.0, minSdk 24, targetSdk 37.
