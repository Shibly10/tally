package app.tally.ai

import org.json.JSONArray
import org.json.JSONObject

/** Google Gemini via the Generative Language REST API (generateContent). */
class GeminiProvider(private val config: ProviderConfig) : LlmProvider {

    override suspend fun complete(system: String, turns: List<ChatTurn>, jsonMode: Boolean): LlmResult {
        val contents = JSONArray()
        turns.forEach { turn ->
            contents.put(
                JSONObject()
                    .put("role", if (turn.role == Role.USER) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text))),
            )
        }
        val generation = JSONObject().put("temperature", 0.2)
        if (jsonMode) generation.put("responseMimeType", "application/json")

        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", contents)
            .put("generationConfig", generation)

        val url = "${config.baseUrl}/models/${config.model}:generateContent"
        val response = HttpJson.post(url, mapOf("x-goog-api-key" to config.apiKey), body)

        val candidates = response.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            val reason = response.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            throw LlmException(if (reason.isBlank()) "Gemini returned no answer" else "Gemini blocked the request: $reason")
        }
        val first = candidates.getJSONObject(0)
        val parts = first.optJSONObject("content")?.optJSONArray("parts")
        val text = buildString {
            if (parts != null) for (i in 0 until parts.length()) {
                append(parts.getJSONObject(i).optString("text"))
            }
        }
        if (text.isBlank()) {
            throw LlmException("Gemini stopped without text (${first.optString("finishReason", "unknown")})")
        }
        val usage = response.optJSONObject("usageMetadata")
        return LlmResult(
            text = text,
            inputTokens = usage?.optInt("promptTokenCount") ?: 0,
            outputTokens = usage?.optInt("candidatesTokenCount") ?: 0,
        )
    }

    /** GET /models, keeping only models that can generateContent. Follows pagination. */
    override suspend fun listModels(): List<String> {
        val ids = mutableListOf<String>()
        var pageToken: String? = null
        var pages = 0
        do {
            val url = "${config.baseUrl}/models?pageSize=100" + (pageToken?.let { "&pageToken=$it" } ?: "")
            val response = HttpJson.get(url, mapOf("x-goog-api-key" to config.apiKey))
            val models = response.optJSONArray("models") ?: JSONArray()
            for (i in 0 until models.length()) {
                val model = models.getJSONObject(i)
                val methods = model.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                val canGenerate = (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                if (canGenerate) ids += model.optString("name").removePrefix("models/")
            }
            pageToken = response.optString("nextPageToken").takeIf { it.isNotBlank() }
            pages++
        } while (pageToken != null && pages < 5)
        return sortModelIds(ids.filter { it.startsWith("gemini") })
    }
}
