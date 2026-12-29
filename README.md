# XcolTouchMapper v2 AAR Builder (GitHub Actions)

Repository siap upload untuk meng-compile **`xcol_mapper-release.aar` versi Godot 4 Plugin v2** yang SUDAH dilengkapi:
- **`GodotPlugin` v2** (`XcolTouchMapperPlugin.kt`) — otomatis terdeteksi di Godot 4.3 – 4.7.2 via `Engine.has_singleton("XcolTouchMapper")`.
- **`onKeyEvent` + `canRequestFilterKeyEvents="true"`** di `XcolAccessibilityService.kt` — menangkap tombol gamepad **JK02N / HID / X-Input saat kamu sedang bermain di dalam game lain**.
- **`NORMAL` / `TOGGLE` / `TURBO`** langsung dieksekusi di background oleh AccessibilityService.
- **`compileOnly("org.godotengine:godot:4.3.0.stable")`** dari Maven Central — kamu **tidak perlu** upload `godot-lib.aar` besar secara manual!

## Cara Build di GitHub Actions
1. Ekstrak `XcolTouchMapper_AAR_Builder.zip`.
2. Buat repository baru di GitHub, lalu upload semua isi foldernya (termasuk folder `.github/workflows/build_aar.yml`).
3. Buka tab **Actions** → pilih **Build Godot v2 XcolTouchMapper AAR** → klik **Run workflow**.
4. Setelah hijau (~1–2 menit), download artifact **`XcolTouchMapper-v2-AAR`**.
5. Ekstrak dan timpa file `addons/xcol_mapper/xcol_mapper-release.aar` di proyek Godot (`XcolKeyMapper_Godot4_Project.zip`) atau `app/libs/xcol_mapper-release.aar` di proyek Android Kotlin (`XcolKeyMapper_APK_Project.zip`).
