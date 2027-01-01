# MTK-EIS-Fix

Modul LSPosed untuk Infinix Hot 40 Pro (X6837 / MT6789, Android 17) yang:

1. Mengubah `operationMode` / `mSessionType` `0x8008` (milik Qualcomm) menjadi `0`
   agar HAL `mtkcam` tidak menolak dengan `No such device`.
2. Menyuntikkan 4 vendor tag EIS MediaTek/Transsion (nilai `1`, tipe `int32`)
   saat mode rekam video terdeteksi.

## Build

### Opsi A — Android Studio
Buka folder ini sebagai proyek, lalu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

### Opsi B — GitHub Actions (tanpa Android Studio)
1. Push folder ini ke repo GitHub kamu.
2. Workflow `.github/workflows/build.yml` akan otomatis build APK debug pada
   setiap push ke `main`, atau jalankan manual lewat tab **Actions → Run workflow**.
3. Unduh hasilnya di artifact **MTK-EIS-Fix-debug-apk**.

## Pasang & Uji

1. Install APK hasil build.
2. Buka LSPosed Manager, aktifkan **MTK EIS Fix (X6837)**, lalu centang
   `org.codeaurora.snapcam` (dan aplikasi kamera lain yang ingin diuji).
3. Force stop aplikasi kamera tersebut, setel video ke 1080p, aktifkan EIS,
   lalu mulai rekam.
4. Cek log LSPosed, atau jalankan di shell root:

```
dumpsys media.camera | grep -iE "configure \(operationMode|eismode|antivideoMode|No such device" | tail -n 20
```

## Catatan

Jika saat build muncul error signature `configureStreamsChecked` di Android 17,
hook tersebut sengaja dibungkus `try/catch` diam (fallback) — hook utama
(`createCaptureSession`) tetap berjalan tanpa itu.
