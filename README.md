# Himawari Print Bridge v0.5.5 — Tampilan "Cute Sunflower"

Himawari Print Bridge menghubungkan Web POS Android ke printer struk ESC/POS melalui Bluetooth Classic SPP atau USB OTG. Paket ini mempertahankan antrean cetak lokal, callback outbox, retry callback melalui WorkManager, dan pencegahan transaksi duplikat.

## Ruang lingkup
- Bluetooth Classic SPP.
- USB Host / OTG dengan endpoint USB Bulk OUT; USB attachment chooser menggunakan identitas perangkat yang telah diuji (VID 10473, PID 649).
- ESC/POS, antrean cetak SQLite, callback PHP, retry callback, dan manual retry.
- Tidak mencakup LAN atau Wi-Fi.

## Perubahan v0.5.5
- Desain ulang UI mengikuti mockup Cute Sunflower (lihat CHANGELOG-v0.5.5.txt). Logika cetak tidak berubah.

## Perubahan v0.5.3
- Memetakan `UsbPrintException.printStatus` ke status pekerjaan cetak, termasuk `FAILED` dan `PARTIAL`, bukan selalu mengubahnya menjadi `FAILED`.
- Menyelaraskan `versionName` menjadi `0.5.3` dan `versionCode` menjadi 53.
- Memperbarui dokumentasi untuk Bluetooth dan USB OTG.
- Memindahkan konfigurasi server rahasia ke `web-pos/config.example.php`; file `web-pos/config.php` tidak disertakan.
- Menghapus database SQLite pengujian dari paket. Database dibuat otomatis saat endpoint server dijalankan.

## Build Android melalui GitHub Actions
1. Unggah isi folder proyek ini ke repository GitHub.
2. Jalankan workflow **Android APK** melalui Actions.
3. Unduh artifact `HimawariPrintBridge-debug`.
4. APK workflow ini adalah debug build untuk pengujian, bukan APK release bertanda tangan produksi.

## Instalasi Web POS / FrankenPHP
1. Ikuti `web-pos/README.txt`.
2. Salin `web-pos/config.example.php` menjadi `web-pos/config.php` pada server.
3. Isi token acak rahasia sendiri. Jangan commit atau membagikan `config.php`.
4. Pastikan document root mengarah ke `web-pos/public` dan ekstensi `pdo_sqlite` aktif.

## Catatan keandalan cetak
- `SUCCESS` berarti data berhasil ditulis ke transport printer; bukan konfirmasi sensor kertas.
- `PARTIAL` atau `UNKNOWN` memerlukan pemeriksaan struk fisik sebelum retry manual.
- Pekerjaan yang terputus ketika `PRINTING` dipulihkan sebagai `UNKNOWN` dan tidak dicetak ulang otomatis untuk mencegah struk ganda.
- Callback retry tidak mencetak ulang struk.
- WorkManager mengikuti penjadwalan Android; waktu retry tidak dijamin real-time.

## Pengujian perangkat
Source ini perlu dibangun melalui GitHub Actions dan diuji ulang pada perangkat Android serta printer fisik sebelum dinyatakan rilis stabil. Pengujian sebelumnya pada iQOO 13 dan PUTIAN RPP02N menjadi baseline, tetapi perubahan v0.5.3 tetap memerlukan regression test.
