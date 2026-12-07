package id.himawari.printbridge

import android.util.Base64
import org.json.JSONObject
import java.nio.charset.Charset

data class ReceiptLine(val name: String, val qty: String, val price: String, val total: String)

data class Receipt(
    val id: String,
    val store: String,
    val date: String,
    val cashier: String,
    val items: List<ReceiptLine>,
    val subtotal: String,
    val discount: String,
    val tax: String,
    val grandTotal: String,
    val payment: String,
    val footer: String
) {
    companion object {
        fun fromDeepLink(uri: android.net.Uri): Receipt {
            val raw = uri.getQueryParameter("data")
                ?: error("Parameter data tidak ada")
            val json = String(
                Base64.decode(
                    raw,
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                ),
                Charsets.UTF_8
            )
            val obj = JSONObject(json)
            val array = obj.optJSONArray("items") ?: org.json.JSONArray()

            val lines = (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                ReceiptLine(
                    name = item.optString("name"),
                    qty = item.optString("qty", "1"),
                    price = item.optString("price"),
                    total = item.optString("total")
                )
            }

            return Receipt(
                id = obj.optString("id"),
                store = obj.optString("store", "TOKO"),
                date = obj.optString("date"),
                cashier = obj.optString("cashier"),
                items = lines,
                subtotal = obj.optString("subtotal"),
                discount = obj.optString("discount"),
                tax = obj.optString("tax"),
                grandTotal = obj.optString("grand_total"),
                payment = obj.optString("payment"),
                footer = obj.optString("footer", "Terima kasih")
            )
        }
    }
}

private object EscPosBytes {
    private val charset: Charset = Charset.forName("CP437")

    fun command(vararg values: Int): ByteArray =
        ByteArray(values.size) { index -> values[index].toByte() }

    fun text(value: String): ByteArray =
        value.replace("’", "'")
            .replace("–", "-")
            .toByteArray(charset)

    fun line(value: String): ByteArray = text("$value\n")

    fun moneyRow(label: String, value: String): ByteArray {
        val left = label.take(19)
        val right = value.takeLast(12)
        val spaces = (32 - left.length - right.length).coerceAtLeast(1)
        return line(left + " ".repeat(spaces) + right)
    }
}

object EscPos {
    fun encode(receipt: Receipt): ByteArray {
        val output = ArrayList<Byte>()

        fun append(bytes: ByteArray) {
            for (byte in bytes) output.add(byte)
        }

        append(EscPosBytes.command(0x1B, 0x40))
        append(EscPosBytes.command(0x1B, 0x61, 0x01))
        append(EscPosBytes.command(0x1B, 0x45, 0x01))
        append(EscPosBytes.line(receipt.store.take(32)))
        append(EscPosBytes.command(0x1B, 0x45, 0x00))
        append(EscPosBytes.command(0x1B, 0x61, 0x00))

        if (receipt.date.isNotBlank()) append(EscPosBytes.line(receipt.date))
        if (receipt.cashier.isNotBlank()) {
            append(EscPosBytes.line("Kasir: ${receipt.cashier}"))
        }

        append(EscPosBytes.line("--------------------------------"))
        for (item in receipt.items) {
            append(EscPosBytes.line(item.name.take(32)))
            append(
                EscPosBytes.line(
                    " ${item.qty} x ${item.price} ${item.total}".take(32)
                )
            )
        }

        append(EscPosBytes.line("--------------------------------"))
        append(EscPosBytes.moneyRow("Subtotal", receipt.subtotal))
        append(EscPosBytes.moneyRow("Diskon", receipt.discount))
        if (receipt.tax.isNotBlank()) {
            append(EscPosBytes.moneyRow("Pajak", receipt.tax))
        }

        append(EscPosBytes.command(0x1B, 0x45, 0x01))
        append(EscPosBytes.moneyRow("TOTAL", receipt.grandTotal))
        append(EscPosBytes.command(0x1B, 0x45, 0x00))

        if (receipt.payment.isNotBlank()) {
            append(EscPosBytes.line("Bayar: ${receipt.payment}"))
        }

        append(EscPosBytes.command(0x1B, 0x61, 0x01))
        append(EscPosBytes.line(receipt.footer.take(32)))
        append(EscPosBytes.line("No: ${receipt.id}".take(32)))
        append(EscPosBytes.command(0x1B, 0x64, 0x04))
        append(EscPosBytes.command(0x1D, 0x56, 0x00))

        return output.toByteArray()
    }
}
