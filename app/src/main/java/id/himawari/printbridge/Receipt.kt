package id.himawari.printbridge

import android.util.Base64
import org.json.JSONObject

data class ReceiptLine(
    val name: String,
    val qty: String,
    val price: String,
    val total: String
)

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
