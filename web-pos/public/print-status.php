<?php
declare(strict_types=1);
require_once __DIR__ . '/_bootstrap.php';

if (($_SERVER['REQUEST_METHOD'] ?? '') !== 'GET') {
    header('Allow: GET');
    json_response(['ok' => false, 'error' => 'method_not_allowed'], 405);
}
require_bridge_token($config);
$receiptId = trim((string)($_GET['receipt_id'] ?? ''));
if ($receiptId === '' || strlen($receiptId) > 80) {
    json_response(['ok' => false, 'error' => 'receipt_id_required'], 422);
}
try {
    $pdo = sqlite_db($config);
    $stmt = $pdo->prepare('SELECT receipt_id, status AS print_status, message AS detail,
        printer_name, event_time AS device_occurred_at, received_at AS server_received_at,
        request_id, callback_id FROM print_events WHERE receipt_id = :receipt_id
        ORDER BY id DESC LIMIT 1');
    $stmt->execute([':receipt_id' => $receiptId]);
    json_response(['ok' => true, 'latest' => $stmt->fetch() ?: null]);
} catch (Throwable $e) {
    error_log('Himawari status error: ' . $e->getMessage());
    json_response(['ok' => false, 'error' => 'database_error'], 500);
}
