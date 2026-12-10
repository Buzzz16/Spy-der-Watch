# Aturan Versioning & Klasifikasi Perubahan — Spy-der-Watch Bandung

Dokumen ini adalah **aturan wajib (Single Source of Truth)** untuk memastikan **setiap perubahan pada aplikasi Android selalu menaikkan nomor versi secara konsisten** berdasarkan besar-kecilnya dampak perubahan, sekaligus menjamin fitur **In-App Auto-Updater (GitHub Releases)** berjalan mulus tanpa perlu uninstall.

---

## 1. Skema Penomoran 4-Level (`MAJOR.MINOR.PATCH.HOTFIX`)

Format versi resmi aplikasi adalah **`X.Y.Z.W`** (tag GitHub: **`android-vX.Y.Z.W`**):

```text
   X    .    Y    .    Z    .    W
 MAJOR     MINOR     PATCH    HOTFIX
(Besar)  (Fitur)   (Bug/UI)  (Sangat Minor)
 ◀──── Makin ke kiri makin besar · Makin ke kanan (.0 ke belakang) makin minor ────▶
```

| Posisi | Level | Bobot Perubahan | Aturan Reset Digit Kanan | Contoh Perubahan Nyata di Spy-der-Watch |
| :---: | :--- | :--- | :--- | :--- |
| **`X`** | **MAJOR** | **Sangat Besar / Breaking** — Rombak arsitektur, ganti engine inti, migrasi skema database besar, atau redesign total seluruh aplikasi. | Reset `Y.Z.W` → `.0.0.0` | Migrasi total WebView → Native Kotlin + On-Device AI (`1.0.0.0`), atau migrasi engine video/AI generasi baru (`2.0.0.0`). |
| **`Y`** | **MINOR** | **Menengah–Besar (Fitur Baru)** — Penambahan fitur baru yang terasa langsung oleh pengguna tanpa merusak data/fitur lama. | Reset `Z.W` → `.0.0` | Tambah Mode Fullscreen CCTV (`1.1.0.0`), tambah In-App GitHub Auto-Updater (`1.2.0.0`), ganti model AI baru dengan kelas tambahan. |
| **`Z`** | **PATCH** | **Kecil–Menengah (Perbaikan Bug & Optimasi)** — Fix bug fungsional, perbaikan layout/responsivitas, optimasi performa/ukuran APK. | Reset `W` → `.0` | Fix tabrakan Status Bar (Immersive Mode), optimasi ukuran APK ke `arm64-v8a`, fix normalisasi URL spasi `.m3u8`, layout lanskap split-screen (`1.0.1.0`). |
| **`W`** | **HOTFIX** | **Sangat Minor / Kosmetik / Darurat** — Typo teks, tweak padding/warna kecil, ubah 1 baris konfigurasi, pembaruan dataset `cctv_bandung.json`, hotfix bug mikro. | Tidak mereset digit lain (`W + 1`) | Ganti label/ikon kecil, ubah default posisi garis hitung `0.55` → `0.58`, perbaiki 1 kamera salah koordinat (`1.2.0.1`). |

---

## 2. Rumus Otomatis `versionCode` (Wajib Selalu Naik untuk Android Update)

Android hanya mengizinkan *in-place update* (menimpa aplikasi tanpa uninstall) apabila `versionCode` baru **lebih besar** dari `versionCode` yang terpasang.

Proyek ini otomatis menghitung `versionCode` dari `X.Y.Z.W` di [`android-app/app/build.gradle.kts`](android-app/app/build.gradle.kts):

```text
versionCode = (X * 1_000_000) + (Y * 10_000) + (Z * 100) + W
```

Contoh hasil perhitungan monotonik (dijamin tidak pernah bentrok):
* `1.0.0.0` → `1000000`
* `1.0.0.1` → `1000001` *(Hotfix mikro)*
* `1.0.1.0` → `1000100` *(Patch bug/UI)*
* `1.1.0.0` → `1010000` *(Fitur baru)*
* `1.2.0.0` → `1020000` *(Fitur baru berikutnya)*
* `2.0.0.0` → `2000000` *(Perubahan arsitektur besar)*

---

## 3. Aturan Wajib Setiap Kali Melakukan Perubahan (Checklist)

