package app.tally.ui.receipt

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/** "Take photo / Choose from gallery" menu anchored to whatever button opened it. */
@Composable
fun ScanMenu(expanded: Boolean, onDismiss: () -> Unit, launchers: ReceiptLaunchers) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Take a photo") },
            onClick = { onDismiss(); launchers.takePhoto() },
        )
        DropdownMenuItem(
            text = { Text("Choose from gallery") },
            onClick = { onDismiss(); launchers.pickImage() },
        )
    }
}
