# Himawari Print Bridge v0.4.0 — Persistent Print Queue (Development Build)

## Tujuan
Edisi ini untuk menguji integrasi callback dan status cetak tanpa menyentuh database Firebird 5. Android mengirim event ke PHP; PHP menyimpan event pada file SQLite terpisah.

## Aman untuk database Firebird
- Tidak ada koneksi atau DSN Firebird dalam paket ini.
- Tidak membaca, mengubah, atau membuka database Firebird.
- SQLite dibuat di `web-pos-php/data/himawari_print_test.sqlite`.
- Gunakan ini untuk uji integrasi. Setelah lulus, baru rencanakan migrasi callback ke Firebird.

## Isi
- `print-callback.php`: menerima POST JSON, validasi token, simpan event ke SQLite. Daftar status mencakup PARTIAL dan UNKNOWN.
- `print-status.php`: membaca event terbaru berdasarkan receipt_id.
- `config.example.php`: lokasi SQLite dan token.
- `sqlite-schema.sql`: struktur tabel SQLite.
- `receipt-example.php`: contoh deep link dengan callback.
- Android source: callback event QUEUED, PRINTING, SUCCESS, FAILED, PARTIAL, UNKNOWN, DUPLICATE.
- Antrean cetak persisten lokal menggunakan SQLite Android.
- Pekerjaan yang masih QUEUED dapat dipulihkan setelah aplikasi dibuka kembali.
- Pekerjaan yang tertinggal dalam status PRINTING saat aplikasi berhenti diubah menjadi UNKNOWN dan tidak dicetak ulang otomatis.
- Pekerjaan FAILED/PARTIAL/UNKNOWN dapat ditinjau dan dicetak ulang hanya setelah konfirmasi pengguna.
- Setiap percobaan cetak ulang dibuat sebagai Job ID baru; riwayat pekerjaan sebelumnya dipertahankan.
- Koneksi Bluetooth yang gagal sebelum pengiriman data dapat mencoba fallback SPP; error setelah penulisan dimulai tidak otomatis mengirim ulang melalui fallback untuk menghindari duplikasi.

## Persiapan server
PHP memerlukan ekstensi:
- `pdo_sqlite`
- `sqlite3` (biasanya terpasang bersama PDO_SQLITE)
- `mbstring` (digunakan untuk pemotongan teks multibyte)

Periksa:
`php -m`

## Instalasi
1. Ekstrak folder `web-pos-php` ke server PHP.
2. Salin `config.example.php` menjadi `config.php`.
3. Isi `bridge_token` dengan string acak panjang. Jangan pakai token contoh di produksi.
4. Pastikan PHP/web server memiliki izin tulis pada folder `web-pos-php/data/`.
5. Ganti `$callbackUrl` dalam `receipt-example.php` dengan URL yang dapat dijangkau dari iQOO 13. Jangan gunakan `localhost` jika HP mengakses server dari perangkat lain.
6. Isi `$callbackToken` dengan token yang sama dari `config.php`.
7. Gunakan HTTPS jika tersedia; untuk uji LAN, pastikan server dan HP ada di jaringan yang sama.

Database SQLite dibuat otomatis saat callback pertama diterima. `sqlite-schema.sql` dapat dijalankan manual jika ingin membuatnya lebih dahulu.

## Pemeriksaan status
Endpoint:
`GET /web-pos-php/print-status.php?receipt_id=ID_TRANSAKSI`

Header wajib:
`X-Bridge-Token: TOKEN_YANG_SAMA`

## Pengujian
1. Build Android melalui GitHub Actions.
2. Pasang APK pada iQOO 13.
3. Buka halaman `receipt-example.php` dari HP dan cetak transaksi uji.
4. Periksa respons callback HTTP 200 (bisa dilihat dari tabel SQLite/log server).
5. Panggil endpoint status untuk ID transaksi dan pastikan event terakhir `SUCCESS`.

## Catatan
- Callback failure tidak membatalkan cetak lokal; periksa riwayat aplikasi dan log PHP jika event tidak masuk.
- `SUCCESS` berarti data struk berhasil ditulis/flush melalui Bluetooth socket, bukan konfirmasi sensor kertas.
- Antrean v0.4.0 disimpan lokal di SQLite Android. Namun, ini masih menggunakan Activity sebagai penggerak antrean; Foreground Service/background operation penuh belum termasuk versi ini.
- Status SUCCESS tetap hanya berarti data berhasil ditulis/flush melalui Bluetooth, bukan konfirmasi sensor kertas.
- Retry callback otomatis ketika server kembali online belum termasuk versi ini; kegagalan callback dicatat lokal sebagai CALLBACK_FAILED.
- File database SQLite adalah data lokal uji; jangan letakkan dalam folder publik yang dapat diunduh langsung. Idealnya simpan di luar document root atau blok akses HTTP ke folder `data`.
- Source ZIP belum dikompilasi/diuji fisik oleh assistant.


## Perubahan v0.4.0
- PrintStore dipindahkan dari SharedPreferences untuk antrean/riwayat ke SQLite lokal Android (`himawari_print_jobs.db`).
- Job ID unik dibuat untuk setiap percobaan cetak.
- Saat startup, pekerjaan PRINTING yang tertinggal ditandai UNKNOWN; tidak ada retry otomatis.
- Menu `Tinjau pekerjaan bermasalah` menampilkan FAILED/PARTIAL/UNKNOWN.
- Cetak ulang memerlukan konfirmasi dan membuat job baru.
- Status callback server perlu mengizinkan PARTIAL dan UNKNOWN.

## Pengujian build
Source ini disiapkan untuk GitHub Actions. Build APK belum dijalankan/ diverifikasi dalam lingkungan penyusunan ZIP ini. Jalankan workflow GitHub Actions dan kirim log jika gagal.
