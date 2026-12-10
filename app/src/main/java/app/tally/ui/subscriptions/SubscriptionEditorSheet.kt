package app.tally.ui.subscriptions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.tally.data.model.BillingCycle
import app.tally.data.model.CategoryEntity
import app.tally.data.model.SubscriptionEntity
import app.tally.domain.Money
import app.tally.ui.components.CategoryPicker
import app.tally.ui.components.ConfirmDeleteDialog
import app.tally.ui.components.DateField
import app.tally.ui.components.MoneyField
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubscriptionEditorSheet(
    initial: SubscriptionEntity?,
    categories: List<CategoryEntity>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (SubscriptionEntity) -> Unit,
    onDelete: (SubscriptionEntity) -> Unit,
    onMarkPaid: (SubscriptionEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultCategory = categories.firstOrNull { it.name == "Subscriptions" }?.id
    // A pre-filled draft from the recurring detector has id 0: new, but with fields set.
    val isNew = initial == null || initial.id == 0L

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var amount by remember { mutableStateOf(initial?.let { Money.toInput(it.amountCents) } ?: "") }
    var cycle by remember { mutableStateOf(initial?.cycle ?: BillingCycle.MONTHLY) }
    var nextDue by remember { mutableStateOf(initial?.nextDueEpochDay ?: today.toEpochDay()) }
    var categoryId by remember { mutableStateOf(initial?.categoryId ?: defaultCategory) }
    var remindDays by remember { mutableStateOf((initial?.remindDaysBefore ?: 2).toString()) }
    var autoPost by remember { mutableStateOf(initial?.autoPost ?: true) }
    var hasCancelBy by remember { mutableStateOf(initial?.cancelByEpochDay != null) }
    var cancelBy by remember { mutableStateOf(initial?.cancelByEpochDay ?: today.toEpochDay()) }
    var note by remember { mutableStateOf(initial?.note ?: "") }

    var confirmDelete by remember { mutableStateOf(false) }

    val cents = Money.parse(amount)
    val canSave = cents != null && cents > 0 && name.isNotBlank()

    if (confirmDelete && initial != null) {
        ConfirmDeleteDialog(
            title = "Delete ${initial.name}?",
            body = "Future charges will stop being tracked. Charges already logged stay in your activity.",
            onConfirm = { confirmDelete = false; onDelete(initial) },
            onDismiss = { confirmDelete = false },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                if (isNew) "New subscription" else "Edit subscription",
                style = MaterialTheme.typography.titleLarge,
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                singleLine = true,
            )

            MoneyField(amount, { amount = it }, Modifier.fillMaxWidth())

            Text(
                "BILLING CYCLE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BillingCycle.entries.forEach { option ->
                    FilterChip(
                        selected = cycle == option,
                        onClick = { cycle = option },
                        label = { Text(option.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }

            DateField(nextDue, { nextDue = it }, Modifier.fillMaxWidth(), label = "Next payment")

            Text(
                "CATEGORY",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CategoryPicker(categories, categoryId, { categoryId = it })

            OutlinedTextField(
                value = remindDays,
                onValueChange = { v -> if (v.length <= 2 && v.all { it.isDigit() }) remindDays = v },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Remind me (days before)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )

            SwitchRow(
                title = "Log the charge automatically",
                subtitle = "On the due date, Tally adds the expense and moves the date forward.",
                checked = autoPost,
                onCheckedChange = { autoPost = it },
            )

            SwitchRow(
                title = "Cancel-by reminder",
                subtitle = "A date you want to decide whether to keep this.",
                checked = hasCancelBy,
                onCheckedChange = { hasCancelBy = it },
            )
            if (hasCancelBy) {
                DateField(cancelBy, { cancelBy = it }, Modifier.fillMaxWidth(), label = "Cancel by")
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Note (optional)") },
                singleLine = true,
            )

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (initial != null && !isNew) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Delete") }
                    OutlinedButton(onClick = { onMarkPaid(initial) }) { Text("Paid now") }
                }
                Button(
                    onClick = {
                        val base = initial ?: SubscriptionEntity(
                            name = "",
                            amountCents = 0,
                            cycle = cycle,
                            nextDueEpochDay = nextDue,
                            categoryId = categoryId,
                        )
                        onSave(
                            base.copy(
                                name = name.trim(),
                                amountCents = cents!!,
                                cycle = cycle,
                                nextDueEpochDay = nextDue,
                                categoryId = categoryId,
                                remindDaysBefore = remindDays.toIntOrNull() ?: 2,
                                cancelByEpochDay = if (hasCancelBy) cancelBy else null,
                                autoPost = autoPost,
                                note = note.trim().ifBlank { null },
                            ),
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(1f),
                ) { Text("Save") }
            }
        }
    }
}

@Composable
internal fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
