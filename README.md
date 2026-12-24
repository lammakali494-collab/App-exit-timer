# APP EXIT TIMER — Technical README

## 1. Ringkasan Arsitektur

```
MainActivity (Compose UI)
 ├─ DashboardScreen / DashboardViewModel   -> observe Room (Flow) untuk status real-time
 ├─ ConfigScreen / ConfigViewModel         -> daftar aplikasi terinstal (PackageManager), durasi
 └─ DeviceOwnerSetupScreen                 -> instruksi provisioning + status Device Owner

MonitoringForegroundService (Foreground Service, android:foregroundServiceType="specialUse")
 ├─ UsageMonitor          -> UsageStatsManager.queryEvents(), deteksi app masuk/keluar foreground
 ├─ AppTimerRepository    -> Room (checkpoint status per-paket)
 └─ DeviceOwnerManager    -> satu-satunya jalur resmi untuk hard-stop

BootRestoreReceiver -> memulihkan service setelah reboot bila monitoring sebelumnya aktif
ExitTimerDeviceAdminReceiver -> komponen admin yang didaftarkan sebagai Device Owner
```

Loop status per aplikasi (disimpan di `AppTimerEntity.status`):

```
IDLE --(UsageEvents.ACTIVITY_RESUMED)--> COUNTING_DOWN
COUNTING_DOWN --(remaining <= 0)--> [hard stop] --> IDLE
COUNTING_DOWN --(user keluar manual)--> IDLE
* --(pause)--> PAUSED --(resume)--> IDLE
```

Timer berjalan di memori service (`remainingMillis` map, key = packageName), di-checkpoint ke
Room setiap tick agar Dashboard selalu menampilkan sisa waktu terkini dan agar state tidak
hilang total jika service dimatikan paksa oleh sistem (checkpoint terakhir tetap ada di DB,
walau hitungan presisi detik-ke-detik tidak direplay — pada reopen berikutnya timer tetap
dimulai ulang dari `durationMillis` penuh sesuai spesifikasi, bukan dari sisa terakhir).

## 2. Mengenai Force Close — Apa yang Benar-Benar Terjadi

**Tidak ada API publik Android yang memberi otorisasi "force stop aplikasi lain" kepada
aplikasi biasa, termasuk aplikasi Device Owner.** Permission yang mengizinkan hal itu
(`FORCE_STOP_PACKAGES`) berproteksi `signature|privileged` dan hanya dipegang oleh
komponen bertanda tangan platform (mis. Settings, shell ADB). Tidak ada delegasi
`DevicePolicyManager` yang memberikan permission ini ke aplikasi pihak ketiga, Device
Owner sekalipun. Implementasi ini **tidak** berpura-pura memilikinya.

Mekanisme resmi yang benar-benar dipakai:

```kotlin
devicePolicyManager.setPackagesSuspended(adminComponent, arrayOf(packageName), true)
```

Perilaku terverifikasi dari dokumentasi/AOSP:

- Hanya dapat dipanggil oleh Device Owner, Profile Owner, atau pemegang delegasi
  `APPS_CONTROL` / permission `MANAGE_DEVICE_POLICY_APPS_CONTROL` (Android 14+).
- Ketika target sedang berada di foreground dan disuspend, sistem mengevict activity
  stack-nya dan menampilkan layar "app is suspended" atau mengembalikan pengguna ke
  Home — aplikasi target benar-benar keluar dari layar dan tidak dapat berinteraksi.
- **Tidak menjamin proses Linux-nya langsung di-kill.** Proses bisa saja tetap hidup
  singkat dalam keadaan cached/background sebelum direklamasi oleh low-memory killer
  sistem. Ini lebih lemah daripada `kill -9` yang sebenarnya.
- Tidak menyentuh data, cache, atau instalasi APK target.
- Aplikasi yang disuspend tidak bisa dibuka kembali — karena itu service melakukan
  siklus suspend → delay singkat (`releaseDelayMillis`, default 1200ms) → unsuspend,
  supaya pengguna bisa membuka ulang aplikasi tersebut dan memicu siklus countdown
  berikutnya.

