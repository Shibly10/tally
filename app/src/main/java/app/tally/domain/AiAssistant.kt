package app.tally.domain

import app.tally.ai.ChatTurn
import app.tally.ai.LlmException
import app.tally.ai.LlmProviders
import app.tally.ai.ProviderConfig
import app.tally.ai.Role
import app.tally.data.model.BillingCycle
import app.tally.data.model.RepeatCycle
import app.tally.data.model.TxSource
import app.tally.data.repo.LedgerRepository
import app.tally.data.repo.SecretStore
import app.tally.data.repo.SettingsStore
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first

/**
 * Sends the user's line plus a compact ledger summary to the configured model, asks for a
 * JSON object of actions, executes those actions locally, and composes the reply.
 *
 * The model only ever sees aggregates and recent titles, never the full database, and it
 * never computes a verdict: affordability answers come from [MonthSnapshot.verdict].
 */
class AiAssistant(
    private val repo: LedgerRepository,
    private val settings: SettingsStore,
    private val secrets: SecretStore,
    private val executor: ActionExecutor,
) {
    fun currentConfig(): ProviderConfig? {
        val ai = settings.ai.value
        val kind = ai.provider ?: return null
        val key = secrets.get(SecretStore.apiKeyName(kind.name)) ?: return null
        return ProviderConfig(kind, ai.modelFor(kind), ai.baseUrlFor(kind), key)
    }

    val isConfigured: Boolean get() = currentConfig() != null

    suspend fun handle(text: String, history: List<ChatTurn>, source: TxSource): AssistantReply {
        val config = currentConfig() ?: throw LlmException("No AI provider configured")
        val cap = settings.ai.value.monthlyTokenCap
        if (cap > 0 && settings.usage.value.totalTokens >= cap) {
            throw LlmException("Monthly token cap reached (${settings.usage.value.totalTokens} of $cap)")
        }

        val today = LocalDate.now()
        val system = buildSystemPrompt(today)
        val turns = history.takeLast(MAX_HISTORY) + ChatTurn(Role.USER, text)
        val result = LlmProviders.create(config).complete(system, turns, jsonMode = true)
        settings.recordUsage(config.model, result.inputTokens, result.outputTokens)

        val parsed = parse(result.text)
        val outcomes = parsed.actions.map { executor.execute(it, source, today) }
        val reply = buildString {
            if (parsed.reply.isNotBlank()) append(parsed.reply.trim())
            outcomes.forEach { outcome ->
                if (isNotEmpty()) append("\n\n")
                append(outcome.text)
            }
            if (isEmpty()) append("Done.")
        }
        // One undo per reply: the first transaction written, which is what people expect.
        return AssistantReply(reply, outcomes.firstNotNullOfOrNull { it.undoTransactionId })
    }

    private suspend fun buildSystemPrompt(today: LocalDate): String {
        val month = YearMonth.from(today)
        val snap = repo.snapshot(month, today)
        val categories = repo.getCategories()
        val expenseCategories = categories.filter { !it.forIncome }.joinToString(", ") { it.name }
        val recent = repo.observeRecent(8).first()
        val allSubs = repo.allSubscriptions()

        return buildString {
            appendLine("You are Tally, a budgeting assistant inside a private personal-finance app. Currency is USD.")
            appendLine("Today is ${Dates.formatLong(today)}.")
            appendLine()
            appendLine("LEDGER SNAPSHOT (${Dates.formatMonth(month)}):")
            if (snap.isConfigured) {
                appendLine("- budget ${Money.format(snap.budgetCents)}, spent ${Money.format(snap.spentCents)}, remaining ${Money.format(snap.remainingCents)}")
                if (snap.rolloverCents < 0) appendLine("- the budget already absorbs ${Money.format(-snap.rolloverCents)} overspent last month")
                if (snap.rolloverCents > 0) appendLine("- the budget includes ${Money.format(snap.rolloverCents)} left over from last month")
                appendLine("- safe to spend today ${Money.format(snap.safeTodayCents)}, ${snap.daysLeft} days left, daily pace ${Money.format(snap.dailyPaceCents)}")
                if (snap.upcomingCents > 0) appendLine("- subscriptions still due this month ${Money.format(snap.upcomingCents)}")
            } else {
                appendLine("- no budget or savings goal set yet")
            }
            appendLine("- income so far ${Money.format(snap.incomeCents)}")
            if (recent.isNotEmpty()) {
                appendLine("- recent: " + recent.joinToString("; ") {
                    "${it.tx.title} ${Money.formatSigned(it.tx.amountCents, it.tx.type)} (${Dates.formatShort(LocalDate.ofEpochDay(it.tx.epochDay))})"
                })
            }
            if (allSubs.isNotEmpty()) {
                appendLine("- subscriptions: " + allSubs.joinToString("; ") {
                    "${it.name} ${Money.format(it.amountCents)} ${it.cycle.label.lowercase()}, next ${Dates.formatShort(LocalDate.ofEpochDay(it.nextDueEpochDay))}"
                })
            } else {
                appendLine("- subscriptions: none")
            }
            val openNotes = repo.activeNotes().take(12)
            if (openNotes.isNotEmpty()) {
                appendLine("- open notes: " + openNotes.joinToString("; ") { n ->
                    buildString {
                        append(n.title)
                        n.dueEpochDay?.let { append(" (${Dates.dueLabel(LocalDate.ofEpochDay(it), n.dueMinute, today)})") }
                        n.amountCents?.let { append(" ${Money.format(it)}") }
                    }
                })
            }
            appendLine()
            appendLine("Expense categories (pick one exactly): $expenseCategories")
            appendLine()
            appendLine("Respond with ONLY a JSON object, no markdown, in this shape:")
            appendLine("""{"reply": "one or two short friendly sentences", "actions": [ ... ]}""")
            appendLine("Allowed actions (amounts are plain numbers in dollars):")
            appendLine("""- {"type":"add_expense","amount":6.5,"title":"Coffee","category":"Dining","days_ago":0}""")
            appendLine("""- {"type":"add_income","amount":2400,"title":"Paycheck","days_ago":0}""")
            appendLine("""- {"type":"can_afford","amount":80,"title":"shoes"}""")
            appendLine("""- {"type":"set_budget","amount":1300}""")
            appendLine("""- {"type":"set_savings_goal","amount":500}""")
            appendLine("""- {"type":"add_subscription","name":"Netflix","amount":15.49,"cycle":"monthly","next_due":"2026-12-20"}""")
            appendLine("""- {"type":"remove_subscription","name":"Netflix"}""")
            appendLine("""- {"type":"add_note","title":"Call dentist","body":null,"due":"2026-12-11","time":"15:00","remind":true,"amount":null,"items":[],"repeat":"none","pinned":false}""")
            appendLine("""- {"type":"complete_note","title":"dentist"}""")
            appendLine("Notes are sticky notes: tasks, lists (use items), reminders, or planned payments (amount). due/time/amount may be null; repeat is none|daily|weekly|monthly|yearly.")
            appendLine("Use complete_note when the user says they did something that matches an open note.")
            appendLine("IMPORTANT: add_expense is ONLY for money already spent (past tense: spent, paid, bought). Anything the user still needs to do, pay, buy or remember, or anything with a future date, is add_note, with amount set if a sum is mentioned. 'pay rent 1200 on the 15th' is add_note with amount 1200, not add_expense. 'rent 1200' alone with no verb is ambiguous: ask in the reply with no actions.")
            appendLine("Use remove_subscription when the user wants to cancel, remove, delete or stop a subscription; use the name from the subscriptions list. If next_due is unknown for add_subscription, omit it.")
            appendLine("Rules:")
            appendLine("- NEVER say you added, removed, cancelled, logged or changed anything unless you emit the matching action. The app confirms what actually happened after your reply, so your reply should not claim results.")
            appendLine("- Use an empty actions list for questions, advice or chit-chat.")
            appendLine("- Never compute totals, remaining amounts or verdicts yourself; the app appends exact figures after your reply. For 'can I afford X' emit can_afford and keep the reply to a few words.")
            appendLine("- Do not restate what was logged; the app says that. Keep the reply under 40 words, warm, no emojis, no markdown.")
            appendLine("- Titles are short and capitalized. cycle is one of weekly, monthly, quarterly, yearly.")
            appendLine("- Only log what the user clearly stated. If an amount is missing, ask for it in the reply with no actions.")
            appendLine("- A message with several lines is several separate entries: emit one action per line.")
            append("- You are not a financial adviser; keep suggestions practical and tied to the snapshot above.")
        }
    }

    /**
     * Turns OCR text into a receipt draft. The offline parser runs first and fills any field
     * the model leaves out, so a flaky answer never produces an empty sheet.
     */
    suspend fun extractReceipt(ocrText: String, today: LocalDate = LocalDate.now()): ReceiptDraft {
        val config = currentConfig() ?: throw LlmException("No AI provider configured")
        val cap = settings.ai.value.monthlyTokenCap
        if (cap > 0 && settings.usage.value.totalTokens >= cap) {
            throw LlmException("Monthly token cap reached")
        }
        val categories = repo.getCategories().filter { !it.forIncome }.joinToString(", ") { it.name }
        val system = buildString {
            appendLine("You read receipts for a personal expense tracker. Currency is USD. Today is ${today}.")
            appendLine("Respond with ONLY a JSON object, no markdown:")
            appendLine("""{"merchant":"Store name","total":12.34,"date":"YYYY-MM-DD","category":"one of the list","items":[{"name":"Item","amount":1.99}]}""")
            appendLine("Rules: total is the final amount paid, not the subtotal. If a field is unreadable use null.")
            appendLine("Keep item names short. Skip tax, tip, subtotal, change and payment lines from items.")
            append("Categories: $categories")
        }
        val result = LlmProviders.create(config).complete(
            system,
            listOf(ChatTurn(Role.USER, ocrText.take(6000))),
            jsonMode = true,
        )
        settings.recordUsage(config.model, result.inputTokens, result.outputTokens)

        val fallback = ReceiptParser.parse(ocrText, today)
        val json = extractJsonObject(result.text) ?: return fallback
        val items = buildList {
            val array = json.optJSONArray("items") ?: JSONArray()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name")
                if (name.isBlank()) continue
                add(ReceiptItem(name, Money.parse(item.optString("amount"))))
            }
        }
        return ReceiptDraft(
            merchant = json.optString("merchant").ifBlank { fallback.merchant },
            totalCents = Money.parse(json.optString("total")) ?: fallback.totalCents,
            date = runCatching { LocalDate.parse(json.optString("date")) }.getOrNull() ?: fallback.date,
            categoryName = json.optString("category").ifBlank { null } ?: fallback.categoryName,
            items = items.ifEmpty { fallback.items },
            rawText = ocrText,
            parsedBy = "ai",
        )
    }

    /** One practical sentence for the periodic check-in notification. Figures come from the app. */
    suspend fun checkinTip(snap: MonthSnapshot): String {
        val config = currentConfig() ?: throw LlmException("No AI provider configured")
        val cap = settings.ai.value.monthlyTokenCap
        if (cap > 0 && settings.usage.value.totalTokens >= cap) throw LlmException("Monthly token cap reached")
        val categories = repo.observeCategoryTotalsThisMonth(snap.month)
        val system = buildString {
            appendLine("You write one short, practical sentence (max 25 words) for a budgeting app's check-in notification.")
            appendLine("Plain text, no numbers you were not given, no emojis, no greeting, no markdown.")
            appendLine("Month ${Dates.formatMonth(snap.month)}: budget ${Money.format(snap.budgetCents)}, spent ${Money.format(snap.spentCents)}, " +
                "remaining ${Money.format(snap.remainingCents)}, ${snap.daysLeft} days left, safe per day ${Money.format(snap.safeTodayCents)}, " +
                "projected month-end spend ${Money.format(snap.projectedSpendCents)}.")
            if (categories.isNotEmpty()) {
                append("Top categories: " + categories.joinToString(", ") { "${it.first} ${Money.format(it.second)}" })
            }
        }
        val result = LlmProviders.create(config).complete(system, listOf(ChatTurn(Role.USER, "Tip?")), jsonMode = false)
        settings.recordUsage(config.model, result.inputTokens, result.outputTokens)
        return result.text.trim().lines().firstOrNull().orEmpty().take(160)
    }

    private data class Parsed(val reply: String, val actions: List<AssistantAction>)

    private fun parse(raw: String): Parsed {
        val json = extractJsonObject(raw) ?: return Parsed(raw.trim(), emptyList())
        val reply = json.optString("reply")
        val actions = mutableListOf<AssistantAction>()
        val array = json.optJSONArray("actions") ?: JSONArray()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            toAction(item)?.let { actions.add(it) }
        }
        return Parsed(reply, actions)
    }

    private fun toAction(item: JSONObject): AssistantAction? {
        val cents = Money.parse(item.optString("amount")) ?: 0
        return when (item.optString("type")) {
            "add_expense" -> if (cents > 0) AssistantAction.AddExpense(
                cents = cents,
                title = item.optString("title").ifBlank { "Expense" },
                category = item.optString("category").ifBlank { null },
                daysAgo = item.optLong("days_ago", 0).coerceIn(0, 365),
            ) else null
            "add_income" -> if (cents > 0) AssistantAction.AddIncome(
                cents = cents,
                title = item.optString("title").ifBlank { "Income" },
                daysAgo = item.optLong("days_ago", 0).coerceIn(0, 365),
            ) else null
            "can_afford" -> if (cents > 0) AssistantAction.CanAfford(cents, item.optString("title").ifBlank { null }) else null
            "set_budget" -> if (cents > 0) AssistantAction.SetBudget(cents) else null
            "set_savings_goal" -> if (cents > 0) AssistantAction.SetSavingsGoal(cents) else null
            "add_subscription" -> {
                val cycle = BillingCycle.entries.firstOrNull { it.name.equals(item.optString("cycle"), ignoreCase = true) }
                    ?: BillingCycle.MONTHLY
                val nextDue = runCatching { LocalDate.parse(item.optString("next_due")) }.getOrNull()
                    ?: cycle.next(LocalDate.now())
                val name = item.optString("name")
                if (cents > 0 && name.isNotBlank()) AssistantAction.AddSubscription(name, cents, cycle, nextDue) else null
            }
            "remove_subscription" -> item.optString("name").takeIf { it.isNotBlank() }?.let { AssistantAction.RemoveSubscription(it) }
            "add_note" -> {
                val title = item.optString("title")
                if (title.isBlank()) return null
                val due = runCatching { LocalDate.parse(item.optString("due")) }.getOrNull()
                val minute = item.optString("time").takeIf { it.matches(Regex("""\d{1,2}:\d{2}""")) }
                    ?.split(":")?.let { it[0].toInt() * 60 + it[1].toInt() }
                val items = item.optJSONArray("items")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }.orEmpty()
                AssistantAction.AddNote(
                    title = title,
                    body = item.optString("body").takeIf { it.isNotBlank() && it != "null" },
                    due = due,
                    minute = if (due != null) minute else null,
                    remind = item.optBoolean("remind", false),
                    amountCents = cents.takeIf { it > 0 },
                    items = items.filter { it.isNotBlank() },
                    repeat = RepeatCycle.entries.firstOrNull { it.name.equals(item.optString("repeat"), ignoreCase = true) }
                        ?: RepeatCycle.NONE,
                    pinned = item.optBoolean("pinned", false),
                )
            }
            "complete_note" -> item.optString("title").takeIf { it.isNotBlank() }?.let { AssistantAction.CompleteNote(it) }
            else -> null
        }
    }

    private fun extractJsonObject(raw: String): JSONObject? {
        val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { JSONObject(cleaned.substring(start, end + 1)) }.getOrNull()
    }

    companion object {
        private const val MAX_HISTORY = 12
    }
}
