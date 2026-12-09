<?php
declare(strict_types=1);

$configFile = dirname(__DIR__) . DIRECTORY_SEPARATOR . 'config.php';
if (!is_file($configFile)) {
    http_response_code(500);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode([
        'ok' => false,
        'error' => 'config_missing',
        'message' => 'Salin config.example.php menjadi config.php di folder utama proyek dan atur bridge_token.',
    ], JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

$config = require $configFile;
if (!is_array($config)) {
    http_response_code(500);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode(['ok' => false, 'error' => 'invalid_config'], JSON_UNESCAPED_SLASHES);
    exit;
}

function json_response(array $data, int $status = 200): never
{
    http_response_code($status);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store');
    echo json_encode($data, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

function require_bridge_token(array $config): void
{
    $expected = (string)($config['bridge_token'] ?? '');
    $provided = (string)($_SERVER['HTTP_X_BRIDGE_TOKEN'] ?? '');
    if ($expected === '' || str_starts_with($expected, 'GANTI_DENGAN_')) {
        json_response(['ok' => false, 'error' => 'token_not_configured'], 500);
    }
    if ($provided === '' || !hash_equals($expected, $provided)) {
        json_response(['ok' => false, 'error' => 'unauthorized'], 401);
    }
}

function sqlite_db(array $config): PDO
{
    if (!extension_loaded('pdo_sqlite')) {
        json_response(['ok' => false, 'error' => 'pdo_sqlite_extension_missing'], 500);
    }
    $path = (string)($config['sqlite_path'] ?? '');
    if ($path === '') {
        json_response(['ok' => false, 'error' => 'sqlite_path_not_configured'], 500);
    }
    $dir = dirname($path);
    if (!is_dir($dir) && !mkdir($dir, 0770, true) && !is_dir($dir)) {
        json_response(['ok' => false, 'error' => 'sqlite_directory_create_failed'], 500);
    }

    try {
        $pdo = new PDO('sqlite:' . $path, null, null, [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        ]);
        $pdo->exec('PRAGMA journal_mode = WAL');
        $pdo->exec('PRAGMA busy_timeout = 5000');
        // Keep the v0.3.4 table layout so existing history remains readable.
        $pdo->exec('CREATE TABLE IF NOT EXISTS print_events (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            receipt_id TEXT NOT NULL,
            status TEXT NOT NULL,
            message TEXT NULL,
            event_time TEXT NULL,
            received_at TEXT NOT NULL,
            payload_json TEXT NOT NULL
        )');

        $columns = $pdo->query('PRAGMA table_info(print_events)')->fetchAll();
        $existing = [];
        foreach ($columns as $column) $existing[(string)$column['name']] = true;
        $migrations = [
            'callback_id' => 'TEXT NULL',
            'request_id' => 'TEXT NULL',
            'event_name' => 'TEXT NULL',
            'printer_name' => 'TEXT NULL',
            'device_occurred_at' => 'TEXT NULL',
        ];
        foreach ($migrations as $name => $definition) {
            if (!isset($existing[$name])) {
                $pdo->exec('ALTER TABLE print_events ADD COLUMN ' . $name . ' ' . $definition);
            }
        }
        $pdo->exec("CREATE UNIQUE INDEX IF NOT EXISTS idx_print_events_callback_id ON print_events(callback_id) WHERE callback_id IS NOT NULL AND callback_id <> ''");
        $pdo->exec('CREATE INDEX IF NOT EXISTS idx_print_events_receipt_id_id ON print_events(receipt_id, id DESC)');
        return $pdo;
    } catch (Throwable $e) {
        error_log('Himawari SQLite bootstrap error: ' . $e->getMessage());
        json_response(['ok' => false, 'error' => 'sqlite_error'], 500);
    }
}
