# Himawari Print Bridge v0.2 — PUTIAN POS58-01

MVP Android Kotlin untuk menguji Bluetooth Classic SPP pada printer PUTIAN POS58-01.
Nama Bluetooth yang dikonfirmasi pengguna: `RPP02N`.

## Fitur v0.2
- Daftar perangkat Bluetooth yang sudah dipasangkan (bonded).
- Memprioritaskan pilihan perangkat bernama RPP02N.
- Izin `BLUETOOTH_CONNECT` untuk Android 12+.
- Koneksi Bluetooth Classic RFCOMM menggunakan UUID SPP standar.
- Mengirim contoh data ESC/POS untuk kertas 58 mm.
- Skema Deep Link `himawariprint://print`.

## Build
1. Buka folder ini dengan Android Studio stabil.
2. Install Android SDK 35 jika diminta.
3. Tunggu Gradle Sync.
4. Build > Build Bundle(s) / APK(s) > Build APK(s).

## Pengujian Bluetooth
1. Isi kertas thermal 58 mm dan nyalakan PUTIAN POS58-01.
2. Pair printer dari Settings > Bluetooth Android. Nama yang diharapkan: RPP02N.
3. Buka Himawari Print Bridge.
4. Tekan MUAT ULANG PERANGKAT.
5. Pilih RPP02N jika belum terpilih otomatis.
6. Tekan TEST PRINT BLUETOOTH.

## Batasan yang diketahui
- Ini adalah MVP uji koneksi, bukan driver produksi tersertifikasi.
- Perangkat harus sudah dipasangkan melalui Settings Android.
- Sebagian firmware printer memakai protokol/UUID berbeda; jika SPP standar gagal, perlu pemeriksaan lebih lanjut.
- Hasil cetak, code page, pemotongan kertas, dan kecepatan perlu diuji pada unit fisik.
- USB OTG belum diimplementasikan pada v0.2.
- Deep Link baru menerima permintaan; renderer JSON transaksi dan auto-print belum selesai.
- Hindari mengirim data struk sensitif melalui aplikasi atau jaringan yang tidak tepercaya.


## Build APK otomatis lewat GitHub Actions
Project ini menyertakan workflow `.github/workflows/android-apk.yml`.
1. Buat repository GitHub baru.
2. Upload seluruh isi folder project ini (bukan file ZIP ke dalam repository).
3. Push ke branch `main` atau `master`, atau jalankan workflow dari tab Actions dengan `Run workflow`.
4. Buka hasil workflow yang berhasil.
5. Unduh artifact bernama `HimawariPrintBridge-debug`.
6. Ekstrak artifact untuk memperoleh `app-debug.apk`.

Catatan: APK debug untuk pengujian. Untuk distribusi produksi, perlu signing release key dan pengujian pada perangkat/printer fisik.
