package app.softfog.core.update.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/** A radio group whose whole rows are tappable. */
@Composable
internal fun <T> RadioList(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, enabled: Boolean = true) {
    Column(Modifier.selectableGroup()) {
        options.forEach { opt ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = opt == selected, enabled = enabled, role = Role.RadioButton) { onSelect(opt) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = opt == selected, onClick = null, enabled = enabled)
                Text(label(opt))
            }
        }
    }
}
