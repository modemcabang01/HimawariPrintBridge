package id.himawari.printbridge

import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Locale

/**
 * ESC/POS 58 mm encoder (32 kolom).
 * Nilai harga tetap String mengikuti payload JSON dari Web POS.
 */
object EscPosEncoder {
    private const val WIDTH = 32
    private val printerCharset: Charset = Charset.forName("CP437")

    fun encode(receipt: Receipt): ByteArray {
        // v0.5.4: struk jadi dari TelokaPos dicetak apa adanya (lebar kolom sudah ditentukan server).
        if (!receipt.lines.isNullOrBlank() || !receipt.text.isNullOrBlank()) return encodeRaw(receipt)
        val output = ByteArrayOutputStream()

        fun command(vararg values: Int) {
            values.forEach { output.write(it and 0xFF) }
        }

        fun clean(value: String): String =
            value.replace("—", "-")
                .replace("–", "-")
                .replace("’", "'")
                .replace("é", "e")

        fun line(value: String = "") {
            output.write(clean(value).toByteArray(printerCharset))
            command(0x0A)
        }

        fun wrap(value: String) {
            var remaining = clean(value)
            while (remaining.length > WIDTH) {
                var cut = remaining.lastIndexOf(' ', WIDTH)
                if (cut <= 0) cut = WIDTH
                line(remaining.substring(0, cut))
                remaining = remaining.substring(cut).trimStart()
            }
            if (remaining.isNotEmpty()) line(remaining)
        }

        fun pair(label: String, value: String) {
            val left = label.take(WIDTH - 1)
            val right = value.takeLast(WIDTH - left.length - 1)
            val spaces = (WIDTH - left.length - right.length).coerceAtLeast(1)
            line(left + " ".repeat(spaces) + right)
        }

        command(0x1B, 0x40) // Initialize
        command(0x1B, 0x61, 0x01) // Center
        command(0x1B, 0x45, 0x01) // Bold
        wrap(receipt.store.uppercase(Locale.ROOT))
        command(0x1B, 0x45, 0x00)
        command(0x1B, 0x61, 0x00) // Left

        if (receipt.date.isNotBlank()) line("Tgl: ${receipt.date}")
        if (receipt.cashier.isNotBlank()) line("Kasir: ${receipt.cashier}")
        line("-".repeat(WIDTH))
        line("No: ${receipt.id}")

        receipt.items.forEach { item ->
            wrap(item.name)
            pair("${item.qty} x ${item.price}", item.total)
        }

        line("-".repeat(WIDTH))
        pair("Subtotal", receipt.subtotal)
        if (receipt.discount.isNotBlank() && receipt.discount != "0") {
            pair("Diskon", receipt.discount)
        }
        if (receipt.tax.isNotBlank() && receipt.tax != "0") {
            pair("Pajak", receipt.tax)
        }

        command(0x1B, 0x45, 0x01)
        pair("TOTAL", receipt.grandTotal)
        command(0x1B, 0x45, 0x00)

        if (receipt.payment.isNotBlank()) pair("Bayar", receipt.payment)

        command(0x1B, 0x61, 0x01)
        line()
        wrap(receipt.footer)
        line()
        line()
        line()
        command(0x1B, 0x61, 0x00)

        // Feed kertas saja; tidak mengirim perintah cutter.
        return output.toByteArray()
    }

    /** Mencetak teks/baris bergaya dari TelokaPos tanpa tata letak bawaan aplikasi. */
    private fun encodeRaw(receipt: Receipt): ByteArray {
        val output = ByteArrayOutputStream()
        fun command(vararg values: Int) { values.forEach { output.write(it and 0xFF) } }
        fun clean(value: String): String =
            value.replace("—", "-").replace("–", "-").replace("’", "'").replace("é", "e").replace("\n", " ")
        var bold = false
        var size = 1
        fun style(wantBold: Boolean, wantSize: Int) {
            if (wantBold != bold) { command(0x1B, 0x45, if (wantBold) 1 else 0); bold = wantBold }
            if (wantSize != size) { command(0x1D, 0x21, if (wantSize == 2) 0x11 else 0x00); size = wantSize }
        }
        fun put(value: String) {
            output.write(clean(value).toByteArray(printerCharset))
            command(0x0A)
        }
        command(0x1B, 0x40) // Initialize
        val styled = receipt.lines?.let { try { JSONArray(it) } catch (_: Exception) { null } }
        if (styled != null && styled.length() > 0) {
            for (i in 0 until styled.length()) {
                val item = styled.getJSONObject(i)
                style(item.optBoolean("b", false), if (item.optInt("s", 1) == 2) 2 else 1)
                put(item.optString("t"))
            }
        } else {
            (receipt.text ?: "").trimEnd().split("\n").forEach { put(it) }
        }
        style(false, 1)
        command(0x0A)
        command(0x0A)
        command(0x0A)
        return output.toByteArray()
    }
}