Jika perangkat **bukan** Device Owner, `DeviceOwnerManager.hardStopAndReleaseForNextLaunch()`
mengembalikan `false` tanpa melakukan apa pun — tidak ada fallback diam-diam ke
Accessibility Service atau metode lain yang hanya menyembunyikan aplikasi. UI
(`CompatibilityWarningBanner` di Dashboard) menampilkan peringatan ini secara eksplisit
dan permanen sampai Device Owner diaktifkan.

## 3. Provisioning Device Owner (Windows)

Prasyarat: **tidak ada akun apa pun** (Google, dsb.) yang pernah ditambahkan ke profil
pengguna sejak setup/factory reset — provisioning Device Owner akan gagal jika ada akun
aktif.

1. Factory reset perangkat, lewati semua langkah login akun saat setup wizard.
2. Aktifkan Developer Options → USB Debugging.
3. Install Android SDK Platform-Tools, pastikan `adb` ada di PATH.
4. Install APK:
   ```
   adb install app-debug.apk
   ```
5. Jadikan Device Owner:
   ```
   adb shell dpm set-device-owner com.exittimer.app/.admin.ExitTimerDeviceAdminReceiver
   ```
6. Verifikasi:
   ```
   adb shell dpm list-owners
   ```
   Harus menampilkan `com.exittimer.app` sebagai device owner.

## 4. Izin Manual Lainnya

- **Usage Access** (`Settings > Apps > Special access > Usage access`): wajib, karena
  `UsageStatsManager` tidak bisa diminta lewat dialog runtime permission biasa.
  `UsageMonitor.hasUsageAccess()` mengecek ini via `AppOpsManager` sebelum loop monitoring
  dijalankan; jika belum diberikan, notifikasi status akan menampilkan
  "Izin Usage Access belum diberikan" dan loop tidak berjalan (tidak berpura-pura aktif).
- **Notifications** (Android 13+): diminta karena foreground service wajib menampilkan
  notifikasi persisten.

## 5. Kompatibilitas Versi

- `minSdk = 26` (Android 8.0) — batas bawah praktis untuk foreground service API modern
  dan `UsageEvents.Event.ACTIVITY_RESUMED/PAUSED` yang stabil.
- `setPackagesSuspended` tersedia sejak API 24, tetapi perilaku "mengevict foreground
  activity" paling konsisten pada API 28+ (Android 9); pada versi lebih lama perilakunya
  bisa berbeda dan sebaiknya diuji manual per perangkat sebelum diandalkan.
- Device Owner provisioning via `adb shell dpm set-device-owner` memerlukan tidak adanya
  akun pengguna — perilaku ini konsisten di seluruh versi yang didukung tetapi pesan
  error persisnya dapat berbeda antar versi/OEM.
- Pada Android 14+, jalur alternatif (non-Device-Owner) melalui permission
  `MANAGE_DEVICE_POLICY_APPS_CONTROL` ada, tetapi permission tersebut adalah
  **permission tingkat sistem** yang tidak dapat diminta oleh aplikasi biasa dari Play
  Store — tidak diimplementasikan di sini karena akan menjadi klaim kapabilitas palsu
  untuk instalasi non-sistem.

## 6. Verifikasi Fungsional

1. Tambahkan target aplikasi di Config, set durasi 1 menit.
2. START MONITORING di Dashboard.
3. Buka aplikasi target secara normal → status di Dashboard berubah ke `COUNTING_DOWN`.
4. Tunggu hingga 60 detik → aplikasi target harus hilang dari layar (dikembalikan ke
   Home / layar suspended), notifikasi event muncul ("... dihentikan.").
5. Buka kembali aplikasi target → countdown dimulai ulang dari penuh (bukan melanjutkan
   sisa waktu sebelumnya).
6. Cabut Device Owner (`adb shell dpm remove-active-admin ...`) atau uji di perangkat
   tanpa provisioning → banner peringatan kompatibilitas harus tampil, dan notifikasi
   event pada langkah 4 harus berbunyi "gagal menghentikan ... (Device Owner tidak
   aktif)" — bukan pesan sukses palsu.
