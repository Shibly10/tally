package app.tally.domain

import android.content.Context
import app.tally.data.model.NoteEntity
import app.tally.data.model.NoteItemEntity
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TxSource
import app.tally.data.model.TxType
import app.tally.data.repo.LedgerRepository
import app.tally.notify.NoteAlarms
import java.time.LocalDate

/** Every write to a note goes through here so its reminder alarm stays in step. */
class NotesService(
    private val context: Context,
    private val repo: LedgerRepository,
) {
    suspend fun save(note: NoteEntity, items: List<NoteItemEntity>): NoteEntity {
        val id = repo.saveNote(note, items)
        val saved = note.copy(id = id)
        NoteAlarms.schedule(context, saved)
        return saved
    }

    suspend fun update(note: NoteEntity) {
        repo.updateNote(note)
        NoteAlarms.schedule(context, note)
    }

    suspend fun delete(note: NoteEntity) {
        NoteAlarms.cancel(context, note.id)
        repo.deleteNote(note)
    }

    /** Done, or rolled to the next date for a repeating note. Reminder follows. */
    suspend fun complete(note: NoteEntity, today: LocalDate): NoteEntity {
        val after = repo.completeNote(note, today)
        NoteAlarms.schedule(context, after)
        return after
    }

    suspend fun reopen(note: NoteEntity) {
        repo.reopenNote(note)
        NoteAlarms.schedule(context, note.copy(done = false))
    }

    /**
     * For a note with an amount: log the expense and mark the note done in one go.
     * Returns the new transaction id so the caller can offer undo.
     */
    suspend fun completeAndLog(note: NoteEntity, today: LocalDate): Long {
        val amount = note.amountCents ?: 0L
        val txId = repo.addTransaction(
            TransactionEntity(
                amountCents = amount,
                type = TxType.EXPENSE,
                categoryId = note.categoryId,
                title = note.title,
                note = note.body?.takeIf { it.isNotBlank() },
                epochDay = today.toEpochDay(),
                source = TxSource.MANUAL,
            ),
        )
        complete(note, today)
        return txId
    }

    /** Best match among open notes for a phrase like "dentist" or "the plumber". */
    suspend fun findOpen(query: String): NoteEntity? {
        val needle = query.lowercase().trim().removePrefix("the ").trim()
        if (needle.isBlank()) return null
        val open = repo.activeNotes()
        return open.firstOrNull { it.title.equals(needle, ignoreCase = true) }
            ?: open.firstOrNull { it.title.lowercase().contains(needle) }
            ?: open.firstOrNull { needle.contains(it.title.lowercase()) && it.title.length > 3 }
    }
}
