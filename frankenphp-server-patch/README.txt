PATCH UNTUK SERVER FRANKENPHP SQLITE TEST YANG SUDAH BERJALAN

Tujuan:
- Mendukung status PARTIAL dan UNKNOWN yang baru dikirim Android v0.4.0.
- Membaca field `detail` dari CallbackClient Android. Pada endpoint test sebelumnya, field ini tidak ditampilkan sehingga message kosong.

Cara pasang:
1. Backup file server yang sekarang: public/print-callback.php.
2. Salin file print-callback.php dari folder ini ke folder public project FrankenPHP pengujian, menggantikan file lama.
3. Jangan ganti Caddyfile, config.php, atau database SQLite.
4. Restart FrankenPHP bila diperlukan.
5. Jalankan pengujian callback biasa.

File ini menggunakan helper _bootstrap.php dan tabel print_events yang dibuat oleh paket FrankenPHP Callback SQLite Test. Jangan dipakai pada project lain tanpa menyesuaikan schema.
