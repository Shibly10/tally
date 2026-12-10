package app.tally.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import app.tally.data.model.CategoryEntity
import app.tally.data.model.ChatMessageEntity
import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.NoteEntity
import app.tally.data.model.NoteItemEntity
import app.tally.data.model.SubscriptionEntity
import app.tally.data.model.TransactionEntity

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        MonthlyPlanEntity::class,
        SubscriptionEntity::class,
        ChatMessageEntity::class,
        NoteEntity::class,
        NoteItemEntity::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun planDao(): PlanDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun chatDao(): ChatDao
    abstract fun noteDao(): NoteDao

    companion object {
        const val NAME = "tally.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                // Single-file journal so Android auto backup captures a consistent database.
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .addCallback(SeedCallback)
                .build()
    }

    private object SeedCallback : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            SeedData.categories.forEachIndexed { index, c ->
                db.execSQL(
                    "INSERT INTO categories (name, emoji, forIncome, sortOrder) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(c.name, c.emoji, if (c.forIncome) 1 else 0, index),
                )
            }
        }
    }
}

object SeedData {
    data class Seed(val name: String, val emoji: String, val forIncome: Boolean = false)

    /** A fixed, short list keeps reports clean and gives the AI a closed set to choose from. */
    val categories = listOf(
        Seed("Groceries", "🛒"),
        Seed("Dining", "🍜"),
        Seed("Transport", "🚗"),
        Seed("Housing", "🏠"),
        Seed("Utilities", "💡"),
        Seed("Health", "💊"),
        Seed("Shopping", "🛍️"),
        Seed("Entertainment", "🎬"),
        Seed("Subscriptions", "🔁"),
        Seed("Education", "📚"),
        Seed("Other", "🧾"),
        Seed("Salary", "💼", forIncome = true),
        Seed("Freelance", "🧑‍💻", forIncome = true),
        Seed("Gift", "🎁", forIncome = true),
        Seed("Other income", "💰", forIncome = true),
    )
}
