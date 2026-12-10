package app.tally.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.tally.ai.ProviderKind

/**
 * Provider picker, model, endpoint, key, test button, usage meter and a monthly cap.
 * Provider, model and endpoint save as you type; the key saves only on the button so
 * half-typed secrets never touch storage.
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

@Composable
private fun ProviderFields(kind: ProviderKind, state: AiUiState, vm: SettingsViewModel) {
    val settings = state.settings
    var model by remember(kind) { mutableStateOf(settings.modelFor(kind)) }
    var baseUrl by remember(kind) { mutableStateOf(settings.baseUrlFor(kind)) }
    var keyInput by rememberSaveable(kind) { mutableStateOf("") }
    var showKey by rememberSaveable { mutableStateOf(false) }
    var cap by remember { mutableStateOf(if (settings.monthlyTokenCap > 0) settings.monthlyTokenCap.toString() else "") }

    // Keep the fields in step if the stored value changes underneath (e.g. provider switch).
    LaunchedEffect(settings.models[kind], settings.baseUrls[kind]) {
        model = settings.modelFor(kind)
        baseUrl = settings.baseUrlFor(kind)
    }

    Hint(kind.keyHint)

    OutlinedTextField(
        value = model,
        onValueChange = { model = it; vm.setModel(kind, it) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Model") },
        singleLine = true,
    )
    OutlinedTextField(
        value = baseUrl,
        onValueChange = { baseUrl = it; vm.setBaseUrl(kind, it) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Endpoint (https)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
    )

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
