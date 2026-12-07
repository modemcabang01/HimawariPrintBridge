package id.himawari.printbridge

import android.util.Base64
import org.json.JSONObject
import java.nio.charset.Charset

data class ReceiptLine(val name: String, val qty: String, val price: String, val total: String)
data class Receipt(
    val id: String, val store: String, val date: String, val cashier: String,
    val items: List<ReceiptLine>, val subtotal: String, val discount: String,
    val tax: String, val grandTotal: String, val payment: String, val footer: String
) {
    companion object {
        fun fromDeepLink(uri: android.net.Uri): Receipt {
            val raw = uri.getQueryParameter("data") ?: error("Parameter data tidak ada")
            val json = String(Base64.decode(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
            val o = JSONObject(json)
            val arr = o.optJSONArray("items") ?: org.json.JSONArray()
            val lines = (0 until arr.length()).map { i ->
                val x = arr.getJSONObject(i)
                ReceiptLine(x.optString("name"), x.optString("qty", "1"), x.optString("price"), x.optString("total"))
            }
            return Receipt(
                o.optString("id"), o.optString("store", "TOKO"), o.optString("date"),
                o.optString("cashier"), lines, o.optString("subtotal"), o.optString("discount"),
                o.optString("tax"), o.optString("grand_total"), o.optString("payment"), o.optString("footer", "Terima kasih")
            )
        }
    }
}

object EscPos {
    private val enc: Charset = Charset.forName("CP437")
    private fun txt(s: String) = s.replace("’", "'").replace("–", "-").toByteArray(enc)
    private fun cmd(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
    private fun line(s: String) = txt(s + "\n")
    private fun moneyRow(label: String, value: String): ByteArray {
        val left = label.take(19)
        val right = value.takeLast(12)
        return line(left + " ".repeat((32-left.length-right.length).coerceAtLeast(1)) + right)
    }
    fun encode(r: Receipt): ByteArray {
        val out = ArrayList<Byte>()
        fun add(b: ByteArray) { b.forEach { out.add(it) } }
        add(cmd(0x1B,0x40)); add(cmd(0x1B,0x61,0x01)); add(cmd(0x1B,0x45,0x01))
        add(line(r.store.take(32))); add(cmd(0x1B,0x45,0x00)); add(cmd(0x1B,0x61,0x00))
        if (r.date.isNotBlank()) add(line(r.date))
        if (r.cashier.isNotBlank()) add(line("Kasir: ${r.cashier}"))
        add(line("--------------------------------"))
        r.items.forEach {
            add(line(it.name.take(32)))
            add(line(" ${it.qty} x ${it.price} ${it.total}".take(32)))
        }
        add(line("--------------------------------"))
        add(moneyRow("Subtotal", r.subtotal)); add(moneyRow("Diskon", r.discount))
        if (r.tax.isNotBlank()) add(moneyRow("Pajak", r.tax))
        add(cmd(0x1B,0x45,0x01)); add(moneyRow("TOTAL", r.grandTotal)); add(cmd(0x1B,0x45,0x00))
        if (r.payment.isNotBlank()) add(line("Bayar: ${r.payment}"))
        add(cmd(0x1B,0x61,0x01)); add(line(r.footer.take(32))); add(line("No: ${r.id}".take(32)))
        add(cmd(0x1B,0x64,0x04)); add(cmd(0x1D,0x56,0x00))
        return out.toByteArray()
    }
}
