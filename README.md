# Himawari Print Bridge v0.2.1

MVP Bluetooth Classic SPP untuk PUTIAN POS58-01, nama perangkat RPP02N.

## Build otomatis
1. Upload seluruh isi folder ini ke repository GitHub pada branch `main`.
2. Buka Actions dan jalankan `Build Himawari Print Bridge APK`.
3. Setelah sukses, unduh artifact `HimawariPrintBridge-debug`.
4. Ekstrak untuk memperoleh `app-debug.apk`.

## Uji printer
1. Pair RPP02N dari Settings > Bluetooth Android.
2. Buka aplikasi.
3. Tekan Muat Ulang Perangkat.
4. Pilih RPP02N lalu tekan Test Print Bluetooth.

## Catatan
Versi ini adalah MVP pengujian Bluetooth SPP dan contoh ESC/POS, bukan build produksi.
USB OTG, renderer transaksi Web POS, auto-print, dan signing release belum tersedia.
Jika SPP UUID standar tidak cocok dengan firmware printer, koneksi perlu dianalisis dari unit fisik.