Setiap perubahan pada folder `android-app/` **WAJIB** mengikuti 4 langkah berikut sebelum commit/rilis:

1. **Klasifikasikan Perubahan**: Tentukan apakah perubahan masuk kategori **MAJOR (`X`)**, **MINOR (`Y`)**, **PATCH (`Z`)**, atau **HOTFIX (`W`)** menggunakan tabel di Bagian 1.
2. **Perbarui [`android-app/version.properties`](android-app/version.properties)**: Naikkan digit yang sesuai (dan reset digit di sebelah kanannya ke `0`).
3. **Catat di Tabel Riwayat Versi (Changelog)** di bagian bawah file `VERSIONING.md` ini.
4. **Buat Tag GitHub Sesuai Versi**:
   ```powershell
   git tag android-v1.2.0.0
   git push origin update-1
   git push origin android-v1.2.0.0
   ```
   GitHub Actions ([`.github/workflows/build-android-apk.yml`](.github/workflows/build-android-apk.yml)) akan otomatis membaca versi dari tag/file, mem-build `.apk` + checksum `.sha256`, dan mempublikasikannya ke **GitHub Releases** sehingga seluruh HP yang sudah menginstal aplikasi akan langsung menerima notifikasi update di dalam aplikasi!

---

## 4. Syarat Wajib Keystore Agar Update Tidak Perlu Uninstall

Agar Android mengizinkan update menimpa langsung (tanpa uninstall dan tanpa kehilangan data Favorit/Rekaman), **semua rilis GitHub harus ditandatangani dengan 1 keystore yang sama**.

### Setup Sekali Seumur Hidup (Jalankan di PowerShell):

```powershell
# 1. Buat keystore release (simpan file ini di tempat aman, JANGAN pernah commit ke Git!)
keytool -genkeypair -v -keystore spyderwatch-release.keystore -alias spyderwatch -keyalg RSA -keysize 2048 -validity 10000

# 2. Konversi keystore ke Base64 dan salin ke clipboard
[Convert]::ToBase64String([IO.File]::ReadAllBytes("spyderwatch-release.keystore")) | Set-Clipboard
```

### Simpan 4 Secrets di GitHub Repository:
Buka **GitHub Repo → Settings → Secrets and variables → Actions → New repository secret**, lalu tambahkan:
1. `ANDROID_KEYSTORE_BASE64` → paste hasil Base64 di atas
2. `KEYSTORE_PASSWORD` → password keystore Anda
3. `KEY_ALIAS` → `spyderwatch`
4. `KEY_PASSWORD` → password key Anda

> Setelah 4 secrets ini terpasang, setiap rilis tag `android-vX.Y.Z.W` akan otomatis menghasilkan Release APK bertanda tangan konsisten yang bisa di-update langsung 1 klik dari dalam aplikasi Android!

---

## 5. Riwayat Versi (Changelog)

| Versi | `versionCode` | Klasifikasi | Ringkasan Perubahan |
| :--- | :---: | :---: | :--- |
| **`1.2.0.0`** | `1020000` | **MINOR** | Tambah fitur **In-App GitHub Auto-Updater** (cek versi otomatis dari GitHub Releases, download progress bar, verifikasi SHA-256, `FileProvider` installer) + sistem `version.properties` 4-level & `VERSIONING.md`. |
| **`1.1.0.0`** | `1010000` | **MINOR** | Tambah **Mode Fullscreen CCTV** (tab bawah hilang, dock kontrol fitur proporsional di bawah, ExoPlayer persisten tanpa re-buffering) + redesign layout Lanskap split-screen & NavigationRail + hapus tab Keamanan + HUD minimalis berbasis ikon. |
| **`1.0.1.0`** | `1000100` | **PATCH** | Fix tabrakan Status Bar (Immersive Mode + safe cutout/nav padding) & optimasi ukuran APK dari 103 MB → 50,5 MB (`arm64-v8a`). |
| **`1.0.0.0`** | `1000000` | **MAJOR** | Rilis perdana aplikasi Native Android Standalone: 436 Live CCTV Pelindung Bandung (zero hardcoded `OFFLINE`), On-Device YOLOv8 INT8 ONNX (`best_mobile.onnx`), ByteTrack-Lite, Virtual Counting Line A/B, Peta OpenStreetMap, dan Rekam MP4 + SHA-256. |
