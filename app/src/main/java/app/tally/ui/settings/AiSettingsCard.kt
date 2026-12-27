package app.tally.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.tally.ai.ProviderKind
import app.tally.domain.Money

/**
 * Provider picker, model dropdown fed by the provider's live model list, endpoint, key,
 * test button, usage meter and a monthly cap. Provider, model and endpoint save as you
 * change them; the key saves only on the button so half-typed secrets never touch storage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSettingsCard(state: AiUiState, vm: SettingsViewModel) {
    val kind = state.settings.provider

    SettingsCard(title = "AI assistant") {
        Hint(
            "Pick a provider and paste your own key. The key is encrypted with a hardware-backed " +
                "Keystore key, stays on this phone, and is sent only to the provider you choose.",
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProviderChip(label = "Off", selected = kind == null) { vm.setProvider(null) }
            ProviderKind.entries.forEach { option ->
                ProviderChip(label = option.label, selected = kind == option) { vm.setProvider(option) }
            }
        }

        if (kind != null) {
            ProviderFields(kind = kind, state = state, vm = vm)
        }
    }
}

@Composable
private fun ProviderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderFields(kind: ProviderKind, state: AiUiState, vm: SettingsViewModel) {
    val settings = state.settings
    var baseUrl by remember(kind) { mutableStateOf(settings.baseUrlFor(kind)) }
    var keyInput by rememberSaveable(kind) { mutableStateOf("") }
    var showKey by rememberSaveable { mutableStateOf(false) }
    var cap by remember { mutableStateOf(if (settings.monthlyTokenCap > 0) settings.monthlyTokenCap.toString() else "") }

    LaunchedEffect(settings.baseUrls[kind]) { baseUrl = settings.baseUrlFor(kind) }

    Hint(kind.keyHint)

    // ---- Key ----
    if (state.hasKey) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { vm.removeKey(kind) }) { Text("Remove key") }
            Button(
                onClick = vm::testConnection,
                enabled = !state.testing,
                modifier = Modifier.weight(1f),
            ) {
                if (state.testing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Test connection")
                }
            }
        }
        Hint("A key is saved for ${kind.label}. Paste a new one below to replace it.")
    }

    OutlinedTextField(
        value = keyInput,
        onValueChange = { keyInput = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(if (state.hasKey) "New API key" else "API key") },
        singleLine = true,
        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") }
        },
    )
    Button(
        onClick = { vm.saveKey(kind, keyInput); keyInput = "" },
        enabled = keyInput.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Save key") }

    state.testResult?.let { Hint(it) }

    // ---- Model ----
    ModelPicker(kind = kind, state = state, vm = vm)

    // ---- Endpoint ----
    OutlinedTextField(
        value = baseUrl,
        onValueChange = { baseUrl = it; vm.setBaseUrl(kind, it) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Endpoint (https)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
    )

    // ---- Cap and usage ----
    OutlinedTextField(
        value = cap,
        onValueChange = { v -> if (v.all { it.isDigit() } && v.length <= 9) { cap = v; vm.setTokenCap(v) } },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Monthly token cap (blank = none)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    UsageAndCost(kind = kind, state = state, vm = vm)
}

/**
 * Token totals, an estimated dollar cost, and the price-per-million fields that drive the
 * estimate. Prices are pre-filled where known and otherwise typed in from the provider's
 * pricing page, because they change too often to ship in the app.
 */
