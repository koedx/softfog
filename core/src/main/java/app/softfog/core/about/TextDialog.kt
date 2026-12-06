package app.softfog.core.about

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A licence or notice text from the app's assets, in a scrolling dialog. Several files are shown one after another. */
@Composable
internal fun AssetTextDialog(title: String, assets: List<String>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text by produceState<String?>(null, assets) {
        value = withContext(Dispatchers.IO) {
            assets.joinToString("\n\n") { path ->
                runCatching { context.assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) } }
                    .getOrElse { "($path is missing from this build)" }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text(title) },
        text = {
            SelectionContainer {
                Text(
                    text ?: "Loading…",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()),
                )
            }
        },
    )
}
