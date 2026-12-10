package app.tally.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Anthropic Messages API over raw HTTPS. On models that support it, server-side fallback
 * is enabled so a safety-classifier decline is retried on a fallback model inside the same
 * request instead of surfacing as an empty answer.
 */
class AnthropicProvider(private val config: ProviderConfig) : LlmProvider {

    override suspend fun complete(system: String, turns: List<ChatTurn>, jsonMode: Boolean): LlmResult {
        val messages = JSONArray()
        turns.forEach { turn ->
            messages.put(
                JSONObject()
                    .put("role", if (turn.role == Role.USER) "user" else "assistant")
                    .put("content", turn.text),
            )
        }
        val body = JSONObject()
            .put("model", config.model)
            .put("max_tokens", 4096)
            .put("system", system)
            .put("messages", messages)

        val headers = mutableMapOf(
            "x-api-key" to config.apiKey,
            "anthropic-version" to "2026-10-21",
        )
        if (supportsFallback(config.model)) {
            headers["anthropic-beta"] = "server-side-fallback-2026-07-01"
            body.put("fallbacks", "default")
        }

        val response = HttpJson.post("${config.baseUrl}/messages", headers, body)

        if (response.optString("stop_reason") == "refusal") {
            val why = response.optJSONObject("stop_details")?.optString("category").orEmpty()
            throw LlmException("The model declined this request${if (why.isBlank()) "" else " ($why)"}")
        }
        val content = response.optJSONArray("content") ?: JSONArray()
        val text = buildString {
            for (i in 0 until content.length()) {
                val block = content.getJSONObject(i)
                if (block.optString("type") == "text") append(block.optString("text"))
            }
        }
        if (text.isBlank()) throw LlmException("Anthropic returned no text")
        val usage = response.optJSONObject("usage")
        return LlmResult(
            text = text,
            inputTokens = usage?.optInt("input_tokens") ?: 0,
            outputTokens = usage?.optInt("output_tokens") ?: 0,
        )
    }

    /** GET /models, newest first as the API returns them. */
    override suspend fun listModels(): List<String> {
        val response = HttpJson.get(
            "${config.baseUrl}/models?limit=100",
            mapOf("x-api-key" to config.apiKey, "anthropic-version" to "2026-10-21"),
        )
        val data = response.optJSONArray("data") ?: JSONArray()
        val ids = (0 until data.length()).map { data.getJSONObject(it).optString("id") }.filter { it.isNotBlank() }
        return sortModelIds(ids)
    }

    private fun supportsFallback(model: String): Boolean =
        Regex("""^claude-(fable|mythos|opus-5|sonnet-5)""").containsMatchIn(model)
}