@Composable
private fun UsageAndCost(kind: ProviderKind, state: AiUiState, vm: SettingsViewModel) {
    val usage = state.usage
    val model = state.settings.modelFor(kind)
    var priceIn by remember(model, state.price) { mutableStateOf(formatPrice(state.price.inputPerMillion)) }
    var priceOut by remember(model, state.price) { mutableStateOf(formatPrice(state.price.outputPerMillion)) }

    val costLine = when {
        usage.calls == 0 -> "No AI calls yet this month."
        usage.estimatedCostDollars == null -> "Set the prices below to see the cost."
        usage.costIsPartial -> "About ${Money.formatPrecise(usage.estimatedCostDollars!!)} this month (some calls used a model with no price set)."
        else -> "About ${Money.formatPrecise(usage.estimatedCostDollars!!)} this month."
    }
    Text(
        "THIS MONTH",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(costLine, style = MaterialTheme.typography.titleSmall)
    Hint(
        "${usage.calls} ${if (usage.calls == 1) "call" else "calls"}, " +
            "${usage.inputTokens} tokens in, ${usage.outputTokens} out" +
            if (state.settings.monthlyTokenCap > 0) " of a ${state.settings.monthlyTokenCap} cap." else ".",
    )
    if (usage.perModel.size > 1) {
        usage.perModel.forEach { m ->
            Hint(
                "${m.model}: ${m.inputTokens} in / ${m.outputTokens} out" +
                    (m.costDollars?.let { " ≈ ${Money.formatPrecise(it)}" } ?: " (no price)"),
            )
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = priceIn,
            onValueChange = { priceIn = it; vm.setPrice(model, it, priceOut) },
            modifier = Modifier.weight(1f),
            label = { Text("$ per 1M in") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        OutlinedTextField(
            value = priceOut,
            onValueChange = { priceOut = it; vm.setPrice(model, priceIn, it) },
            modifier = Modifier.weight(1f),
            label = { Text("$ per 1M out") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
    }
    Hint(
        if (state.price.isKnown) "Prices for $model. Check them against the provider's pricing page now and then."
        else "No built-in price for $model. Copy the input and output prices per million tokens from the provider's pricing page.",
    )
}

private fun formatPrice(value: Double): String =
    if (value == 0.0) "" else value.toBigDecimal().stripTrailingZeros().toPlainString()

/**
 * An editable dropdown: the list comes from the provider's own models endpoint, and the
 * field still accepts a typed id for models the list does not show.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPicker(kind: ProviderKind, state: AiUiState, vm: SettingsViewModel) {
    val stored = state.settings.modelFor(kind)
    var text by remember(kind) { mutableStateOf(stored) }
    var expanded by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    LaunchedEffect(stored) { text = stored }
    val hasList = state.recommendedModels.isNotEmpty()

    if (showAll) {
        ModelSearchDialog(
            models = state.allModels,
            current = text,
            onPick = { id -> text = id; vm.setModel(kind, id); showAll = false },
            onDismiss = { showAll = false },
        )
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ExposedDropdownMenuBox(
            expanded = expanded && hasList,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(1f),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; vm.setModel(kind, it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryEditable),
                label = { Text("Model") },
                singleLine = true,
                trailingIcon = {
                    if (hasList) ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
            )
            ExposedDropdownMenu(
                expanded = expanded && hasList,
                onDismissRequest = { expanded = false },
            ) {
                Text(
                    "RECOMMENDED",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                state.recommendedModels.forEach { id ->
                    DropdownMenuItem(
                        text = { Text(id) },
                        onClick = { text = id; vm.setModel(kind, id); expanded = false },
                    )
                }
                if (state.allModels.size > state.recommendedModels.size) {
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("All ${state.allModels.size} models…") },
                        onClick = { expanded = false; showAll = true },
                    )
                }
            }
        }
        IconButton(onClick = vm::refreshModels, enabled = !state.loadingModels) {
            if (state.loadingModels) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Outlined.Refresh, contentDescription = "Reload model list")
            }
        }
    }
    when {
        state.modelsError != null -> Hint(state.modelsError)
        hasList -> Hint(
            "Showing the newest model per family. ${state.allModels.size} chat models in total; " +
                "tap the field, then “All models” to search them.",
        )
        state.hasKey -> Hint("Loading the models this key can use…")
        else -> Hint("Save a ${kind.label} key above and the models it can use will appear here.")
    }
}

/** Full list with a filter box, for the rare time the recommended few are not enough. */
@Composable
private fun ModelSearchDialog(
    models: List<String>,
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, models) {
        if (query.isBlank()) models else models.filter { it.contains(query.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("All models") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Filter…") },
                    singleLine = true,
                )
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp).padding(top = 8.dp)) {
                    items(filtered, key = { it }) { id ->
                        Text(
                            id,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (id == current) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(id) }
                                .padding(vertical = 10.dp),
                        )
                    }
                    if (filtered.isEmpty()) {
                        item { Hint("Nothing matches “$query”.") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
