# Himawari Print Bridge v0.4.2 — Foreground Print Service (GitHub Actions source)

## Tujuan
v0.4.2 mempertahankan antrean cetak SQLite Android, callback outbox + WorkManager, anti-duplicate, manual retry, dan riwayat dari v0.4.1. Pemrosesan cetak dipindahkan dari `MainActivity` ke Android Foreground Service bertipe `connectedDevice`.

## Perubahan v0.4.2
- Deep link `himawariprint://print?...` diarahkan ke `PrintEntryActivity` transparan. Activity ini memvalidasi payload, meminta izin Bluetooth bila perlu, memulai `PrintForegroundService`, lalu menutup dirinya. Halaman utama tidak dibuka untuk setiap cetak.
- `PrintForegroundService` memproses antrean SQLite secara serial di foreground service dan menampilkan notifikasi proses cetak.
- Pilihan printer disimpan berdasarkan alamat Bluetooth. Jika belum ada pilihan tersimpan, service memakai printer paired pertama; buka halaman utama untuk memilih printer yang benar.
- Halaman utama tetap menjadi pusat pilihan printer, cetak tes, cetak ulang terakhir, tinjau pekerjaan bermasalah, dan riwayat.
- Judul diberi jarak atas tambahan agar turun dari status bar. Tombol Info menampilkan `Copyright © Himawari-hub 2026`.
- Retry callback WorkManager tetap terpisah dari pencetakan; callback retry tidak mencetak ulang struk.

## Kompatibilitas data
- Nama database Android tetap `himawari_print_jobs.db`, versi schema tetap 2. Tidak ada migrasi destruktif pada v0.4.2.
- Data SharedPreferences `printbridge`, termasuk riwayat ID cetak lama dan pilihan printer, dipertahankan.
- Job `PRINTING` yang tertinggal saat proses service dibuat ulang ditandai `UNKNOWN`; tidak otomatis dicetak ulang untuk mencegah struk ganda.
- Pekerjaan `FAILED`, `PARTIAL`, dan `UNKNOWN` tetap harus di-retry melalui konfirmasi pengguna.

## Izin Android
- Bluetooth Connect diperlukan pada Android 12+.
- Foreground Service `connectedDevice` memerlukan izin `FOREGROUND_SERVICE` dan `FOREGROUND_SERVICE_CONNECTED_DEVICE` pada Android modern.
- Cetak dari browser dimulai oleh deep-link yang dibuka melalui interaksi pengguna. Pembatasan Android/OEM dapat membatasi start service dari kondisi tertentu, terutama setelah force-stop atau optimasi baterai.
- Notifikasi foreground service menunjukkan pekerjaan cetak sedang berjalan. Jangan force-stop aplikasi selama cetak.

## Build
- Build dilakukan melalui GitHub Actions (`.github/workflows/android.yml`).
- Workflow menghasilkan `app-debug.apk`.
- Source ZIP ini belum dikompilasi atau diuji pada GitHub Actions maupun iQOO 13/RPP02N. Build dan tes fisik wajib dilakukan sebelum mengganti APK v0.4.1.

## Urutan uji wajib
1. Build APK v0.4.2 di GitHub Actions; jika gagal, jangan install.
2. Install di iQOO 13 di atas v0.4.1 tanpa menghapus data aplikasi. Pastikan package ID tetap `id.himawari.printbridge`.
3. Buka aplikasi utama sekali, beri izin Bluetooth, pilih PUTIAN RPP02N di spinner, dan pastikan pilihan tersimpan.
4. Kembali ke browser dan kirim satu transaksi uji baru dengan `callback_url`, `callback_token`, dan `receipt_id`.
5. Pastikan halaman utama tidak muncul saat perintah cetak dari browser. Notifikasi foreground service muncul selama cetak dan struk keluar satu kali.
6. Periksa QUEUED → PRINTING → SUCCESS dan callback pending kembali 0.
7. Uji browser deep-link saat aplikasi ditutup (bukan force-stop), printer offline, retry manual, duplicate, callback offline/online, serta reboot.
8. Simpan v0.4.1 sebagai APK rollback sampai semua tes lulus.

## Catatan keselamatan
- `SUCCESS` berarti data berhasil ditulis/flush ke Bluetooth socket, bukan konfirmasi sensor kertas.
- Jika koneksi terputus setelah penulisan dimulai, status dapat menjadi PARTIAL/UNKNOWN. Periksa kertas sebelum retry manual.
- Tes ini tidak menyentuh Firebird 5. Callback tetap menggunakan endpoint PHP dan SQLite uji yang sudah ada.
- WorkManager dapat menunda callback retry karena kebijakan baterai Android; waktu retry bukan jaminan real-time.


## v0.5.0 USB OTG (beta)

Adds Android USB host printing for devices exposing a USB bulk OUT endpoint. Connect the RPP02N USB Type-B port through a suitable USB printer cable and OTG adapter, open the app, choose **Cari / gunakan printer USB OTG**, grant USB permission, then run a test print. Bluetooth remains available through **Gunakan Bluetooth**. USB compatibility depends on the printer USB interface/protocol; this beta has not yet been validated on the physical RPP02N.


### USB attachment chooser (build 51)
The manifest now registers the RPP02N USB identity detected during field testing (VID 10473, PID 649). When this printer is attached, Android can offer Himawari Print Bridge alongside other compatible apps. Choose Himawari in the Android chooser; Android may ask for USB access. The filter is intentionally specific to the tested VID/PID and does not claim support for every USB printer.
