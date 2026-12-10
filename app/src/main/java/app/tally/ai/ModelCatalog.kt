package app.tally.ai

/**
 * Turns a provider's raw model list, often a hundred ids including embedding, image,
 * audio and dated snapshot models, into something a person can choose from: a handful
 * of recommended chat models (newest per family) plus the full chat-capable list.
 */
object ModelCatalog {
    data class Curated(val recommended: List<String>, val all: List<String>)

    private val nonChat = listOf(
        "embedding", "embed", "imagen", "veo", "tts", "audio", "image", "live", "vision", "aqa",
        "learnlm", "robotics", "computer-use", "deep-research", "transcribe", "realtime",
        "moderation", "whisper", "dall-e", "sora", "babbage", "davinci", "instruct", "codex",
        "search", "rerank", "guard", "ocr",
    )

    /** Dated or numbered snapshots like -20250514, -2025-05-14, -05-20, -001. */
    private val snapshot = Regex("""-(\d{4}-\d{2}-\d{2}|\d{8}|\d{2}-\d{2}|\d{3})$""")

    fun curate(kind: ProviderKind, ids: List<String>): Curated {
        val chat = ids.filter { id -> nonChat.none { it in id.lowercase() } }
        val stable = chat.filter { id ->
            !snapshot.containsMatchIn(id) && "exp" !in id && "preview" !in id && "latest" !in id
        }
        val pool = stable.ifEmpty { chat }
        val recommended = when (kind) {
            ProviderKind.GEMINI -> pickFamilies(
                pool,
                listOf(
                    "flash-lite" to { id: String -> "flash-lite" in id },
                    "flash" to { id: String -> "flash" in id && "lite" !in id },
                    "pro" to { id: String -> "pro" in id },
                ),
            )
            ProviderKind.ANTHROPIC -> pickFamilies(
                pool,
                listOf(
                    "haiku" to { id: String -> "haiku" in id },
                    "sonnet" to { id: String -> "sonnet" in id },
                    "opus" to { id: String -> "opus" in id },
                    "fable" to { id: String -> "fable" in id },
                ),
            )
            ProviderKind.OPENAI_COMPATIBLE -> pool
                .filter { it.startsWith("gpt-") || Regex("""^o\d""").containsMatchIn(it) }
                .take(6)
        }
        return Curated(
            recommended = recommended.ifEmpty { chat.take(5) },
            all = chat,
        )
    }

    /** Newest id per family, relying on the list already being sorted newest first. */
    private fun pickFamilies(pool: List<String>, families: List<Pair<String, (String) -> Boolean>>): List<String> =
        families.mapNotNull { (_, matches) -> pool.firstOrNull(matches) }.distinct()
}
