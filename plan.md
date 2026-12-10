# Plan Implementasi: Spy-der-Watch Android (Opsi B — 100% Standalone Native)

Dokumen ini adalah rencana teknis lengkap untuk membangun aplikasi Android native **Spy-der-Watch Bandung** (`.apk`) yang **100% mandiri tanpa ketergantungan server backend**, siap di-build secara lokal maupun otomatis via **GitHub Actions**, dan dapat langsung diunduh serta diinstal oleh pengguna melalui **GitHub Releases**.

---

## 1. Visi & Arsitektur Sistem

```text
┌─────────────────────────────────────────────────────────────────────────┐
│             SPY-DER-WATCH ANDROID (.apk — Standalone Native)            │
│             Package: com.spyderwatch.bandung | MinSDK 26 (Android 8+)   │
├─────────────────────────────────────────────────────────────────────────┤
│  [Presentation Layer — Jetpack Compose (Spider-Watch Dark Comic UI)]    │
│   ├── Dashboard / Split Screen (Video + Peta / Daftar CCTV)             │
│   ├── Live CCTV Player + 0-Delay Canvas Overlay + Virtual Counting Line │
│   ├── Peta 436 CCTV (OSMDroid OpenStreetMap + Marker Clustering)        │
│   ├── Traffic Analytics & Line-Crossing Flow Sheet                      │
│   └── Security Governance Center (17 Kontrol NIST SP 800-53 / ISO)      │
├─────────────────────────────────────────────────────────────────────────┤
│  [Core Engines — Berjalan 100% Lokal di Perangkat Android]              │
│   ├── Stream Engine    : Media3 ExoPlayer + Custom OkHttpClient         │
│   │                      • Inject Header Referer & Origin               │
│   │                      • Custom SSL TrustManager khusus host          │
│   │                        pelindung.bandung.go.id:3443 & :8443         │
│   │                      • Tanpa Backend Proxy!                         │
│   ├── Edge AI Engine   : ONNX Runtime Mobile (best_mobile_fp16.onnx)    │
│   │                      • Akselerasi NNAPI / XNNPACK / GPU             │
│   │                      • 4 Kelas: bus, car, motorcycle, truck         │
│   │                      • CLAHE / Brightness Adaptive Pre-processing   │
│   │                      • ByteTrack-Lite + 2D Line-Crossing Geometry   │
│   ├── Media Recorder   : Rekaman .mp4 (Mode Murni & Mode AI HUD)        │
│   │                      • MediaStore (Galeri HP) + SHA-256 Hash        │
│   └── Local Security   : Room SQLite (Hash-Chained Audit Log),          │
│                          Biometric/PIN MFA, Media Hash Verifier         │
├─────────────────────────────────────────────────────────────────────────┤
│  [Optional Hybrid Mode]                                                 │
│   └── Pengaturan "Remote GPU Server URL" (opsional jika ingin           │
│       menyambung ke backend FastAPI PC/Cloud untuk mode MJPEG Server)   │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## 2. Hasil Audit Environment Lokal (Windows)

Hasil pemeriksaan otomatis pada mesin pengembangan saat ini:

| Komponen | Status Saat Ini | Kebutuhan Proyek Android | Tindakan |
| :--- | :--- | :--- | :--- |
| **Git** | `[OK]` Terpasang | Push & GitHub Actions | Tidak perlu tindakan |
| **Python 3.13 / 3.14** | `[OK]` Terpasang (`backend/venv`) | Ekspor `best.pt` → `best_mobile_fp16.onnx` | Siap pakai |
| **Winget & Chocolatey** | `[OK]` Terpasang | Instalasi tool Windows | Siap pakai |
| **JDK (`java` / `javac`)** | `[PERLU UPDATE]` Hanya ada OpenJDK **25.0.2** di folder NetBeans (tidak di `PATH`) | **JDK 17 (LTS)** atau **JDK 21 (LTS)** — Android Gradle Plugin 8.x belum mendukung JDK 25 | **Install JDK 17 LTS** |
| **Android CLI (`android`)** | `[MISSING]` Belum terpasang | Manajemen SDK, create/build/run/emulator | **Install Android CLI** |
| **Android SDK & `adb`** | `[MISSING]` Belum terpasang (`ANDROID_HOME` kosong) | `platform-tools`, `platforms;android-35`, `build-tools;35.0.0` | **Install via `android sdk` / Android Studio** |
| **Android Studio** *(Opsional)* | `[MISSING]` Belum terpasang | GUI IDE + Emulator Manager (opsional jika pakai CLI + GitHub Actions) | Opsional |
| **GitHub CLI (`gh`)** *(Opsional)* | `[MISSING]` Belum terpasang | Membuat Release / cek workflow dari terminal | Opsional |

> **Catatan Penting**: Jika Anda **tidak ingin menginstal Android SDK lokal yang berat** di laptop, proyek ini tetap bisa di-compile menjadi `.apk` secara gratis dan otomatis di cloud menggunakan **GitHub Actions** (Fase 7). Namun untuk testing langsung di HP via kabel USB (`adb`) atau Emulator, instalasi JDK 17 + Android CLI + Android SDK di bawah ini sangat disarankan.

---

## 3. Panduan Instalasi Manual Environment (Windows PowerShell)

Jalankan perintah berikut secara berurutan di **PowerShell (Run as Administrator)**:

```powershell
# 1. Install Eclipse Temurin JDK 17 LTS (resmi direkomendasikan untuk Android Gradle Plugin 8.x)
winget install --id EclipseAdoptium.Temurin.17.JDK -e

