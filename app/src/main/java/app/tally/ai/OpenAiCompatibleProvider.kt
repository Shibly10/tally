package app.tally.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * The chat/completions shape shared by OpenAI and most other hosted and local servers.
 * No response_format is sent because many compatible servers reject it; the assistant
 * extracts the JSON object from the text instead.
 */
class OpenAiCompatibleProvider(private val config: ProviderConfig) : LlmProvider {

    override suspend fun complete(system: String, turns: List<ChatTurn>, jsonMode: Boolean): LlmResult {
        val messages = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        turns.forEach { turn ->
            messages.put(
                JSONObject()
                    .put("role", if (turn.role == Role.USER) "user" else "assistant")
                    .put("content", turn.text),
            )
        }
        val body = JSONObject()
            .put("model", config.model)
            .put("messages", messages)
            .put("temperature", 0.2)

        val response = HttpJson.post(
            "${config.baseUrl}/chat/completions",
            mapOf("Authorization" to "Bearer ${config.apiKey}"),
            body,
        )

        val choices = response.optJSONArray("choices")
        if (choices == null || choices.length() == 0) throw LlmException("Provider returned no choices")
        val message = choices.getJSONObject(0).optJSONObject("message")
        val text = message?.optString("content").orEmpty()
        if (text.isBlank()) throw LlmException("Provider returned an empty message")
        val usage = response.optJSONObject("usage")
        return LlmResult(
            text = text,
            inputTokens = usage?.optInt("prompt_tokens") ?: 0,
            outputTokens = usage?.optInt("completion_tokens") ?: 0,
        )
    }

    /** GET /models. Most compatible servers implement it; the ids come back unfiltered. */
    override suspend fun listModels(): List<String> {
        val response = HttpJson.get(
            "${config.baseUrl}/models",
            mapOf("Authorization" to "Bearer ${config.apiKey}"),
        )
        val data = response.optJSONArray("data") ?: JSONArray()
        val ids = (0 until data.length()).map { data.getJSONObject(it).optString("id") }.filter { it.isNotBlank() }
        return sortModelIds(ids)
    }
}
