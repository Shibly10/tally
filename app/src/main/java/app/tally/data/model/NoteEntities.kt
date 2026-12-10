package app.tally.data.model

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.time.LocalDate

enum class RepeatCycle(val label: String) {
    NONE("Once"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly");

    fun next(from: LocalDate): LocalDate = when (this) {
        NONE -> from
        DAILY -> from.plusDays(1)
        WEEKLY -> from.plusWeeks(1)
        MONTHLY -> from.plusMonths(1)
        YEARLY -> from.plusYears(1)
    }
}

/**
 * A sticky note that can be a task, a list, a reminder, or a planned payment. Everything is
 * optional except the title, so a note can be as light as two words.
 */
@Entity(tableName = "notes", indices = [Index("dueEpochDay"), Index("done")])
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String? = null,
    /** Index into the note palette, 0..5. */
    val color: Int = 0,
    val pinned: Boolean = false,
    val done: Boolean = false,
    val doneAt: Long? = null,
    val dueEpochDay: Long? = null,
    /** Minutes after midnight; null means all day. */
    val dueMinute: Int? = null,
    /** Fire a quiet notification at the due time (or 9am for all-day notes). */
    val remind: Boolean = false,
    val repeat: RepeatCycle = RepeatCycle.NONE,
    /** Planned spending. Counts against the budget until the note is done. */
    val amountCents: Long? = null,
    val categoryId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val isAllDay: Boolean get() = dueMinute == null
}

@Entity(
    tableName = "note_items",
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("noteId")],
)
data class NoteItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val text: String,
    val done: Boolean = false,
    val sortOrder: Int = 0,
)

data class NoteWithItems(
    @Embedded val note: NoteEntity,
    @Relation(parentColumn = "id", entityColumn = "noteId")
    val items: List<NoteItemEntity>,
) {
    val sortedItems: List<NoteItemEntity> get() = items.sortedWith(compareBy({ it.done }, { it.sortOrder }, { it.id }))
}
