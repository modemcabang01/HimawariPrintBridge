<?php
declare(strict_types=1);
require_once __DIR__ . '/_bootstrap.php';

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'POST') {
    header('Allow: POST');
    json_response(['ok' => false, 'error' => 'method_not_allowed'], 405);
}
require_bridge_token($config);

$maxBytes = max(1024, min((int)($config['max_body_bytes'] ?? 65536), 262144));
$raw = file_get_contents('php://input', false, null, 0, $maxBytes + 1);
if ($raw === false || strlen($raw) > $maxBytes) {
    json_response(['ok' => false, 'error' => 'payload_too_large'], 413);
}
$data = json_decode($raw, true);
if (!is_array($data)) json_response(['ok' => false, 'error' => 'invalid_json'], 400);

$event = trim((string)($data['event'] ?? ''));
$callbackId = trim((string)($data['callback_id'] ?? ''));
$requestId = trim((string)($data['request_id'] ?? ''));
$receiptId = trim((string)($data['receipt_id'] ?? ''));
$status = strtoupper(trim((string)($data['status'] ?? '')));
$detail = trim((string)($data['detail'] ?? ''));
$printer = trim((string)($data['printer'] ?? ''));
$occurredAt = trim((string)($data['occurred_at'] ?? ''));
$allowed = ['QUEUED', 'PRINTING', 'SUCCESS', 'FAILED', 'PARTIAL', 'UNKNOWN', 'DUPLICATE', 'RETRY_QUEUED'];
if ($event !== 'print.status' || $receiptId === '' || strlen($receiptId) > 80 || !in_array($status, $allowed, true)) {
    json_response(['ok' => false, 'error' => 'invalid_callback_fields'], 422);
}
if ($callbackId !== '' && strlen($callbackId) > 80) {
    json_response(['ok' => false, 'error' => 'invalid_callback_id'], 422);
}

try {
    $pdo = sqlite_db($config);
    $truncate = static fn(string $value, int $length): string => function_exists('mb_substr')
        ? mb_substr($value, 0, $length, 'UTF-8') : substr($value, 0, $length);
    $stmt = $pdo->prepare('INSERT OR IGNORE INTO print_events
        (receipt_id, status, message, event_time, received_at, payload_json,
         callback_id, request_id, event_name, printer_name, device_occurred_at)
        VALUES (:receipt_id, :status, :message, :event_time, :received_at, :payload_json,
         :callback_id, :request_id, :event_name, :printer_name, :device_time)');
    $now = gmdate('Y-m-d\TH:i:s\Z');
    $stmt->execute([
        ':receipt_id' => $truncate($receiptId, 80),
        ':status' => $status,
        ':message' => $truncate($detail, 500),
        ':event_time' => $occurredAt !== '' ? $truncate($occurredAt, 40) : $now,
        ':received_at' => $now,
        ':payload_json' => $raw,
        ':callback_id' => $callbackId !== '' ? $callbackId : null,
        ':request_id' => $requestId !== '' ? $truncate($requestId, 80) : null,
        ':event_name' => $event,
        ':printer_name' => $printer !== '' ? $truncate($printer, 120) : null,
        ':device_time' => $occurredAt !== '' ? $truncate($occurredAt, 40) : null,
    ]);
    $inserted = $stmt->rowCount() > 0;
    json_response([
        'ok' => true, 'saved' => true, 'duplicate' => !$inserted,
        'callback_id' => $callbackId, 'receipt_id' => $receiptId, 'status' => $status,
    ]);
} catch (Throwable $e) {
    error_log('Himawari callback error: ' . $e->getMessage());
    json_response(['ok' => false, 'error' => 'database_error'], 500);
}
