HIMAWARI PRINT BRIDGE - WEB POS CALLBACK SERVER

STRUKTUR
- config.example.php: template konfigurasi tanpa token aktif.
- config.php: file lokal yang dibuat sendiri saat instalasi; tidak disertakan dalam paket.
- public/: endpoint PHP yang menjadi document root FrankenPHP.
- data/: lokasi database SQLite yang dibuat otomatis saat endpoint pertama kali dipanggil.

INSTALASI
1. Salin folder web-pos ke server FrankenPHP.
2. Di folder utama web-pos, salin config.example.php menjadi config.php.
3. Buat token acak rahasia minimal 32 karakter (disarankan 64 karakter heksadesimal), lalu isi bridge_token pada config.php.
4. Jangan gunakan token dari contoh, jangan unggah config.php, dan jangan bagikan token melalui screenshot atau chat.
5. Pastikan sqlite_path mengarah ke web-pos/data/himawari_print_test.sqlite.
6. Atur document root FrankenPHP ke folder web-pos/public.
7. Pastikan PHP memiliki ekstensi pdo_sqlite.

TOKEN ANDROID / WEB POS
- Token callback harus sama antara bridge_token di config.php dan callback_token pada payload deep link.
- Android mengirim token sebagai header X-Bridge-Token.
- receipt-example.php mengambil token dari config.php untuk contoh pengujian.
- Untuk POS produksi, buat payload dengan callback_url menuju print-callback.php dan callback_token yang sama.

DATABASE
- SQLite dibuat otomatis oleh public/_bootstrap.php.
- Skema lama print_events dipertahankan dan kolom metadata ditambahkan secara bertahap.
- Paket rilis tidak menyertakan database berisi riwayat pengujian.
- Backup database server sebelum pembaruan; jangan menghapus database operasional.

UJI
1. Buka /health.php; pastikan ok=true dan pdo_sqlite=true.
2. Buka /receipt-example.php dari perangkat pada jaringan yang sama.
3. Cetak satu transaksi uji.
4. Periksa event pada /print-status.php.

KEAMANAN
- config.php dan data/*.sqlite dikecualikan melalui .gitignore.
- Gunakan HTTPS untuk jaringan di luar lingkungan LAN tepercaya.
- Rotasi token jika pernah terunggah atau terekspos.
