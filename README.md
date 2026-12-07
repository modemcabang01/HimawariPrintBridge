# Himawari Print Bridge v0.3.2

Android print bridge: PHP Web POS → Android deep link → Bluetooth Classic SPP → printer ESC/POS 58 mm.

Target pengujian pengguna: iQOO 13 + PUTIAN POS58-01 / RPP02N.

## Fitur
- Kompatibel dengan deep link v0.3.0/v0.3.1: `himawariprint://print?data=...`
- Cetak otomatis saat aplikasi dibuka dari browser.
- Printer Bluetooth yang dipilih disimpan sebagai printer pilihan.
- Pemrosesan cetak serial melalui single-thread executor.
- Anti-duplikasi berdasarkan ID invoice yang pernah sukses dicetak.
- Callback HTTP POST ke PHP untuk status PRINTING, SUCCESS, FAILED, DUPLICATE, REJECTED.
- Header autentikasi `X-Bridge-Token` bila callback_token disertakan.
- Contoh endpoint callback PHP dengan validasi token dan pencatatan JSONL.
- Riwayat lokal.

## Build
1. Buka project di Android Studio.
2. Gunakan JDK 17.
3. Build APK melalui Build > Build APK(s), atau jalankan `gradle assembleDebug`.
4. Instal APK dan izinkan Nearby devices/Bluetooth.
5. Pair printer dari Settings Android.
6. Buka aplikasi, pilih printer, lalu lakukan Cetak tes.

## Konfigurasi PHP
Pada payload receipt, tambahkan:

```php
'request_id' => bin2hex(random_bytes(16)),
'callback_url' => 'https://domain-anda/api/print-callback.php',
'callback_token' => 'TOKEN_RAHASIA'
```

`request_id` unik untuk setiap percobaan cetak; `id` tetap merupakan nomor invoice.
`callback_url` harus dapat dijangkau dari jaringan Android. Gunakan HTTPS untuk produksi.
Untuk pengujian HTTP lokal, Android cleartext diaktifkan pada manifest; jangan gunakan HTTP terbuka pada jaringan publik.
Atur environment server:
`HIMAWARI_BRIDGE_TOKEN=TOKEN_RAHASIA`

Endpoint contoh:
`web-pos-php/print-callback.php`

## Status callback
- `PRINTING`: bridge mulai memproses pekerjaan.
- `SUCCESS`: byte struk berhasil dikirim melalui Bluetooth socket.
- `FAILED`: koneksi/pengiriman gagal.
- `DUPLICATE`: invoice sudah pernah sukses dicetak menurut penyimpanan lokal aplikasi.
- `REJECTED`: bridge sedang sibuk atau printer belum siap.

Callback dikirim secara sinkron dari worker cetak dan memakai timeout koneksi/baca 5 detik. Jika server callback tidak dapat dijangkau, proses cetak tidak dibatalkan; kegagalan callback dicatat lokal. Belum ada mekanisme retry callback persisten.

## Penting: semantik status dan anti-duplikasi
- `SUCCESS` bukan bukti bahwa printer secara fisik mengeluarkan kertas. Printer target tidak memberikan konfirmasi sensor melalui implementasi ini.
- Jika koneksi putus setelah sebagian data terkirim, aplikasi mungkin tidak dapat mengetahui apakah struk tercetak sebagian.
- Anti-duplikasi berlaku pada perangkat dan maksimum 300 ID sukses terakhir. Menghapus data aplikasi menghapus data ini.
- Untuk cetak ulang yang disengaja, versi ini belum menyediakan override. Jangan mengganti ID invoice untuk mengakali proteksi karena itu menghilangkan jejak transaksi.
- Jika callback gagal, status di Web POS tidak akan ter-update otomatis; lihat riwayat lokal Android.
- `request_id` membedakan percobaan cetak, sedangkan `receipt_id`/`id` mengidentifikasi invoice.

## Keamanan
- Gunakan HTTPS dan token acak panjang.
- Jangan menyimpan token produksi di repository publik.
- Jangan menaruh data kartu pembayaran, password, atau data sensitif lain dalam payload.
- Endpoint contoh mencatat JSONL ke folder `logs`; atur permission, retensi, dan jangan expose folder log ke publik.
- Contoh endpoint belum menyimpan ke tabel POS. Implementasikan prepared statement dan idempotensi di database produksi.

## Struktur
- `app/`: aplikasi Android Kotlin.
- `web-pos-php/receipt-example.php`: contoh payload dan deep link.
- `web-pos-php/print-callback.php`: contoh endpoint penerima callback.

## Status verifikasi
Paket ini dibuat sebagai source project. Belum diklaim berhasil compile atau diuji fisik. Jalankan build Android Studio/GitHub Actions dan uji pada iQOO 13 + RPP02N sebelum operasional.
