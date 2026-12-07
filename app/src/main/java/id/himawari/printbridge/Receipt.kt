package id.himawari.printbridge

import android.net.Uri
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
    val footer: String,
    val callbackUrl: String? = null,
    val requestId: String = "",
    val callbackToken: String? = null
) {
    companion object {
        fun fromDeepLink(uri: Uri): Receipt {
            val raw = uri.getQueryParameter("data")
                ?: error("Parameter data tidak ada")

            val decoded = Base64.decode(
                raw,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val obj = JSONObject(String(decoded, Charsets.UTF_8))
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

            fun optionalString(key: String): String? {
                if (!obj.has(key) || obj.isNull(key)) return null
                return obj.optString(key).takeIf { it.isNotBlank() }
            }

            val receiptId = obj.optString("id")
            return Receipt(
                id = receiptId,
                store = obj.optString("store", "TOKO"),
                date = obj.optString("date"),
                cashier = obj.optString("cashier"),
                items = lines,
                subtotal = obj.optString("subtotal"),
                discount = obj.optString("discount"),
                tax = obj.optString("tax"),
                grandTotal = obj.optString("grand_total"),
                payment = obj.optString("payment"),
                footer = obj.optString("footer", "Terima kasih"),
                callbackUrl = optionalString("callback_url"),
                requestId = optionalString("request_id") ?: receiptId,
                callbackToken = optionalString("callback_token")
            )
        }
    }
}
