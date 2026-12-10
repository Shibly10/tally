package app.tally.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * A tiny JSON-over-HTTPS client on the platform's HttpURLConnection. No OkHttp, no Ktor:
 * three providers do not justify a megabyte of dependencies in a personal app.
 */
object HttpJson {
    suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: JSONObject,
        readTimeoutMs: Int = 90_000,
    ): JSONObject = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) {
            throw LlmException("Only https:// endpoints are allowed, got ${url.take(40)}")
        }
        val connection = (URL(url).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 20_000
            connection.readTimeout = readTimeoutMs
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw LlmException("HTTP $status: ${errorMessage(text)}")
            }
            try {
                JSONObject(text)
            } catch (e: JSONException) {
                throw LlmException("Provider returned something that is not JSON", e)
            }
        } catch (e: IOException) {
            throw LlmException("Network error: ${e.message ?: e.javaClass.simpleName}", e)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun get(
        url: String,
        headers: Map<String, String>,
        readTimeoutMs: Int = 30_000,
    ): JSONObject = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) {
            throw LlmException("Only https:// endpoints are allowed, got ${url.take(40)}")
        }
        val connection = (URL(url).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 20_000
            connection.readTimeout = readTimeoutMs
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw LlmException("HTTP $status: ${errorMessage(text)}")
            }
            try {
                JSONObject(text)
            } catch (e: JSONException) {
                throw LlmException("Provider returned something that is not JSON", e)
            }
        } catch (e: IOException) {
            throw LlmException("Network error: ${e.message ?: e.javaClass.simpleName}", e)
        } finally {
            connection.disconnect()
        }
    }

    private fun errorMessage(text: String): String {
        val fromJson = runCatching {
            val obj = JSONObject(text)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
        return fromJson ?: text.take(200).ifBlank { "no details" }
    }
}
