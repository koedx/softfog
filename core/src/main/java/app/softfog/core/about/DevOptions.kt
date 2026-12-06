package app.softfog.core.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.softfog.core.SoftFog
import app.softfog.core.update.UpdateChannel
import app.softfog.core.update.UpdateData
import app.softfog.core.update.ui.RadioList

/**
 * The hidden Developer options section (D-003): the update channel, and a way to hide the section again.
 * Set apart by the secondary container colour, a muted tint of the app's own hue, not a new one.
 */
@Composable
internal fun DevOptionsCard(data: UpdateData, enabled: Boolean, modifier: Modifier = Modifier) {
    val updater = SoftFog.updater
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Developer options", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text("Update channel", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            RadioList(
                options = UpdateChannel.entries,
                selected = data.channel,
                label = { if (it == UpdateChannel.Stable) "Stable (releases)" else "Dev (every development build)" },
                onSelect = { updater.setChannel(it) },
                enabled = enabled,
            )
            Text(
                "Dev builds are untested development versions, for testing and troubleshooting. Switching back to Stable " +
                    "never installs an older build: you move to Stable with the first stable release newer than this one.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            OutlinedButton(onClick = { updater.hideDevOptions() }, enabled = enabled) { Text("Hide developer options") }
            Text(
                "Hiding them also switches back to the Stable channel. Tap the version 7 times to show them again.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}