# 2. Install Google Android CLI (untuk mengelola Android SDK, emulator, & run ke HP)
curl.exe -fsSL https://dl.google.com/android/cli/latest/windows_x86_64/install.cmd -o "$env:TEMP\install-android-cli.cmd"
& "$env:TEMP\install-android-cli.cmd"

# 3. (Opsional) Install GitHub CLI untuk pantau build & release APK dari terminal
winget install --id GitHub.cli -e

# 4. (Opsional - jika ingin IDE visual & Emulator lengkap) Install Android Studio
winget install --id Google.AndroidStudio -e
```

Setelah instalasi selesai, **tutup dan buka ulang PowerShell**, lalu set `JAVA_HOME` & instal komponen SDK dasar:

```powershell
# Arahkan JAVA_HOME ke JDK 17 (sesuaikan nama folder persis di C:\Program Files\Eclipse Adoptium\)
$jdk17 = (Get-ChildItem "C:\Program Files\Eclipse Adoptium\jdk-17*" | Select-Object -First 1).FullName
[Environment]::SetEnvironmentVariable("JAVA_HOME", $jdk17, "User")

# Install Android SDK components via android CLI
android sdk install platform-tools platforms/android-35 build-tools/35.0.0

# Verifikasi seluruh environment
java -version
android info
adb version
```

---

## 4. Struktur Folder `android-app/`

```text
android-app/
├── .gitignore
├── README.md
├── build.gradle.kts                      # Root Gradle config (AGP, Kotlin, KSP)
├── settings.gradle.kts                   # Project module settings
├── gradle.properties                     # JVM heap & AndroidX flags
├── gradle/
│   ├── libs.versions.toml                # Version Catalog terpusat
│   └── wrapper/
│       └── gradle-wrapper.properties     # Gradle 8.10.2 wrapper config
└── app/
    ├── build.gradle.kts                  # App dependencies (Compose, Media3, OkHttp, ONNX, OSM, Room)
    ├── proguard-rules.pro                # Keep rules untuk ONNX Runtime & JSON serialization
    └── src/main/
        ├── AndroidManifest.xml           # Permissions (INTERNET, NETWORK_STATE, MEDIA)
        ├── assets/
        │   ├── cctv_bandung.json         # Bundled 436 CCTV dataset (siap offline boot)
        │   └── models/                   # Tempat model best_mobile_fp16.onnx (~15-22 MB)
        ├── res/
        │   └── xml/
        │       └── network_security_config.xml
        └── java/com/spyderwatch/bandung/
            ├── MainActivity.kt           # Entry point Compose
            ├── SpyderWatchApp.kt         # Application class & DI container ringan
            ├── data/
            │   ├── model/                # CCTVItem, DetectionBox, CountingLineStats, AuditEvent
            │   ├── local/                # Room DB (FavoriteDao, AuditLogDao), AssetLoader
            │   └── network/              # PelindungHttpClient (Custom SSL 3443/8443 + Headers) & SyncService
            ├── player/                   # Media3 ExoPlayer HLS Manager + Frame Extractor
            ├── ai/
            │   ├── VehicleDetector.kt    # ONNX Runtime Mobile (YOLOv8 pre/post-process + NMS)
            │   ├── ByteTrackLite.kt      # Multi-object tracker (IoU + velocity smoothing)
            │   └── LineCrossingEngine.kt # 2D Geometry (ccw, segmentsIntersect, pointSide A/B)
            ├── recorder/                 # MP4 Video Recorder (Murni / AI HUD) + SHA-256 Hasher
            ├── security/                 # 17 NIST/ISO Controls, Hash-Chain Verifier, Biometric/PIN
            └── ui/
                ├── theme/                # Spider-Watch Dark Comic Theme (#060913, #e11d48, #f59e0b, #38bdf8)
                ├── components/           # VideoViewport, BoundingBoxCanvas, CountingLineHud, CameraCard
                └── screens/              # MainScreen (Video/Map/List), AnalyticsSheet, SecurityScreen, SettingsScreen
