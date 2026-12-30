package app.softfog.core.changelog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.softfog.core.position.JumpTarget
import app.softfog.core.util.SoftFogIcons

/**
 * The changelog's outline and jump box in one bottom sheet (spec 04-changelog.md): go to a version, a
 * number or a percentage, back to where the last jump started, or to a release picked from the
 * series. Opens at the release being read ([here]), with only its series unfolded.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OutlineSheet(entries: List<ChangelogEntry>, installed: String, here: Int, cameFrom: Int?, onJump: (Int) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        OutlineContent(entries, installed, here, cameFrom, onJump)
    }
}

@Composable
internal fun OutlineContent(entries: List<ChangelogEntry>, installed: String, here: Int, cameFrom: Int?, onJump: (Int) -> Unit) {
    val names = remember(entries) { entries.map { it.name } }
    val series = remember(entries) { ChangelogOutline.series(entries) }
    val starts = remember(series) { series.runningFold(0) { n, s -> n + s.entries.size } }
    val hereSeries = series.indices.firstOrNull { here < starts[it + 1] } ?: 0
    var unfolded by remember { mutableStateOf(setOf(hereSeries)) }
    var text by remember { mutableStateOf("") }
    val target = JumpTarget.parse(text, names)
    // Rows above the current release: folded series before it are one row each. One row of context stays above it.
    val header = if ((series.getOrNull(hereSeries)?.entries?.size ?: 0) > 1) 1 else 0
    val list = rememberLazyListState((hereSeries + header + here - starts[hereSeries] - 1).coerceAtLeast(0))

    OutlinedTextField(
        value = text, onValueChange = { text = it }, singleLine = true,
        label = { Text("Go to") },
        placeholder = { Text("${names.getOrNull(names.size / 2)}, ${names.size / 2 + 1} or 50%") },
        supportingText = {
            Text(
                when {
                    text.isBlank() -> "A version, a number from 1 to ${names.size}, or a percentage"
                    target == null -> "No release matches “${text.trim()}”"
                    else -> (if (target.clamped) "Out of range, so the nearest: " else "") + label(entries, target.index)
                },
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        },
        isError = text.isNotBlank() && target == null,
        trailingIcon = { TextButton(onClick = { target?.let { onJump(it.index) } }, enabled = target != null) { Text("Go") } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { target?.let { onJump(it.index) } }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
    val installedAt = names.indexOf(installed)
    if (installedAt >= 0) OutlineRow(installed, "Installed", entries[installedAt].date, current = false) { onJump(installedAt) }
    if (cameFrom != null && cameFrom != here) entries.getOrNull(cameFrom)?.let { e ->
        OutlineRow("↩ ${e.name}", "Back to where you were", null, current = false) { onJump(cameFrom) }
    }
    HorizontalDivider()
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp).imePadding(), state = list) {
        series.forEachIndexed { s, group ->
            // A series of one is just its release.
            val open = s in unfolded || group.entries.size == 1
            if (group.entries.size > 1) item(key = "series $s") {
                Row(
                    Modifier.fillMaxWidth().clickable { unfolded = if (open) unfolded - s else unfolded + s }
                        .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(SoftFogIcons.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.rotate(if (open) 0f else -90f))
                    Text(group.name, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    val count = if (group.entries.size == 1) "1 release" else "${group.entries.size} releases"
                    Text(count + group.since?.let { " · since ${ChangelogOutline.date(it)}" }.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (open) items(group.entries.size, key = { "release ${starts[s] + it}" }) { i ->
                val e = group.entries[i]
                val at = starts[s] + i
                OutlineRow(e.name, e.summaryLine?.let(Markdown::plain).orEmpty(), e.date, current = at == here) { onJump(at) }
            }
        }
    }
}

private fun label(entries: List<ChangelogEntry>, index: Int): String {
    val e = entries[index]
    return listOfNotNull("${index + 1}/${entries.size}", e.name, e.date?.let { ChangelogOutline.date(it) }, e.summaryLine?.let(Markdown::plain)).joinToString(" · ")
}

@Composable
private fun OutlineRow(name: String, text: String, date: String?, current: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(if (current) colors.secondaryContainer else Color.Transparent)
            .clickable(onClickLabel = "Go to this release", onClick = onClick)
            .semantics { if (current) stateDescription = "You are here" }
            .heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.widthIn(min = 64.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1)
        Text(text, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        date?.let { Text(ChangelogOutline.date(it), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1) }
    }
}
