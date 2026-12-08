package id.himawari.printbridge

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CallbackClient {
    fun post(event: PendingCallback): String {
        val endpoint = event.receipt.callbackUrl
            ?: throw IllegalStateException("callback_url tidak dikonfigurasi")

        val payload = JSONObject()
            .put("event", "print.status")
            .put("callback_id", event.callbackId)
            .put("request_id", event.receipt.requestId)
            .put("receipt_id", event.receipt.id)
            .put("status", event.status)
            .put("detail", event.detail.take(500))
            .put("printer", event.printer ?: JSONObject.NULL)
            .put(
                "occurred_at",
                SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date())
            )
            .toString()

        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            event.receipt.callbackToken?.let { connection.setRequestProperty("X-Bridge-Token", it) }
            connection.outputStream.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
                stream.flush()
            }
            val code = connection.responseCode
            val responseStream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = responseStream?.bufferedReader()?.use { it.readText().take(1000) }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code $response")
            val json = try { JSONObject(response) } catch (_: Exception) {
                throw IllegalStateException("Respons callback bukan JSON valid")
            }
            if (!json.optBoolean("ok", false) || !json.optBoolean("saved", false)) {
                throw IllegalStateException("Server belum mengonfirmasi penyimpanan callback: $response")
            }
            return "callback HTTP $code"
        } finally {
            connection.disconnect()
        }
    }
}
