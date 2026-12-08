<?php
declare(strict_types=1);
require __DIR__ . '/_bootstrap.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    header('Allow: POST');
    json_response(['ok' => false, 'error' => 'method_not_allowed', 'allowed' => ['POST']], 405);
}
require_bridge_token($config);

$maxBytes = max(1024, (int)($config['max_body_bytes'] ?? 65536));
$raw = file_get_contents('php://input');
if ($raw === false || strlen($raw) > $maxBytes) {
    json_response(['ok' => false, 'error' => 'request_too_large_or_unreadable'], 413);
}
$payload = json_decode($raw, true);
if (!is_array($payload)) json_response(['ok' => false, 'error' => 'invalid_json'], 400);

$receiptId = trim((string)($payload['receipt_id'] ?? $payload['receiptId'] ?? ''));
$status = strtoupper(trim((string)($payload['status'] ?? $payload['state'] ?? '')));
// CallbackClient Android v0.4.0 mengirim detail, bukan message.
$message = $payload['detail'] ?? $payload['message'] ?? $payload['error'] ?? null;
if (is_array($message) || is_object($message)) $message = json_encode($message, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
$message = $message === null ? null : substr((string)$message, 0, 2000);
$eventTime = $payload['occurred_at'] ?? $payload['timestamp'] ?? $payload['event_time'] ?? null;
$eventTime = $eventTime === null ? null : substr((string)$eventTime, 0, 100);
$allowed = ['QUEUED', 'PRINTING', 'SUCCESS', 'FAILED', 'PARTIAL', 'UNKNOWN', 'DUPLICATE', 'RETRY_QUEUED'];

if ($receiptId === '' || !in_array($status, $allowed, true)) {
    json_response(['ok' => false, 'error' => 'invalid_callback_fields', 'allowed_statuses' => $allowed], 422);
}

try {
    $pdo = sqlite_db($config);
    $stmt = $pdo->prepare('INSERT INTO print_events
        (receipt_id, status, message, event_time, received_at, payload_json)
        VALUES (:receipt_id, :status, :message, :event_time, :received_at, :payload_json)');
    $stmt->execute([
        ':receipt_id' => substr($receiptId, 0, 190),
        ':status' => $status,
        ':message' => $message,
        ':event_time' => $eventTime,
        ':received_at' => gmdate('c'),
        ':payload_json' => $raw,
    ]);
    json_response(['ok' => true, 'saved' => true, 'event_id' => (int)$pdo->lastInsertId(), 'receipt_id' => $receiptId, 'status' => $status], 201);
} catch (Throwable $e) {
    json_response(['ok' => false, 'error' => 'callback_save_failed', 'message' => $e->getMessage()], 500);
}
