# NeoFloat — Neobrutalism Floating Apps Launcher

Aplikasi Android launcher floating apps bergaya **Neobrutalism** dengan tombol garis di pinggiran layar (*edge handle*) dan panel sidebar menu aplikasi mengambang.

## Cara Kerja

1. **Atur Aplikasi Dulu**: Buka aplikasi **NeoFloat**, masuk ke tab **PILIH APP**, lalu aktifkan aplikasi yang ingin ditampilkan di Floating Bar (minimal 1 aplikasi) dan atur urutannya.
2. **Izinkan Overlay & Aktifkan Bar**: Berikan izin *Display over other apps* (`SYSTEM_ALERT_WINDOW`), lalu aktifkan switch **FLOATING BAR**.
3. **Gunakan Tombol Garis di Pinggiran Layar**:
   - **Klik / Tap** tombol garis di tepi layar untuk memunculkan **Panel Sidebar Neobrutalism** berisi aplikasi pilihanmu.
   - **Geser Vertikal** tombol garis untuk memindahkan posisinya ke atas atau bawah di sepanjang pinggiran layar.
   - **Klik Aplikasi** di panel sidebar untuk membukanya dalam jendela mengambang (**Freeform Window**).

## Mode Jendela Mengambang (Freeform + Shizuku)

- **Otomatis (Disarankan)**: Memakai Shizuku (`am start --windowingMode 5`) jika Shizuku aktif & diizinkan, atau jatuh kembali ke `ActivityOptions` Freeform bawaan Android.
- **Freeform Standar**: Menggunakan `ActivityOptions` (`WINDOWING_MODE_FREEFORM` + `setLaunchBounds`). Pada beberapa HP, aktifkan *Enable freeform windows* di **Developer Options** terlebih dahulu.
- **Shizuku Helper**: Di tab **GARIS & MODE**, tersedia tombol untuk menghubungkan Shizuku dan mengaktifkan flag `enable_freeform_support` + `force_resizable_activities` dalam 1 klik.

## Build (Gradle / GitHub Actions)

Project ini menggunakan Gradle 8.13, AGP 8.13.2, Kotlin 2.2.21, dan JDK 17:

```sh
gradle --no-daemon :app:assembleDebug
```

Workflow GitHub Actions tersedia di `.github/workflows/android-build.yml`.
