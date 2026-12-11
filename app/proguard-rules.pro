# Himawari Print Bridge - aturan R8.
# createRfcommSocket dipanggil lewat refleksi pada kelas framework Android (tidak di-obfuscate), jadi tidak perlu aturan khusus.
# Pertahankan nomor baris agar stack trace dari perangkat bisa dibaca.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
