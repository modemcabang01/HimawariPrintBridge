<?php
declare(strict_types=1);

header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');

function respond(int $code, array $body): never {
    http_response_code($code);
    echo json_encode($body, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    header('Allow: POST');
    respond(405, ['ok' => false, 'error' => 'method_not_allowed']);
}

$configFile = __DIR__ . '/config.php';
if (!is_file($configFile)) respond(500, ['ok' => false, 'error' => 'config.php_missing']);
$config = require $configFile;

$expected = (string)($config['bridge_token'] ?? '');
$provided = (string)($_SERVER['HTTP_X_BRIDGE_TOKEN'] ?? '');
if ($expected === '' || !hash_equals($expected, $provided)) {
    respond(401, ['ok' => false, 'error' => 'unauthorized']);
}

$maxBytes = (int)($config['max_body_bytes'] ?? 32768);
$raw = file_get_contents('php://input', false, null, 0, $maxBytes + 1);
if ($raw === false || strlen($raw) > $maxBytes) {
    respond(413, ['ok' => false, 'error' => 'payload_too_large']);
}

$data = json_decode($raw, true);
if (!is_array($data)) respond(400, ['ok' => false, 'error' => 'invalid_json']);

$event = (string)($data['event'] ?? '');
$requestId = trim((string)($data['request_id'] ?? ''));
$receiptId = trim((string)($data['receipt_id'] ?? ''));
$status = strtoupper(trim((string)($data['status'] ?? '')));
$detail = trim((string)($data['detail'] ?? ''));
$printer = trim((string)($data['printer'] ?? ''));
$occurredAt = trim((string)($data['occurred_at'] ?? ''));

$allowed = ['QUEUED', 'PRINTING', 'SUCCESS', 'FAILED', 'PARTIAL', 'UNKNOWN', 'DUPLICATE', 'RETRY_QUEUED'];
if ($event !== 'print.status' || $receiptId === '' || !in_array($status, $allowed, true)) {
    respond(422, ['ok' => false, 'error' => 'invalid_callback_fields']);
}

try {
    $dbPath = (string)($config['sqlite_path'] ?? '');
    if ($dbPath === '') throw new RuntimeException('sqlite_path belum dikonfigurasi');
    $dir = dirname($dbPath);
    if (!is_dir($dir) && !mkdir($dir, 0770, true) && !is_dir($dir)) {
        throw new RuntimeException('Tidak dapat membuat folder database');
    }

    $pdo = new PDO('sqlite:' . $dbPath, null, null, [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
    ]);
    $pdo->exec('PRAGMA busy_timeout = 5000');
    $pdo->exec('CREATE TABLE IF NOT EXISTS print_events (
        event_id INTEGER PRIMARY KEY AUTOINCREMENT,
        request_id TEXT,
        receipt_id TEXT NOT NULL,
        event_name TEXT NOT NULL,
        print_status TEXT NOT NULL,
        detail TEXT,
        printer_name TEXT,
        device_occurred_at TEXT,
        server_received_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
    )');
    $pdo->exec('CREATE INDEX IF NOT EXISTS idx_print_events_receipt ON print_events(receipt_id)');
    $pdo->exec('CREATE INDEX IF NOT EXISTS idx_print_events_request ON print_events(request_id)');

    $stmt = $pdo->prepare('INSERT INTO print_events
        (request_id, receipt_id, event_name, print_status, detail, printer_name, device_occurred_at)
        VALUES (:request_id, :receipt_id, :event_name, :print_status, :detail, :printer_name, :device_time)');
    $stmt->execute([
        ':request_id' => $requestId !== '' ? mb_substr($requestId, 0, 80) : null,
        ':receipt_id' => mb_substr($receiptId, 0, 80),
        ':event_name' => $event,
        ':print_status' => $status,
        ':detail' => mb_substr($detail, 0, 500),
        ':printer_name' => $printer !== '' ? mb_substr($printer, 0, 120) : null,
        ':device_time' => $occurredAt !== '' ? mb_substr($occurredAt, 0, 40) : null,
    ]);

    respond(200, ['ok' => true, 'saved' => true, 'receipt_id' => $receiptId, 'status' => $status]);
} catch (Throwable $e) {
    error_log('Himawari SQLite callback error: ' . $e->getMessage());
    respond(500, ['ok' => false, 'error' => 'database_error']);
}
