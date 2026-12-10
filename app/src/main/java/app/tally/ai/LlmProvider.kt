package app.tally.ai

/**
 * The three adapters cover almost every hosted or local model people use. Anything that
 * speaks the OpenAI chat-completions shape (OpenAI, OpenRouter, Groq, Mistral, Together,
 * LM Studio, Ollama behind HTTPS) goes through [OPENAI_COMPATIBLE].
 */
enum class ProviderKind(
    val label: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val keyHint: String,
) {
    GEMINI(
        label = "Gemini",
        defaultModel = "gemini-3.8-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyHint = "Key from Google AI Studio. Save it, then pick a model from the live list.",
    ),
    ANTHROPIC(
        label = "Anthropic",
        defaultModel = "claude-opus-5-5",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        keyHint = "Key from the Anthropic Console. claude-haiku-5-5 is the budget option.",
    ),
    OPENAI_COMPATIBLE(
        label = "OpenAI-compatible",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1",
        keyHint = "Works with OpenAI, OpenRouter, Groq, Mistral and any chat/completions endpoint over HTTPS",
    ),
}

data class ProviderConfig(
    val kind: ProviderKind,
    val model: String,
    val baseUrl: String,
    val apiKey: String,
)

enum class Role { USER, ASSISTANT }

data class ChatTurn(val role: Role, val text: String)

data class LlmResult(val text: String, val inputTokens: Int, val outputTokens: Int)

/** Anything that stops a call from producing text: network, auth, quota, refusal, bad JSON. */
class LlmException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface LlmProvider {
    /**
     * One round trip. [jsonMode] asks the provider for a JSON object when it has a native
     * switch for that; the caller still parses defensively.
     */
    suspend fun complete(system: String, turns: List<ChatTurn>, jsonMode: Boolean): LlmResult

    /**
     * Model ids the key can use, newest-looking first. Names change too often to hardcode,
     * so the settings screen fills its dropdown from this.
     */
    suspend fun listModels(): List<String>
}

/** Sorts version-like ids so "3.8" lands above "3.1" and "2.5", then alphabetically. */
internal fun sortModelIds(ids: Collection<String>): List<String> {
    val version = Regex("""(\d+)(?:\.(\d+))?""")
    return ids.distinct().sortedWith(
        compareByDescending<String> { id ->
            version.find(id)?.let { m ->
                m.groupValues[1].toInt() * 100 + (m.groupValues[2].toIntOrNull() ?: 0)
            } ?: -1
        }.thenBy { it },
    )
}

object LlmProviders {
    fun create(config: ProviderConfig): LlmProvider = when (config.kind) {
        ProviderKind.GEMINI -> GeminiProvider(config)
        ProviderKind.ANTHROPIC -> AnthropicProvider(config)
        ProviderKind.OPENAI_COMPATIBLE -> OpenAiCompatibleProvider(config)
    }
}
