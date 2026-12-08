<?php
/*
 * Salin menjadi config.php.
 * SQLite test database disimpan di folder data/ dan dibuat otomatis.
 * Jangan commit config.php atau file database berisi data ke repository publik.
 */
return [
    'sqlite_path' => __DIR__ . '/data/himawari_print_test.sqlite',
    'bridge_token' => 'GANTI_DENGAN_TOKEN_ACAK_PANJANG',
    'max_body_bytes' => 32768,
];
