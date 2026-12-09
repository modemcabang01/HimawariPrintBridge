<?php
declare(strict_types=1);

/*
 * Salin file ini menjadi config.php di folder utama web-pos.
 * Buat bridge_token acak minimal 32 karakter; jangan gunakan token contoh.
 * Jangan commit config.php atau database SQLite ke repository publik.
 */

return [
    // Database disimpan di luar document root public/.
    'sqlite_path' => __DIR__ . DIRECTORY_SEPARATOR . 'data'
        . DIRECTORY_SEPARATOR . 'himawari_print_test.sqlite',

    // Ganti dengan token acak rahasia dan gunakan token yang sama pada Web POS.
    'bridge_token' => 'GANTI_DENGAN_TOKEN_ACAK_MINIMAL_64_HEX',

    'max_body_bytes' => 65536,
];
