package app.tally.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import app.tally.data.model.CategoryEntity
import app.tally.data.model.ChatMessageEntity
import app.tally.data.model.MonthlyPlanEntity
import app.tally.data.model.SubscriptionEntity
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TransactionWithCategory
import kotlinx.coroutines.flow.Flow

data class CategoryTotal(val categoryId: Long?, val total: Long)

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(items: List<CategoryEntity>)
}

@Dao
interface TransactionDao {
    @Transaction
    @Query(
        "SELECT * FROM transactions WHERE epochDay BETWEEN :from AND :to " +
            "ORDER BY epochDay DESC, createdAt DESC"
    )
    fun observeBetween(from: Long, to: Long): Flow<List<TransactionWithCategory>>

    @Transaction
    @Query("SELECT * FROM transactions ORDER BY epochDay DESC, createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionWithCategory>>

    @Transaction
    @Query("SELECT * FROM transactions ORDER BY epochDay, createdAt")
    suspend fun getAllWithCategory(): List<TransactionWithCategory>

    @Query("SELECT * FROM transactions WHERE epochDay >= :fromDay")
    fun observeSince(fromDay: Long): Flow<List<TransactionEntity>>

    @Query(
        "SELECT COALESCE(SUM(amountCents), 0) FROM transactions " +
            "WHERE type = :type AND epochDay BETWEEN :from AND :to"
    )
    fun observeTotal(type: String, from: Long, to: Long): Flow<Long>

    @Query(
        "SELECT categoryId, SUM(amountCents) AS total FROM transactions " +
            "WHERE type = 'EXPENSE' AND epochDay BETWEEN :from AND :to GROUP BY categoryId"
    )
    fun observeCategoryTotals(from: Long, to: Long): Flow<List<CategoryTotal>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Insert
    suspend fun insert(tx: TransactionEntity): Long

    @Update
    suspend fun update(tx: TransactionEntity)

    @Delete
    suspend fun delete(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM monthly_plans WHERE monthKey = :key")
    fun observe(key: String): Flow<MonthlyPlanEntity?>

    @Query("SELECT * FROM monthly_plans WHERE monthKey = :key")
    suspend fun get(key: String): MonthlyPlanEntity?

    @Upsert
    suspend fun upsert(plan: MonthlyPlanEntity)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY createdAt, id")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAt DESC, id DESC LIMIT :limit")
    suspend fun latest(limit: Int): List<ChatMessageEntity>

    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET undone = 1 WHERE id = :id")
    suspend fun markUndone(id: Long)

    @Query("DELETE FROM chat_messages")
    suspend fun clear()
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions WHERE active = 1 ORDER BY nextDueEpochDay")
    fun observeActive(): Flow<List<SubscriptionEntity>>

    @Query(
        "SELECT * FROM subscriptions WHERE active = 1 AND autoPost = 1 " +
            "AND nextDueEpochDay <= :today"
    )
    suspend fun getDue(today: Long): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    suspend fun getById(id: Long): SubscriptionEntity?

    @Insert
    suspend fun insert(sub: SubscriptionEntity): Long

    @Update
    suspend fun update(sub: SubscriptionEntity)

    @Delete
    suspend fun delete(sub: SubscriptionEntity)
}
