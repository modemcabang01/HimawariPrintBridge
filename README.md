# Himawari Print Bridge v0.3.1 — GitHub Ready

Android bridge untuk Web POS PHP → Android → Bluetooth Classic SPP → printer thermal 58 mm, termasuk PUTIAN POS58-01 / RPP02N.

## Fitur
- Deep link `himawariprint://print?data=...`
- Cetak otomatis saat menerima deep link.
- Printer Bluetooth Classic SPP dan pilihan perangkat paired.
- ESC/POS 58 mm, 32 kolom.
- Antrean satu worker dan retry koneksi Bluetooth.
- Anti-cetak-ganda berdasarkan ID transaksi (maksimum 300 ID terakhir).
- Riwayat lokal 100 pekerjaan: SUCCESS / FAILED / DUPLICATE.
- Callback HTTP POST opsional ke server PHP untuk status PRINTING / SUCCESS / FAILED / DUPLICATE.
- Tombol cetak tes dan muat ulang printer.

## Upload ke GitHub
1. Unduh ZIP ini dan ekstrak.
2. Buka repository `HimawariPrintBridge` di GitHub.
3. Upload **isi folder hasil ekstrak** ke root repository (bukan folder pembungkus).
4. Pastikan `.github/workflows/android.yml` berada di root.
5. Commit perubahan.
6. Buka Actions → Android APK → Run workflow.
7. Unduh artifact `HimawariPrintBridge-debug`.

Workflow memakai JDK 17 dan Gradle 8.9.

## Format deep link
PHP membuat JSON, encode Base64 URL-safe tanpa padding, lalu membuka:

`himawariprint://print?data=BASE64_URL_SAFE`

Contoh payload:

```json
{
  "id": "INV-2026-0001",
  "request_id": "REQ-2026-0001",
  "store": "TOKO HIMAWARI",
  "date": "07-12-2026 10:30",
  "cashier": "Kasir 01",
  "items": [
    {"name": "Produk A", "qty": "2", "price": "5.000", "total": "10.000"}
  ],
  "subtotal": "10.000",
  "discount": "0",
  "tax": "0",
  "grand_total": "10.000",
  "payment": "Tunai",
  "footer": "Terima kasih",
  "callback_url": "https://example.com/print-callback.php",
  "callback_token": "GANTI_TOKEN_RAHASIA"
}
```

`callback_url`, `request_id`, dan `callback_token` bersifat opsional. Callback memakai header `X-Bridge-Token`. Gunakan HTTPS untuk produksi dan validasi token di server. Callback dilakukan pada worker cetak; jika callback gagal, proses cetak lokal tetap berjalan.

## Catatan operasional
- Pair printer terlebih dahulu melalui Pengaturan Bluetooth Android.
- Pada Android 12+, izinkan akses perangkat Bluetooth saat diminta.
- `SUCCESS` berarti byte struk berhasil dikirim melalui socket Bluetooth, bukan konfirmasi sensor bahwa kertas benar-benar keluar.
- Riwayat dan anti-duplikasi tersimpan lokal pada perangkat; menghapus data aplikasi akan menghapusnya.
- Jangan gunakan HTTP cleartext untuk produksi. Konfigurasikan callback HTTPS.
- Versi ini belum mendukung USB OTG atau printer LAN.
- Encoding CP437 memiliki keterbatasan untuk karakter Unicode tertentu. Uji nama produk dan simbol pada printer target.
- Belum dikompilasi atau diuji fisik dalam sesi pembuatan paket ini. Jalankan GitHub Actions sebelum instalasi operasional.

## Struktur
- `app/` kode Android Kotlin
- `.github/workflows/android.yml` build APK otomatis
- `web-pos-php/` contoh PHP untuk deep link
