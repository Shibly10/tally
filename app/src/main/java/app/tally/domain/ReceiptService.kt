package app.tally.domain

import android.net.Uri
import app.tally.ai.LlmException
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TxSource
import app.tally.data.model.TxType
import app.tally.data.receipt.ReceiptScanner
import app.tally.data.repo.LedgerRepository

/** Photo in, editable draft out, transaction saved on confirm. */
class ReceiptService(
    private val scanner: ReceiptScanner,
    private val ai: AiAssistant,
    private val repo: LedgerRepository,
) {
    fun newCaptureUri(): Uri = scanner.newCaptureUri()

    suspend fun read(uri: Uri): ReceiptDraft {
        val text = try {
            scanner.recognise(uri)
        } finally {
            scanner.discardCaptures()
        }
        if (text.isBlank()) throw IllegalStateException("No text found. Try a flatter, better-lit photo.")
        if (!ai.isConfigured) return ReceiptParser.parse(text)
        return try {
            ai.extractReceipt(text)
        } catch (e: LlmException) {
            ReceiptParser.parse(text).copy(parsedBy = "offline (AI unavailable: ${e.message})")
        }
    }

    suspend fun save(draft: ReceiptDraft, categoryId: Long?): Long {
        val total = draft.totalCents ?: throw IllegalArgumentException("Total is required")
        val note = draft.items
            .filter { it.name.isNotBlank() }
            .joinToString(", ") { item ->
                item.amountCents?.let { "${item.name} ${Money.format(it)}" } ?: item.name
            }
            .takeIf { it.isNotBlank() }
        return repo.addTransaction(
            TransactionEntity(
                amountCents = total,
                type = TxType.EXPENSE,
                categoryId = categoryId,
                title = draft.merchant.ifBlank { "Receipt" },
                note = note,
                epochDay = draft.date.toEpochDay(),
                source = TxSource.RECEIPT,
            ),
        )
    }
}
