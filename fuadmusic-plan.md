# FuadMusic — Rebrand & Recode Plan / Status

Repo kerja: `~/fuadmusic` (clone `metrolistgroup/metrolist`, branch `main`, GPL-3.0 tetap dipertahankan dengan atribusi `MetrolistGroup`).
Tanggal status: 2026-12-16.

## 1. Arsitektur (hasil evaluasi)

Metrolist ternyata **bukan Flutter** — ini **Kotlin Multiplatform + Compose Multiplatform** (Kotlin 2.5.x, AGP 9.x, compileSdk 37) dengan modul `androidApp`, `iosApp`, `desktopApp`, `shared`, `opusDecoder` (C/NDK).

Karena UI-nya sudah Compose Multiplatform (bukan Dart), **rewrite total ke Rust tidak realistis** dan akan menghilangkan semua yang sudah ada. Pendekatan pragmatis yang dipakai:

- **UI tetap Compose Multiplatform** (satu kode untuk Android + iOS + desktop) → pengganti natural "liquid glass".
- **Rust core (`rust/fuadmusic-core`)** untuk logika panas/performance-critical: perencana eviksi cache audio offline (LRU + budget), parsing durasi, retry backoff. Dihubungkan via **JNI (Android)** dan siap **C FFI (iOS)**; ada fallback Kotlin murni dengan logika identik bila `.so` belum dibundel.
- Optimisasi: LTO fat, `codegen-units=1`, `panic=abort`, `strip` untuk Rust; binary release ~354 KB.

**Trade-off utama:** migration Rust penuh = risiko tinggi + fitur YouTube Music ( Innertube, Potoken, cast, listen-together ) hilang; Rust-core-via-FFI = performa di hot path tanpa mengorbankan fitur. Dipilih opsi kedua.

## 2. Yang sudah dikerjakan

### 2.1 Rebrand (selesai)
- Nama aplikasi **FuadMusic** di semua locale strings, Android manifest/theme (`Theme.FuadMusic`), iOS plist.
- `applicationId` → `com.fuadmusic.app`; iOS bundle id → `com.fuadmusic.app` (+ `.widget`).
- `rootProject.name = "FuadMusic"`, Sentry DSN agent `com.fuadmusic.app`.
- Namespace Kotlin internal (`com.metrolist.*`) sengaja tidak di-refactor massal (risiko build terlalu besar; tidak user-visible).
- Lisensi: GPL-3.0 dipertahankan, attribution `MetrolistGroup` ada di menu + `credits_license_desc` menyebut FuadMusic based on Metrolist.

### 2.2 Liquid glass UI (selesai, belum ter-compile verifikasi)
- `PlayerBackgroundStyle.LIQUID_GLASS` baru di `shared/settings/SettingEnums.kt`.
- Komponen baru `shared/ui/components/LiquidGlassBackground.kt`: artwork blur + overlay kaca (gradient translusen + specular highlight bergerak + scrim legibilitas).
- Dihubungkan ke seluruh `when` ekshaustif: `PlayerScreen.kt`, `PlayerArtworkBackground.kt` (2 lokasi), `LyricsView.kt`, pilihan pengaturan di `AppearanceSettingsRegistration.kt`, string `liquid_glass`.

### 2.3 Alarm musik (selesai di Android; iOS: OUT OF SCOPE — di-drop atas keputusan pemilik, 2026-12-16)
- Shared settings: `alarmEnabled`, `alarmHour`, `alarmMinute`, `alarmRepeatDays` (bitmask Sen=bit0 … Min=bit6; 0 = sekali).
- UI pengaturan: grup "Music alarm" di halaman Playback (switch, slider jam/menit, repeat sekali/harian/hari kerja/weekend) — Android saja.
- Android: `MusicAlarmScheduler` (AlarmManager `setAlarmClock`, fallback `setWindow` bila izin exact alarm ditolak), `MusicAlarmReceiver` (fire/reschedule, `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`), reschedule saat app start, `MusicService.ACTION_START_ALARM_PLAYBACK` memutar queue persist terakhir.
- Manifest: `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED` + receiver terdaftar.
- Interpretasi "sup al arm" = alarm musik (alarm memutar musik terakhir yang diputar). Kalau maksudnya alarm/timer biasa, bilang saja — tinggal disesuaikan.

### 2.4 Rust core (selesai & teruji)
- `rust/fuadmusic-core`: eviksi cache LRU ber-budget, parse/format durasi, retry backoff. **6 unit test lulus** (`cargo test`), release build lulus.
- `src/jni.rs`: binding JNI siap untuk `com.metrolist.shared.core.FuadMusicCore` (planCacheEvictionNative, parseDurationNative, retryBackoffNative).
- Kotlin bridge `shared/androidMain/.../core/FuadMusicCore.kt` dengan fallback murni Kotlin bila `.so` belum ada.

## 3. Status build (jujur)

| Target | Status |
|---|---|
| Rust core (`cargo test` + `cargo build --release`) | ✅ lulus di cloud (Rust 1.100.1) |
| Rebrand + kode fitur | ✅ ditulis, tapi **belum diverifikasi kompilasi Kotlin** |
| Android APK | ❌ belum dibangun di cloud — butuh JDK 25 (sudah terpasang di `/opt/jdk25`), Android SDK + build-tools + NDK 30; disk/带宽 cloud kurang (butuh ~6-8 GB). Ada 1 upaya `gradlew :shared:compileCommonMainKotlinMetadata` yang terputus (unduhan Gradle 9.9.3 + deps). |
| iOS | ⛔ OUT OF SCOPE — pengembangan iOS dihentikan atas keputusan pemilik (16 Des 2026). Tidak ada build/target iOS yang dipelihara. |

**Risiko yang harus diverifikasi manusia:** semua edit Kotlin belum melewati compiler — lakukan `./gradlew :shared:compileCommonMainKotlinMetadata` lalu `./gradlew :androidApp:assembleDebug` di mesin lokal.

## 4. Langkah lanjut untuk manusia

1. **Build Android (lokal):** pasang Android SDK 37 + NDK 30, JDK 25, lalu:
   - `./gradlew :androidApp:assembleDebug` → uji APK.
2. **Bundel Rust ke APK:**
   - `cargo ndk -t arm64-v8a -t armeabi-v7a -o androidApp/src/main/jniLibs build --release` (dari `rust/`), tambahkan task Gradle yang menjalankannya sebelum assemble.
3. **Build iOS (butuh Mac):**
   - `rustup target add aarch64-apple-ios` lalu buat `FuadMusicCore.xcframework`, tambahkan ke Xcode project.
   - Bundel id sudah `com.fuadmusic.app` — tinggal signing team + provisioning di Xcode.
   - Alarm iOS: implementasikan `UNUserNotificationCenter` trigger + deep-start playback (scaffold belum ada di Swift).
4. **Ikon final:** masih pakai ikon placeholder Metrolist — perlu desain ikon FuadMusic (adaptive icon Android + asset catalog iOS).
5. **Verifikasi UI liquid glass:** buka Player → Appearance → Player background → "Liquid glass".

## 5. Struktur penting

- `shared/src/commonMain/kotlin/com/metrolist/shared/ui/components/LiquidGlassBackground.kt` — komponen glass.
- `shared/src/androidMain/kotlin/com/metrolist/shared/core/FuadMusicCore.kt` — bridge Rust.
- `androidApp/src/main/kotlin/com/metrolist/android/alarm/MusicAlarmReceiver.kt` — scheduler + receiver alarm.
- `rust/fuadmusic-core/` — Rust core (tests + JNI).
