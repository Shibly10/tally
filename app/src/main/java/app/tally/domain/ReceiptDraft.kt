package app.tally.domain

import java.time.LocalDate

/** What the scanner thinks a receipt says. The user edits it before it is saved. */
data class ReceiptDraft(
    val merchant: String,
    val totalCents: Long?,
    val date: LocalDate,
    val categoryName: String?,
    val items: List<ReceiptItem>,
    val rawText: String,
    /** "ai" or "offline", shown so the user knows how much to trust it. */
    val parsedBy: String,
)

data class ReceiptItem(val name: String, val amountCents: Long?)
