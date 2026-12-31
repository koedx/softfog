package app.softfog.core.about

import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import app.softfog.core.SoftFog

/**
 * The app's version line (`AppVersion.hud`) for its main UI: one line, never cut, and a tap opens
 * About, the same in every SoftFog app. Nothing shows that it can be tapped, so the app keeps its
 * other way to About (a menu entry). [prefix] is put before the version, for a footer that also
 * says something else. Compose gives the tap Android's minimum target size by itself.
 */
@Composable
fun VersionLabel(onOpenAbout: () -> Unit, modifier: Modifier = Modifier, prefix: String = "", style: TextStyle = MaterialTheme.typography.labelSmall) {
    Text(
        prefix + SoftFog.config.version.hud,
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.clickable(onClickLabel = "About and updates", role = Role.Button, onClick = onOpenAbout),
    )
}
