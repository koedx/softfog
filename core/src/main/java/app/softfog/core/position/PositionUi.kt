package app.softfog.core.position

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** The `i/N · %` readout; a tap opens the caller's jump sheet (spec 05-position.md). [unit] names the items for screen readers, "release". */
@Composable
fun PositionReadout(position: ListPosition, unit: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier.semantics {
            contentDescription = "At $unit ${position.number} of ${position.count}, ${position.percent} percent. Jump to another"
        },
    ) {
        Text(position.label, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), maxLines = 1, softWrap = false)
    }
}

/** A thin horizontal gauge of the same position; it only shows, it doesn't take touches. The readout says it to screen readers. */
@Composable
fun PositionGauge(position: ListPosition, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.surfaceVariant).clearAndSetSemantics {}) {
        if (position.fraction > 0f) Box(Modifier.fillMaxWidth(position.fraction).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
    }
}

/** Whether the list is taller than [ListPosition.MIN_SCREENS] screens, judged by the rows on screen now. */
val LazyListState.isLong: Boolean
    get() {
        val info = layoutInfo
        val rows = info.visibleItemsInfo
        val viewport = info.viewportEndOffset - info.viewportStartOffset
        if (rows.isEmpty() || viewport <= 0) return false
        return rows.sumOf { it.size }.toLong() * info.totalItemsCount / rows.size > viewport.toLong() * ListPosition.MIN_SCREENS
    }
