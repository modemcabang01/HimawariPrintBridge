<?php
// Contoh: panggil setelah transaksi berhasil disimpan secara permanen ke database.
$receipt = [
  'id' => 'INV-2026-000123', // WAJIB unik per transaksi
  'store' => 'TOKO HIMAWARI',
  'date' => date('d-m-Y H:i'),
  'cashier' => 'Kasir 01',
  'items' => [
    ['name'=>'Air Mineral 600ml', 'qty'=>'2', 'price'=>'3.000', 'total'=>'6.000'],
    ['name'=>'Roti Cokelat', 'qty'=>'1', 'price'=>'5.000', 'total'=>'5.000'],
  ],
  'subtotal' => '11.000', 'discount' => '0', 'tax' => '0',
  'grand_total' => '11.000', 'payment' => 'Tunai',
  'footer' => 'Terima kasih sudah berbelanja'
];
$json = json_encode($receipt, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
$b64 = rtrim(strtr(base64_encode($json), '+/', '-_'), '=');
$deepLink = 'himawariprint://print?data=' . rawurlencode($b64);
?>
<a href="<?= htmlspecialchars($deepLink, ENT_QUOTES, 'UTF-8') ?>">Cetak struk</a>
<script>
// Otomatis setelah transaksi sukses: arahkan browser ke deep link.
// Pastikan hanya dipanggil sekali dari handler sukses transaksi.
function printReceiptWithBridge(url) { window.location.href = url; }
<?php if (isset($_GET['auto']) && $_GET['auto'] === '1'): ?>
printReceiptWithBridge(<?= json_encode($deepLink) ?>);
<?php endif; ?>
</script>
