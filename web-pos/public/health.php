<?php
declare(strict_types=1);
require_once __DIR__ . '/_bootstrap.php';
header('Content-Type: application/json; charset=utf-8');
try {
    $pdo = sqlite_db($config);
    json_response([
        'ok' => true,
        'php_version' => PHP_VERSION,
        'pdo_sqlite' => extension_loaded('pdo_sqlite'),
        'config_exists' => true,
        'database_exists' => is_file((string)$config['sqlite_path']),
        'database_path_configured' => true,
    ]);
} catch (Throwable $e) {
    json_response(['ok' => false, 'error' => 'health_check_failed'], 500);
}
