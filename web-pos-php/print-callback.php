<?php
declare(strict_types=1);
header('Content-Type: application/json; charset=utf-8');

// Simpan token di environment/config server, jangan hardcode ke repository produksi.
$expectedToken = getenv('HIMAWARI_BRIDGE_TOKEN') ?: '';
$providedToken = $_SERVER['HTTP_X_BRIDGE_TOKEN'] ?? '';

if ($expectedToken === '' || !hash_equals($expectedToken, $providedToken)) {
    http_response_code(401);
    echo json_encode(['ok' => false, 'message' => 'Unauthorized']);
    exit;
}

if ($_SERVER['REQUEST_METHOD'] !== 'POST') {
    http_response_code(405);
    echo json_encode(['ok' => false, 'message' => 'POST required']);
    exit;
}

$input = json_decode(file_get_contents('php://input'), true);
if (!is_array($input)) {
    http_response_code(400);
    echo json_encode(['ok' => false, 'message' => 'Invalid JSON']);
    exit;
}

$required = ['request_id', 'receipt_id', 'status'];
foreach ($required as $key) {
    if (empty($input[$key])) {
        http_response_code(422);
        echo json_encode(['ok' => false, 'message' => "Missing $key"]);
        exit;
    }
}

$allowed = ['PRINTING', 'SUCCESS', 'FAILED', 'DUPLICATE', 'REJECTED'];
if (!in_array($input['status'], $allowed, true)) {
    http_response_code(422);
    echo json_encode(['ok' => false, 'message' => 'Invalid status']);
    exit;
}

// TODO PRODUKSI:
// Simpan event ke tabel print_jobs menggunakan PDO prepared statement.
// Gunakan request_id sebagai kunci idempotensi dan receipt_id sebagai relasi invoice.
// Jangan menganggap SUCCESS sebagai bukti sensor printer mendeteksi kertas keluar.

$logDir = __DIR__ . '/logs';
if (!is_dir($logDir)) {
    mkdir($logDir, 0750, true);
}
$record = [
    'received_at' => date(DATE_ATOM),
    'payload' => $input
];
file_put_contents(
    $logDir . '/print-callback-' . date('Y-m-d') . '.jsonl',
    json_encode($record, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES) . PHP_EOL,
    FILE_APPEND | LOCK_EX
);

echo json_encode(['ok' => true, 'message' => 'Callback diterima']);
