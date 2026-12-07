package id.himawari.printbridge

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CallbackClient {
    fun post(
        receipt: Receipt,
        status: String,
        detail: String,
        printer: String?
    ): String {
        val endpoint = receipt.callbackUrl
            ?: return "callback tidak dikonfigurasi"

        val payload = JSONObject()
            .put("event", "print.status")
            .put("request_id", receipt.requestId)
            .put("receipt_id", receipt.id)
            .put("status", status)
            .put("detail", detail.take(500))
            .put("printer", printer ?: JSONObject.NULL)
            .put(
                "occurred_at",
                SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm:ssXXX",
                    Locale.US
                ).format(Date())
            )
            .toString()

        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.doOutput = true
            connection.setRequestProperty(
                "Content-Type",
                "application/json; charset=utf-8"
            )
            connection.setRequestProperty("Accept", "application/json")
            receipt.callbackToken?.let {
                connection.setRequestProperty("X-Bridge-Token", it)
            }

            connection.outputStream.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
                stream.flush()
            }

            val code = connection.responseCode
            val responseStream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val response = responseStream
                ?.bufferedReader()
                ?.use { reader -> reader.readText().take(500) }
                .orEmpty()

            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code $response")
            }
            return "callback HTTP $code"
        } finally {
            connection.disconnect()
        }
    }
}
