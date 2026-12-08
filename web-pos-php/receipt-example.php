<?php
$callbackUrl = 'http://192.168.20.107:8080/print-callback.php';
$callbackToken = 'GANTI_DENGAN_TOKEN_YANG_SAMA_DENGAN_CONFIG_PHP';

$payload = [
    "id" => "SQLITE-TEST-" . date("Ymd-His") . "-" . strtoupper(bin2hex(random_bytes(3))),
    "request_id" => "REQ-" . bin2hex(random_bytes(8)),
    "store" => "TOKO HIMAWARI - SQLITE TEST",
    "date" => date("d-m-Y H:i:s"),
    "cashier" => "Kasir Uji",
    "items" => [
        ["name" => "Produk Callback SQLite", "qty" => "1", "price" => "10.000", "total" => "10.000"]
    ],
    "subtotal" => "10.000",
    "discount" => "0",
    "tax" => "0",
    "grand_total" => "10.000",
    "payment" => "Tunai",
    "footer" => "Tes callback SQLite",
    "callback_url" => $callbackUrl,
    "callback_token" => $callbackToken
];

$json = json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
if ($json === false) exit("JSON error: " . json_last_error_msg());
$data = rtrim(strtr(base64_encode($json), '+/', '-_'), '=');
$deepLink = "himawariprint://print?data=" . rawurlencode($data);
?>
<!doctype html>
<html lang="id">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Himawari SQLite Callback Test</title>
<style>
body{font-family:Arial,sans-serif;max-width:520px;margin:32px auto;padding:0 16px;line-height:1.5}
a{display:block;padding:14px;background:#eee;border-radius:8px;color:#111;text-decoration:none}
</style>
</head>
<body>
<h2>Test cetak + callback SQLite</h2>
<p>ID: <strong><?= htmlspecialchars($payload['id'], ENT_QUOTES, 'UTF-8') ?></strong></p>
<a href="<?= htmlspecialchars($deepLink, ENT_QUOTES, 'UTF-8') ?>">CETAK STRUK UJI</a>
</body>
</html>
