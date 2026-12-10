# Spy-der-Watch Bandung — Android Native App

Aplikasi Android native (**Kotlin + Jetpack Compose**) 100% standalone untuk memantau **436 Live CCTV Kota Bandung**, deteksi kendaraan **On-Device AI (YOLOv8 ONNX Runtime)**, penghitung arus lalu lintas dua arah (**Virtual Counting Line**), perekaman video `.mp4` + SHA-256, dan tata kelola keamanan siber (NIST SP 800-53 / ISO 27001).

> Lihat rencana teknis lengkap dan panduan setup environment di [`../plan.md`](../plan.md).

## Kebutuhan Build Lokal

- **JDK 17 (LTS)** (`JAVA_HOME` mengarah ke JDK 17)
- **Android SDK** (`platform-tools`, `platforms;android-35`, `build-tools;35.0.0`)
- **Gradle Wrapper** (`./gradlew`)

## Perintah Build (Setelah Environment Siap)

```powershell
cd android-app

# Build APK Debug (siap langsung install di HP untuk pengujian)
.\gradlew.bat assembleDebug

# Build APK Release
.\gradlew.bat assembleRelease
```

Output `.apk` akan tersedia di:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`