```

---

## 5. Rencana Implementasi Bertahap (7 Fase)

### Fase 1: Fondasi Proyek, Tema UI & Dataset 436 CCTV
- [x] Scaffold folder `android-app/` dengan konfigurasi Gradle Version Catalog (`libs.versions.toml`).
- [x] Salin dataset `cctv_bandung.json` (436 kamera, bebas hardcoded `OFFLINE`) ke `android-app/app/src/main/assets/`.
- [x] Implementasi `MainActivity`, navigasi bottom bar (Monitor, Peta 436, Daftar, Keamanan).
- [x] Implementasi **Spider-Watch Dark Comic Theme** (slate-navy `#060913` / `#0b1120`, spider-crimson `#e11d48`, amber `#f59e0b`, electric blue `#38bdf8`, border tegas).
- [x] Implementasi Room Database untuk **Favorit** (persisten) dan loader JSON + pencarian real-time + quick chips koridor (`Alun-Alun`, `Braga`, `Dago`, `Asia Afrika`, `Borma`, `Laswi`, `Pasteur`).

### Fase 2: Native Live HLS Stream Engine (Tanpa Backend Proxy)
- [x] **Prinsip Zero Hardcoded OFFLINE**:
  - Aplikasi Android memuat daftar kamera langsung secara live dari `https://pelindung.bandung.go.id:8443/api/cek` (dengan fallback `assets/cctv_bandung.json` bila offline).
  - **Tidak ada kamera yang di-set mati (`OFFLINE`) secara statis.** Semua kamera awalnya berstatus `SIAP / LIVE` dan **selalu dicoba diputar** saat dipilih pengguna.
  - Status berubah menjadi **Layanan Tidak Tersedia (`UNAVAILABLE`)** *hanya* ketika koneksi stream `.m3u8` benar-benar gagal (HTTP 404/502/503/timeout) atau saat pengecekan live mendeteksi stream tidak merespons, dengan tombol *Coba Lagi* yang selalu mencoba koneksi ulang secara nyata.
- [x] **Smart URL & Coordinate Normalizer** (menangani seluruh anomali data resmi `/api/cek`):
  - Perbaiki typo `https:/` → `https://` (mis. `SOETA-KIRCON 01–04`, `SOETA-BUBAT 03`, `TAMBLONG 01`).
  - Handle spasi dalam URL (encode `%20` + fallback tanpa spasi, mis. `Alunalunujungberung .m3u8`).
  - Dukung `.m3u` maupun `.m3u8` (mis. `samsat.m3u`) dan URL dengan/tanpa port `:3443`.
  - Trim spasi pada `lat`/`lng` (mis. `" 107.6167..."`) & fallback koordinat Bandung jika `lat`/`lng` kosong (mis. `CCTV TPS Tegalega 03`).
- [x] Buat `PelindungHttpClient` berbasis **OkHttp 4** dengan:
  - Interceptor header wajib: `Referer: https://pelindung.bandung.go.id/`, `Origin`, dan `User-Agent`.
  - Custom `SSLSocketFactory` & `HostnameVerifier` yang **hanya mengizinkan self-signed cert untuk host `pelindung.bandung.go.id`** (tetap aman untuk domain lain).
- [x] Integrasikan **Media3 ExoPlayer (`media3-exoplayer-hls` + `media3-datasource-okhttp`)** dengan `TextureView` agar frame video dapat diambil langsung untuk AI.
- [x] Implementasi fungsi **Cek Ketersediaan Live & Fallback URL Otomatis** secara paralel langsung dari HP.

### Fase 3: Peta Interaktif OpenStreetMap (436 Titik CCTV)
- [x] Integrasikan **OSMDroid** (100% gratis, tanpa API key Google Maps) dengan peta interaktif Kota Bandung.
- [x] Tampilkan 436 marker kamera dengan warna status (`LIVE` hijau, `SIAP` biru, `TIDAK TERSEDIA` merah, `FAVORIT` emas).
- [x] Tap marker → tampilkan bottom card preview kamera → tombol *"Tonton Live & Analisa AI On-Device"*.

