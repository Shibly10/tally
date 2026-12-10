package app.tally.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tally.data.model.CategoryEntity
import app.tally.data.model.TransactionEntity
import app.tally.data.model.TxSource
import app.tally.data.model.TxType
import app.tally.domain.Money
import app.tally.ui.components.CategoryPicker
import app.tally.ui.components.ConfirmDeleteDialog
import app.tally.ui.components.DateField
import app.tally.ui.components.MoneyField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorSheet(
    initial: TransactionEntity?,
    categories: List<CategoryEntity>,
    defaultEpochDay: Long,
    onDismiss: () -> Unit,
    onSave: (TransactionEntity) -> Unit,
    onDelete: (TransactionEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf(initial?.type ?: TxType.EXPENSE) }
    var amount by remember { mutableStateOf(initial?.let { Money.toInput(it.amountCents) } ?: "") }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var categoryId by remember { mutableStateOf(initial?.categoryId) }
    var epochDay by remember { mutableStateOf(initial?.epochDay ?: defaultEpochDay) }
    var note by remember { mutableStateOf(initial?.note ?: "") }

    var confirmDelete by remember { mutableStateOf(false) }

    val cents = Money.parse(amount)
    val canSave = cents != null && cents > 0 && title.isNotBlank()

    if (confirmDelete && initial != null) {
        ConfirmDeleteDialog(
            title = "Delete this transaction?",
            body = "${Money.format(initial.amountCents)} for ${initial.title} will be removed. This can't be undone.",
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
                if (initial == null) "New transaction" else "Edit transaction",
                style = MaterialTheme.typography.titleLarge,
            )

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TxType.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = type == option,
                        onClick = { if (type != option) { type = option; categoryId = null } },
                        shape = SegmentedButtonDefaults.itemShape(index, TxType.entries.size),
                    ) { Text(if (option == TxType.EXPENSE) "Expense" else "Income") }
                }
            }

            MoneyField(amount, { amount = it }, Modifier.fillMaxWidth())

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (type == TxType.EXPENSE) "What was it?" else "Where from?") },
                singleLine = true,
            )

            Text(
                "CATEGORY",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CategoryPicker(
                categories = categories.filter { it.forIncome == (type == TxType.INCOME) },
                selectedId = categoryId,
                onSelect = { categoryId = it },
            )

            DateField(epochDay, { epochDay = it }, Modifier.fillMaxWidth())

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Note (optional)") },
                singleLine = true,
            )

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (initial != null) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Delete") }
                }
                Button(
                    onClick = {
                        val saved = if (initial == null) {
                            TransactionEntity(
                                amountCents = cents!!,
                                type = type,
                                categoryId = categoryId,
                                title = title.trim(),
                                note = note.trim().ifBlank { null },
                                epochDay = epochDay,
                                source = TxSource.MANUAL,
                            )
                        } else {
                            initial.copy(
                                amountCents = cents!!,
                                type = type,
                                categoryId = categoryId,
                                title = title.trim(),
                                note = note.trim().ifBlank { null },
                                epochDay = epochDay,
                            )
                        }
                        onSave(saved)
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(1f),
                ) { Text("Save") }
            }
        }
    }
}
