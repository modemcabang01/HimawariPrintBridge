package id.himawari.printbridge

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
}
