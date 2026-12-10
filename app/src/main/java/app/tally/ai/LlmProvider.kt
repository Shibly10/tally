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
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyHint = "Key from Google AI Studio",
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
}

object LlmProviders {
    fun create(config: ProviderConfig): LlmProvider = when (config.kind) {
        ProviderKind.GEMINI -> GeminiProvider(config)
        ProviderKind.ANTHROPIC -> AnthropicProvider(config)
        ProviderKind.OPENAI_COMPATIBLE -> OpenAiCompatibleProvider(config)
    }
}
