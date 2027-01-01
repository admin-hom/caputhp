# CutStudio Android Native (Kotlin + Compose + Media3)

Aplikasi editor video **Android native 100% offline** (menggunakan *hardware decoder/encoder* bawaan HP):
- **Preview super mulus**: `Media3 ExoPlayer`
- **Trim & Ekspor MP4 ke Galeri**: `Media3 Transformer` (`Movies/CutStudio/`)
- **Filter warna GPU**: `Asli`, **`Light Cream`**, `Clear`, `Kodak`, `B&W`
- **Text overlay** langsung *burn-in* ke video hasil ekspor

## Cara Build Jadi File `.apk` dari HP (Tanpa PC / Tanpa Android Studio)
1. Ekstrak **`CutStudio-Android-Native.zip`**.
2. Buat repository baru **Public** di `github.com` (misal: `cutstudio-android`).
3. Upload **semua folder & file** di dalamnya (termasuk folder `.github/workflows/build-apk.yml`).
4. Buka tab **Actions** di repo GitHub kamu → tunggu workflow **Build CutStudio APK** selesai hijau (±3–5 menit).
5. Ketuk hasil *run* tersebut → gulir ke **Artifacts** → unduh **`CutStudio-APK`** → ekstrak → **install `app-debug.apk`** di HP Android!
