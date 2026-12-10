package app.tally.data.model

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/**
 * All money is stored as whole cents in a Long. Dates are stored as epoch days
 * (LocalDate.toEpochDay) so they sort and range-query cheaply.
 */

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
    val forIncome: Boolean,
    val sortOrder: Int,
)

@Entity(
    tableName = "transactions",
    indices = [Index("epochDay"), Index("categoryId"), Index("subscriptionId")],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Always positive; [type] carries the sign. */
    val amountCents: Long,
    val type: TxType,
    val categoryId: Long?,
    val title: String,
    val note: String? = null,
    val epochDay: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val source: TxSource = TxSource.MANUAL,
    val subscriptionId: Long? = null,
)

data class TransactionWithCategory(
    @Embedded val tx: TransactionEntity,
    @Relation(parentColumn = "categoryId", entityColumn = "id")
    val category: CategoryEntity?,
)

/** One row per calendar month, keyed "yyyy-MM". */
@Entity(tableName = "monthly_plans")
data class MonthlyPlanEntity(
    @PrimaryKey val monthKey: String,
    val mode: PlanMode = PlanMode.BUDGET,
    val budgetCents: Long = 0,
    val savingsGoalCents: Long = 0,
    val expectedIncomeCents: Long = 0,
    /** Carry last month's unspent (or overspent) amount into this month. */
    val rollover: Boolean = false,
)

@Entity(tableName = "subscriptions", indices = [Index("nextDueEpochDay")])
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountCents: Long,
    val cycle: BillingCycle,
    val nextDueEpochDay: Long,
    val categoryId: Long?,
    val remindDaysBefore: Int = 2,
    /** Optional self-imposed deadline to cancel before the next charge. */
    val cancelByEpochDay: Long? = null,
    val active: Boolean = true,
    /** When true, the app posts an expense automatically on the due date. */
    val autoPost: Boolean = true,
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
