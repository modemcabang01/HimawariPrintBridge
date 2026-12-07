package id.himawari.printbridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class PrintStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("printbridge", Context.MODE_PRIVATE)
    private val lock = Any()

    fun alreadyPrinted(id: String): Boolean = synchronized(lock) {
        val a = JSONArray(prefs.getString("printed_ids", "[]"))
        (0 until a.length()).any { a.optString(it) == id }
    }

    fun markPrinted(id: String) = synchronized(lock) {
        val a = JSONArray(prefs.getString("printed_ids", "[]"))
        if ((0 until a.length()).none { a.optString(it) == id }) a.put(id)
        while (a.length() > 300) a.remove(0)
        prefs.edit().putString("printed_ids", a.toString()).apply()
    }

    fun saveLastReceipt(receipt: Receipt) {
        prefs.edit().putString("last_receipt", receipt.toJson().toString()).apply()
    }

    fun lastReceipt(): Receipt? = synchronized(lock) {
        val raw = prefs.getString("last_receipt", null) ?: return@synchronized null
        try {
            Receipt.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    fun addHistory(id: String, status: String, detail: String) = synchronized(lock) {
        val a = JSONArray(prefs.getString("history", "[]"))
        a.put(
            JSONObject()
                .put("id", id)
                .put("at", System.currentTimeMillis())
                .put("status", status)
                .put("detail", detail)
        )
        while (a.length() > 100) a.remove(0)
        prefs.edit().putString("history", a.toString()).apply()
    }

    fun historyText(): String {
        val a = JSONArray(prefs.getString("history", "[]"))
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            "${o.optString("id")} • ${o.optString("status")} • ${o.optString("detail")}"
        }.reversed().joinToString("\n")
    }
}