### Fase 4: On-Device Edge AI Engine (YOLOv8 + ByteTrack + Line-Crossing)
- [x] Konversi `backend/best.onnx` (42.68 MB) ke **`best_mobile.onnx`** (QUInt8 quantized, FP32 I/O 640×640, ukuran **10.96 MB — 74.3% lebih hemat**) dan letakkan di `app/src/main/assets/models/`.
- [x] Implementasi `VehicleDetector.kt` dengan **ONNX Runtime Android** + dukungan akselerasi **NNAPI / XNNPACK**.
- [x] Implementasi `ByteTrackLite.kt` (pelacakan ID persisten 2-tahap antar frame).
- [x] Porting algoritma geometri 2D dari `backend/vision.py` ke `LineCrossingEngine.kt` (`ccw`, `segmentsIntersect`, `pointSide`, Arah A Masuk vs Arah B Keluar, Zero Duplicate Count).
- [x] Render **0-Delay Compose `Canvas` Overlay** langsung di atas `TextureView`:
  - Bounding box per kategori + warna hijau zamrud (`✓`) saat melintasi garis.
  - Garis hitung virtual interaktif + slider posisi 25%–80% + tombol reset counter.
  - Badge klasifikasi kepadatan (`Kosong` 0–5, `Normal` 6–15, `Macet` >15).

### Fase 5: Perekaman Video CCTV Lokal (`.mp4`) & SHA-256
- [x] Fitur rekam stream live ke `.mp4` (`MediaCodec` H.264 + `MediaMuxer`) dengan 2 pilihan: **Mode Murni** dan **Mode AI + HUD** (box, garis hitung, timestamp).
- [x] Simpan otomatis ke Galeri Android (`MediaStore.Video`, folder `Movies/SpyderWatch`).
- [x] Hitung hash kriptografi **SHA-256** secara otomatis setelah rekaman selesai dan simpan ke Audit Log lokal.

### Fase 6: Tata Kelola Keamanan Siber (NIST SP 800-53 / ISO 27001)
- [x] Layar **Security Governance** versi mobile:
  - **17 Kontrol Keamanan** lengkap (Technical 4, Operational 9, Management 4).
  - **Audit & Accountability (AU)**: Hash-chained audit log di Room SQLite + verifikasi integritas rantai hash SHA-256.
  - **Media Protection (MP)**: Verifikator file rekaman `.mp4` berbasis SHA-256.
  - **Incident Response (IR)**: Form lapor & penyelesaian insiden lokal.

### Fase 7: CI/CD Otomatis GitHub Actions & Distribusi `.apk` di GitHub Releases
- [x] Tambahkan `.github/workflows/build-android-apk.yml`:
  - Trigger pada push tag `android-v*` / `v*`, push `android-app/**`, atau `workflow_dispatch`.
  - Setup JDK 17 + Gradle Cache + JUnit tests + build `.apk` + checksum `.sha256`.
  - Signing APK otomatis via GitHub Secrets (`ANDROID_KEYSTORE_BASE64`, dll.) dengan fallback APK siap-install.
  - Upload otomatis file **`Spy-der-Watch-Bandung.apk`** ke **GitHub Releases** & Artifacts.
- [x] Update `README.md` root dengan panduan download & build Android `.apk`.

---

## 6. Strategi Verifikasi & Pengujian

1. **Unit Test Kotlin (`./gradlew test`)**:
   - Uji `LineCrossingEngine` (lintasan Arah A, Arah B, Zero Duplicate Count, reset counter).
   - Uji `VehicleDetector` NMS & mapping 4 kelas (`bus`, `car`, `motorcycle`, `truck`).
   - Uji `AuditLogChain` SHA-256 integrity verification.
2. **Build Verification (`./gradlew assembleDebug` / `assembleRelease`)**:
   - Pastikan kompilasi lokal maupun GitHub Actions menghasilkan `.apk` valid tanpa error ProGuard/R8.
3. **Device / Emulator Testing**:
   - Verifikasi live stream HLS dari `pelindung.bandung.go.id:3443` berputar lancar tanpa backend.
   - Ukur FPS inferensi On-Device AI (`best_mobile_fp16.onnx`) & verifikasi overlay 0-delay.
   - Uji unduh & install `.apk` dari halaman GitHub Releases di HP Android fisik.
