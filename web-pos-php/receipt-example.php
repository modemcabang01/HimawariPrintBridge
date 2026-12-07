<?php
// Demo: ubah nilai ini sesuai server POS Anda.
$payload = [
    "id" => "INV-" . date("Ymd-His"),
    "request_id" => "REQ-" . bin2hex(random_bytes(6)),
    "store" => "TOKO HIMAWARI",
    "date" => date("d-m-Y H:i:s"),
    "cashier" => "Kasir 01",
    "items" => [
        ["name" => "Produk Contoh", "qty" => "2", "price" => "5.000", "total" => "10.000"]
    ],
    "subtotal" => "10.000",
    "discount" => "0",
    "tax" => "0",
    "grand_total" => "10.000",
    "payment" => "Tunai",
    "footer" => "Terima kasih",
    // Opsional: isi URL dan token callback server Anda.
    // "callback_url" => "https://domain-anda/print-callback.php",
    // "callback_token" => "GANTI_TOKEN_RAHASIA"
];

$json = json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
$data = rtrim(strtr(base64_encode($json), '+/', '-_'), '=');
$deepLink = "himawariprint://print?data=" . rawurlencode($data);
?>
<!doctype html>
<html lang="id">
<head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Test Himawari Print Bridge</title></head>
<body>
    <h2>Test cetak Himawari Print Bridge</h2>
    <p>Tekan tombol untuk membuka aplikasi dan mengirim struk uji.</p>
    <a href="<?= htmlspecialchars($deepLink, ENT_QUOTES, 'UTF-8') ?>">Cetak struk</a>
    <script>
        const auto = new URLSearchParams(location.search).get('auto');
        if (auto === '1') location.href = <?= json_encode($deepLink) ?>;
    </script>
</body>
</html>
