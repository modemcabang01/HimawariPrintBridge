# Himawari Print Bridge v0.3.1

Android bridge untuk Web POS PHP → Bluetooth Classic SPP → printer thermal 58 mm (termasuk PUTIAN POS58-01 / RPP02N).

## Fitur v0.3.1
- Deep link `himawariprint://print?data=...` tetap kompatibel dengan contoh PHP v0.3.0.
- Cetak otomatis saat aplikasi dibuka oleh link PHP.
- Satu worker executor agar pekerjaan cetak diproses serial.
- Anti-cetak-ganda berbasis ID transaksi (maksimum 300 ID terakhir).
- Riwayat lokal 100 pekerjaan terakhir: SUCCESS / FAILED / DUPLICATE.
- Reconnect retry dua kali untuk koneksi Bluetooth.
- Tombol muat ulang printer dan cetak tes.
- ESC/POS 58 mm, 32 kolom, pemotong kertas (jika printer mendukung).

## Build APK
1. Buka folder ini di Android Studio.
2. Gunakan JDK 17, Android Gradle Plugin 8.7.3, Gradle wrapper Android Studio yang sesuai.
3. Build > Build APK(s).
4. Pasang APK di Android.

## Pairing dan uji
1. Pair RPP02N dari Pengaturan Bluetooth Android terlebih dahulu.
2. Buka app, pilih printer dari daftar.
3. Cetak tes.
4. Buka `web-pos-php/receipt-example.php?auto=1` dari browser PHP yang sama untuk uji cetak otomatis.

## Integrasi PHP produksi
- Buat `id` unik dan permanen untuk setiap invoice (misalnya nomor faktur).
- Panggil deep link hanya setelah transaksi sukses di-commit.
- Jangan membuat ID baru ketika tombol cetak ditekan ulang; gunakan ID invoice yang sama agar anti-duplikasi bekerja.
- Jika perlu cetak ulang yang disengaja, sediakan mekanisme "izinkan cetak ulang" terpisah. Versi ini menolak ID yang sudah sukses dicetak.
- Hindari memasukkan data sensitif yang tidak diperlukan ke payload.

## Format JSON
`id`, `store`, `date`, `cashier`, `items[]` dengan `name`, `qty`, `price`, `total`, lalu `subtotal`, `discount`, `tax`, `grand_total`, `payment`, `footer`.

## Batasan yang perlu diketahui
- Deep link meluncurkan aplikasi dan memulai cetak otomatis, tetapi Android dapat menampilkan dialog izin/pemilihan atau membatasi aktivitas berdasarkan versi browser/OS.
- Riwayat dan anti-duplikasi disimpan lokal pada perangkat; bukan sinkronisasi server dan dapat hilang jika data aplikasi dihapus.
- Status SUCCESS berarti byte struk berhasil dikirim melalui socket Bluetooth, bukan bukti sensor printer bahwa kertas benar-benar keluar.
- Retry koneksi tidak menjamin pemulihan jika printer mati, kertas habis, atau koneksi putus setelah sebagian data terkirim. Untuk kasus itu status dapat FAILED dan perlu pemeriksaan kasir.
- Encoding CP437 memiliki keterbatasan karakter Indonesia/Unicode; uji simbol dan karakter khusus pada printer target.
- Tidak ada dukungan USB OTG/LAN pada versi ini.
- Callback balik ke PHP/browser belum disertakan. Riwayat di aplikasi menjadi sumber status lokal.
- Kode ini merupakan paket sumber MVP; belum dikompilasi atau diuji fisik oleh pembuat paket pada perangkat Anda. Uji kembali di iQOO 13 + RPP02N sebelum dipakai operasional.

## Struktur
- `app/` kode Android Kotlin
- `web-pos-php/` contoh pemanggilan PHP
