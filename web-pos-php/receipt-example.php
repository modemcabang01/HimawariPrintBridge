<?php
// Demo only: replace this data with a receipt returned by your POS backend.
$receipt = [
 "version"=>1, "type"=>"receipt",
 "store"=>["name"=>"HIMAWARI MART","address"=>"Gorontalo"],
 "transaction"=>["number"=>"INV-000123","date"=>date("d-m-Y H:i"),"cashier"=>"KASIR 01"],
 "items"=>[
  ["name"=>"KOPI ABC","qty"=>2,"price"=>5000,"total"=>10000],
  ["name"=>"GULA PASIR","qty"=>1,"price"=>18000,"total"=>18000]
 ],
 "subtotal"=>28000,"discount"=>0,"tax"=>0,"total"=>28000,
 "payment_method"=>"Tunai","payment"=>50000,"change"=>22000,
 "footer"=>"Terima kasih sudah berbelanja"
];
?>
<!doctype html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Demo Himawari Web POS</title>
<style>body{font:16px Arial;max-width:540px;margin:28px auto;padding:16px}button{padding:14px;margin:5px;font-size:16px}pre{white-space:pre-wrap;background:#eee;padding:12px}</style></head>
<body><h2>Demo Web POS</h2><p>Invoice: <?= htmlspecialchars($receipt["transaction"]["number"]) ?></p>
<button id="manual">Cetak Struk</button><button id="auto">Simulasikan transaksi selesai (auto)</button><p id="status">Siap.</p><pre id="preview"></pre>
<script>
const receipt = <?= json_encode($receipt, JSON_UNESCAPED_UNICODE|JSON_UNESCAPED_SLASHES) ?>;
function toBase64UrlUtf8(obj){
 const bytes=new TextEncoder().encode(JSON.stringify(obj));let bin="";
 bytes.forEach(b=>bin+=String.fromCharCode(b));
 return btoa(bin).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/,"");
}
function sendToHimawariPrintBridge(data){
 const payload=toBase64UrlUtf8(data);
 document.getElementById("status").textContent="Membuka Himawari Print Bridge...";
 location.href="himawariprint://print?v=1&payload="+payload;
}
document.getElementById("manual").onclick=()=>sendToHimawariPrintBridge(receipt);
document.getElementById("auto").onclick=()=>sendToHimawariPrintBridge(receipt);
document.getElementById("preview").textContent=JSON.stringify(receipt,null,2);
// Production: after successful server-side transaction commit, call sendToHimawariPrintBridge(receipt).
</script></body></html>
