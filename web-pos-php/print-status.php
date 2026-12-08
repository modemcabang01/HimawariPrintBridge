<?php
declare(strict_types=1);

header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');

function out(int $code, array $data): never {
    http_response_code($code);
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

if ($_SERVER['REQUEST_METHOD'] !== 'GET') {
    header('Allow: GET');
    out(405, ['ok' => false, 'error' => 'method_not_allowed']);
}

$configFile = __DIR__ . '/config.php';
if (!is_file($configFile)) out(500, ['ok' => false, 'error' => 'config.php_missing']);
$config = require $configFile;

$expected = (string)($config['bridge_token'] ?? '');
$provided = (string)($_SERVER['HTTP_X_BRIDGE_TOKEN'] ?? '');
if ($expected === '' || !hash_equals($expected, $provided)) {
    out(401, ['ok' => false, 'error' => 'unauthorized']);
}

$receiptId = trim((string)($_GET['receipt_id'] ?? ''));
if ($receiptId === '' || strlen($receiptId) > 80) {
    out(422, ['ok' => false, 'error' => 'receipt_id_required']);
}

try {
    $dbPath = (string)($config['sqlite_path'] ?? '');
    if ($dbPath === '' || !is_file($dbPath)) out(200, ['ok' => true, 'latest' => null]);

    $pdo = new PDO('sqlite:' . $dbPath, null, null, [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
    ]);
    $stmt = $pdo->prepare('SELECT event_id, request_id, receipt_id, print_status,
        detail, printer_name, device_occurred_at, server_received_at
        FROM print_events WHERE receipt_id = :receipt_id
        ORDER BY event_id DESC LIMIT 1');
    $stmt->execute([':receipt_id' => $receiptId]);
    out(200, ['ok' => true, 'latest' => $stmt->fetch() ?: null]);
} catch (Throwable $e) {
    error_log('Himawari SQLite status error: ' . $e->getMessage());
    out(500, ['ok' => false, 'error' => 'database_error']);
}
