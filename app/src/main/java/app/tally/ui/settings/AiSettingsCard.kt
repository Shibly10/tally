package app.tally.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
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
    val usage = state.usage
    Hint(
        "This month: ${usage.calls} ${if (usage.calls == 1) "call" else "calls"}, " +
            "${usage.inputTokens} tokens in, ${usage.outputTokens} out" +
            if (settings.monthlyTokenCap > 0) " of a ${settings.monthlyTokenCap} cap." else ".",
    )
}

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
    LaunchedEffect(stored) { text = stored }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ExposedDropdownMenuBox(
            expanded = expanded && state.models.isNotEmpty(),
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
                    if (state.models.isNotEmpty()) ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
            )
            ExposedDropdownMenu(
                expanded = expanded && state.models.isNotEmpty(),
                onDismissRequest = { expanded = false },
            ) {
                state.models.forEach { id ->
                    DropdownMenuItem(
                        text = { Text(id) },
                        onClick = { text = id; vm.setModel(kind, id); expanded = false },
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
        state.models.isNotEmpty() -> Hint("${state.models.size} models available to this key. Tap the field to choose.")
        else -> Hint("Save a key and the list of models your key can use appears here.")
    }
}
