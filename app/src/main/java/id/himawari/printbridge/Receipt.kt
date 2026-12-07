package id.himawari.printbridge

import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import org.json.JSONArray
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
    val footer: String,
    val callbackUrl: String?,
    val callbackToken: String?,
    val requestId: String
) {
    companion object {
        fun fromDeepLink(uri: Uri): Receipt {
            require(uri.scheme == "himawariprint" && uri.host == "print") { "Deep link tidak dikenal" }
            val raw = uri.getQueryParameter("data") ?: error("Parameter data tidak ada")
            require(raw.length <= 100_000) { "Payload terlalu besar" }
            val json = String(
                Base64.decode(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                Charsets.UTF_8
            )
            val o = JSONObject(json)
            val id = o.optString("id").trim()
            require(id.isNotBlank()) { "ID transaksi wajib ada" }
            val arr = o.optJSONArray("items") ?: JSONArray()
            require(arr.length() <= 300) { "Jumlah item melebihi batas" }
            val lines = (0 until arr.length()).map { i ->
                val x = arr.getJSONObject(i)
                ReceiptLine(
                    x.optString("name").take(120),
                    x.optString("qty", "1").take(20),
                    x.optString("price").take(30),
                    x.optString("total").take(30)
                )
            }
            val callback = o.optString("callback_url").trim().takeIf { it.isNotBlank() && it != "null" }
            if (callback != null) {
                val u = Uri.parse(callback)
                require(u.scheme == "https" || u.scheme == "http") { "callback_url harus HTTP/HTTPS" }
                require(!u.host.isNullOrBlank()) { "Host callback_url tidak valid" }
            }
            return Receipt(
                id = id,
                store = o.optString("store", "TOKO").take(80),
                date = o.optString("date").take(40),
                cashier = o.optString("cashier").take(40),
                items = lines,
                subtotal = o.optString("subtotal").take(30),
                discount = o.optString("discount").take(30),
                tax = o.optString("tax").take(30),
                grandTotal = o.optString("grand_total").take(30),
                payment = o.optString("payment").take(40),
                footer = o.optString("footer", "Terima kasih").take(80),
                callbackUrl = callback,
                callbackToken = o.optString("callback_token").takeIf { it.isNotBlank() && it != "null" },
                requestId = o.optString("request_id", java.util.UUID.randomUUID().toString()).take(80)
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
        return line(left + " ".repeat((32 - left.length - right.length).coerceAtLeast(1)) + right)
    }
    fun encode(r: Receipt): ByteArray {
        val out = ArrayList<Byte>()
        fun add(b: ByteArray) { b.forEach { out.add(it) } }
        add(cmd(0x1B, 0x40))
        add(cmd(0x1B, 0x61, 0x01))
        add(cmd(0x1B, 0x45, 0x01))
        add(line(r.store.take(32)))
        add(cmd(0x1B, 0x45, 0x00))
        add(cmd(0x1B, 0x61, 0x00))
        if (r.date.isNotBlank()) add(line(r.date))
        if (r.cashier.isNotBlank()) add(line("Kasir: ${r.cashier}"))
        add(line("--------------------------------"))
        r.items.forEach {
            add(line(it.name.take(32)))
            add(line(" ${it.qty} x ${it.price} ${it.total}".take(32)))
        }
        add(line("--------------------------------"))
        add(moneyRow("Subtotal", r.subtotal))
        add(moneyRow("Diskon", r.discount))
        if (r.tax.isNotBlank()) add(moneyRow("Pajak", r.tax))
        add(cmd(0x1B, 0x45, 0x01))
        add(moneyRow("TOTAL", r.grandTotal))
        add(cmd(0x1B, 0x45, 0x00))
        if (r.payment.isNotBlank()) add(line("Bayar: ${r.payment}"))
        add(cmd(0x1B, 0x61, 0x01))
        add(line(r.footer.take(32)))
        add(line("No: ${r.id}".take(32)))
        add(cmd(0x1B, 0x64, 0x04))
        add(cmd(0x1D, 0x56, 0x00))
        return out.toByteArray()
    }
}
