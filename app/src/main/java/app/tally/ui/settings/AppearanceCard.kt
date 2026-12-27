package app.tally.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tally.ui.theme.TallyBackdrop
import app.tally.ui.theme.TallyTheme
import app.tally.ui.theme.ThemeStyle

/**
 * Three live previews, each drawn in its own theme, so the choice is seen not described.
 * Picking one restyles the whole app at once; Classic is the original look.
 */
@Composable
fun AppearanceCard(current: ThemeStyle, onPick: (ThemeStyle) -> Unit) {
    SettingsCard(title = "Appearance") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ThemeStyle.entries.forEach { style ->
                StylePreview(style, selected = style == current, onClick = { onPick(style) }, modifier = Modifier.weight(1f))
            }
        }
        Hint(
            "${current.label}: ${current.tagline}. Change it any time; nothing else about your data changes.",
        )
    }
}

@Composable
private fun StylePreview(style: ThemeStyle, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val outerShape = MaterialTheme.shapes.large
    val ring = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .clip(outerShape)
            .border(if (selected) 2.dp else 1.dp, if (selected) ring else MaterialTheme.colorScheme.outlineVariant, outerShape)
            .clickable(onClick = onClick),
    ) {
        // Render the preview with the style it previews.
        TallyTheme(style) {
            Box(Modifier.height(132.dp).fillMaxWidth()) {
                TallyBackdrop()
                Column(Modifier.padding(10.dp)) {
                    Text("$128", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                    Text("SAFE TODAY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Clip)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .then(app.tally.ui.theme.cardBorder()?.let { Modifier.border(it, MaterialTheme.shapes.small) } ?: Modifier),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.tertiary).forEach {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(it))
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(style.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
            }
        }
    }
}
