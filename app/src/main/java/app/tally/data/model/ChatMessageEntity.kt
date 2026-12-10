package app.tally.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromUser: Boolean,
    val text: String,
    /** Transaction this reply created, so the bubble can offer undo. */
    val undoTransactionId: Long? = null,
    val undone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)
