package app.tally.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tally.data.model.SubscriptionEntity
import app.tally.data.model.TransactionWithCategory
import app.tally.data.model.TxType
import app.tally.domain.Dates
import app.tally.domain.Money
import java.time.LocalDate

@Composable
fun TransactionRow(
    item: TransactionWithCategory,
    modifier: Modifier = Modifier,
    showDate: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val tx = item.tx
    val isIncome = tx.type == TxType.INCOME
    val emoji = item.category?.emoji ?: if (isIncome) "💰" else "🧾"
    val subtitle = buildList {
        add(item.category?.name ?: "Uncategorized")
        if (showDate) add(Dates.formatShort(LocalDate.ofEpochDay(tx.epochDay)))
        tx.note?.takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString(" · ")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmojiBadge(
            emoji = emoji,
            tint = if (isIncome) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tx.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            Money.formatSigned(tx.amountCents, tx.type),
            style = MaterialTheme.typography.titleSmall,
            color = if (isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun SubscriptionRow(
    sub: SubscriptionEntity,
    today: LocalDate,
    emoji: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val due = LocalDate.ofEpochDay(sub.nextDueEpochDay)
    val daysUntil = due.toEpochDay() - today.toEpochDay()
    val dueColor = when {
        daysUntil < 0 -> MaterialTheme.colorScheme.error
        daysUntil <= sub.remindDaysBefore -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmojiBadge(emoji = emoji)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                sub.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    Dates.relativeDue(due, today),
                    style = MaterialTheme.typography.bodySmall,
                    color = dueColor,
                )
                Text(
                    "· ${sub.cycle.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(Money.format(sub.amountCents), style = MaterialTheme.typography.titleSmall)
    }
}
