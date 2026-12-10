package app.tally.ui.receipt

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tally.data.model.CategoryEntity
import app.tally.domain.Money
import app.tally.domain.ReceiptDraft
import app.tally.ui.components.CategoryPicker
import app.tally.ui.components.DateField
import app.tally.ui.components.MoneyField
import app.tally.ui.lock.LockGate

/**
 * Two launchers the caller can trigger (camera, gallery) plus the reading spinner, the
 * review sheet and the error dialog, all driven by [ReceiptViewModel].
 */
class ReceiptLaunchers(val takePhoto: () -> Unit, val pickImage: () -> Unit)

/** Long enough to take a careful photo, short enough that a forgotten camera re-locks. */
private const val RESULT_GRACE_MS = 4 * 60 * 1000L

@Composable
fun rememberReceiptLaunchers(vm: ReceiptViewModel): ReceiptLaunchers {
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        vm.onCaptured(ok)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        vm.onPicked(uri)
    }
    return remember(vm) {
        ReceiptLaunchers(
            takePhoto = {
                // Leaving for the camera must not re-lock the app on the way back.
                LockGate.allowBackgroundFor(RESULT_GRACE_MS)
                camera.launch(vm.prepareCapture())
            },
            pickImage = {
                LockGate.allowBackgroundFor(RESULT_GRACE_MS)
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
    }
}

/** Put this once on any screen that can start a scan; it renders whatever state the scan is in. */
@Composable
fun ReceiptFlow(vm: ReceiptViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()

    when (val s = state) {
        ReceiptState.Idle -> Unit
        ReceiptState.Reading -> AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(14.dp))
                    Text("Reading the receipt…")
                }
            },
        )
        is ReceiptState.Failed -> AlertDialog(
            onDismissRequest = vm::dismiss,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Couldn't read it") },
            text = { Text(s.message) },
            confirmButton = { TextButton(onClick = vm::dismiss) { Text("OK") } },
        )
        is ReceiptState.Review -> ReceiptReviewSheet(
            draft = s.draft,
            categories = categories.filter { !it.forIncome },
            onSave = { draft, categoryId -> vm.save(draft, categoryId) },
            onDismiss = vm::dismiss,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReceiptReviewSheet(
    draft: ReceiptDraft,
    categories: List<CategoryEntity>,
    onSave: (ReceiptDraft, Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var merchant by remember { mutableStateOf(draft.merchant) }
    var total by remember { mutableStateOf(draft.totalCents?.let { Money.toInput(it) } ?: "") }
    var epochDay by remember { mutableStateOf(draft.date.toEpochDay()) }
    var categoryId by remember {
        mutableStateOf(categories.firstOrNull { it.name.equals(draft.categoryName, ignoreCase = true) }?.id)
    }
    var showRaw by remember { mutableStateOf(false) }
    val cents = Money.parse(total)
    val canSave = cents != null && cents > 0 && merchant.isNotBlank()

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
            Text("Check the receipt", style = MaterialTheme.typography.titleLarge)
            Text(
                "Read ${draft.parsedBy}. Fix anything that looks wrong before saving.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Merchant") },
                singleLine = true,
            )
            MoneyField(total, { total = it }, Modifier.fillMaxWidth(), label = "Total paid")
            DateField(epochDay, { epochDay = it }, Modifier.fillMaxWidth())

            Text(
                "CATEGORY",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CategoryPicker(categories, categoryId, { categoryId = it })

            if (draft.items.isNotEmpty()) {
                Text(
                    "ITEMS (${draft.items.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                draft.items.take(12).forEach { item ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        item.amountCents?.let {
                            Text(Money.format(it), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (draft.items.size > 12) {
                    Text(
                        "and ${draft.items.size - 12} more",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "Items are saved into the note.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            TextButton(onClick = { showRaw = !showRaw }) {
                Text(if (showRaw) "Hide scanned text" else "Show scanned text")
            }
            if (showRaw) {
                Text(
                    draft.rawText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss) { Text("Discard") }
                Button(
                    onClick = {
                        onSave(
                            draft.copy(
                                merchant = merchant.trim(),
                                totalCents = cents,
                                date = java.time.LocalDate.ofEpochDay(epochDay),
                            ),
                            categoryId,
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier.weight(1f),
                ) { Text("Save expense") }
            }
        }
    }
}
