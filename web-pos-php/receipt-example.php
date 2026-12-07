<?php
// Demo endpoint: /receipt-example.php?auto=1
// Ganti callback_url dengan URL endpoint PHP yang dapat dijangkau Android.
$receipt = [
    'id' => 'INV-2026-000123',
    'request_id' => bin2hex(random_bytes(16)),
    'store' => 'TOKO HIMAWARI',
    'date' => date('d-m-Y H:i'),
    'cashier' => 'Kasir 01',
    'items' => [
        ['name' => 'Air Mineral 600ml', 'qty' => '2', 'price' => '3.000', 'total' => '6.000'],
        ['name' => 'Roti Cokelat', 'qty' => '1', 'price' => '5.000', 'total' => '5.000'],
    ],
    'subtotal' => '11.000',
    'discount' => '0',
    'tax' => '0',
    'grand_total' => '11.000',
    'payment' => 'Tunai',
    'footer' => 'Terima kasih sudah berbelanja',
    'callback_url' => 'https://pos.example.com/api/print-callback.php',
    'callback_token' => 'GANTI_DENGAN_TOKEN_RAHASIA'
];

$json = json_encode($receipt, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
$b64 = rtrim(strtr(base64_encode($json), '+/', '-_'), '=');
$deepLink = 'himawariprint://print?data=' . rawurlencode($b64);
?>
<!doctype html>
<html lang="id">
<head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Uji Himawari Print Bridge</title></head>
<body>
    <a href="<?= htmlspecialchars($deepLink, ENT_QUOTES, 'UTF-8') ?>">Cetak struk</a>
    <?php if (($_GET['auto'] ?? '') === '1'): ?>
    <script>window.location.href = <?= json_encode($deepLink) ?>;</script>
    <?php endif; ?>
</body>
</html>
