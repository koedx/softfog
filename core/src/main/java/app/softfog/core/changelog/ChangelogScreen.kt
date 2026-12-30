package app.softfog.core.changelog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.softfog.core.SoftFog
import app.softfog.core.position.ListPosition
import app.softfog.core.position.PositionGauge
import app.softfog.core.position.PositionReadout
import app.softfog.core.position.isLong
import app.softfog.core.util.SoftFogIcons

/** Where the reader left the changelog, kept while the app runs; an update restarts the app, so it then opens at the top. */
internal object ChangelogPlace {
    var open: Set<String> = emptySet()
    var row = 0
    var offset = 0

    fun reset() { open = emptySet(); row = 0; offset = 0 }
}

/** The whole bundled changelog, newest first (spec 04-changelog.md); the installed version is marked. */
@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    val log = rememberBundledChangelog()
    ChangelogView(log?.entries?.filter { !it.notes.isEmpty || it.summary != null || !it.unreleased }.orEmpty(), SoftFog.config.version.name, onBack)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun ChangelogView(entries: List<ChangelogEntry>, installed: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var open by remember { mutableStateOf(ChangelogPlace.open) }
    var outline by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    // The release last jumped to, until the reader scrolls: near the end it can't come to the top, but it is where they are.
    var jumped by remember { mutableStateOf<Int?>(null) }
    var cameFrom by remember { mutableStateOf<Int?>(null) }
    val list = rememberLazyListState(ChangelogPlace.row, ChangelogPlace.offset)
    val rows = remember(entries, open) { ChangelogOutline.rows(entries, open) }
    val position by remember(rows) { derivedStateOf { positionIn(list, rows, entries.size, jumped) } }
    // Once long, the readout stays, so it doesn't come and go as releases are opened and closed.
    var long by remember { mutableStateOf(false) }
    LaunchedEffect(list, rows) { snapshotFlow { list.isLong }.collect { if (it) long = true } }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) jumped = null }
    DisposableEffect(Unit) {
        onDispose { ChangelogPlace.row = list.firstVisibleItemIndex; ChangelogPlace.offset = list.firstVisibleItemScrollOffset }
    }

    fun rowOf(release: Int, all: List<ChangelogRow> = rows) = all.indexOfFirst { it is ChangelogRow.Release && it.index == release }.coerceAtLeast(0)
    /**
     * Opens or closes releases without losing the reader's place at release [keep]. A list finds its top
     * row again by key only when it moved by a few rows, so opening or closing [all] scrolls to it.
     */
    fun show(names: Set<String>, keep: Int, all: Boolean = false) {
        val header = rowOf(keep)
        // Inside the release's notes its header is stuck to the top: after closing, that header is the place to be.
        val inside = list.firstVisibleItemIndex > header
        open = names
        ChangelogPlace.open = names
        if (inside || all) list.requestScrollToItem(rowOf(keep, ChangelogOutline.rows(entries, names)))
    }
    fun jump(release: Int) {
        cameFrom = jumped ?: rows.getOrNull(list.firstVisibleItemIndex)?.index
        jumped = release
        list.requestScrollToItem(if (release == 0) 0 else rowOf(release))
        outline = false
    }

    val here = entries.getOrNull(position.number - 1)
    Scaffold(topBar = {
        Column {
            TopAppBar(
                title = {
                    Column(if (entries.isEmpty()) Modifier else Modifier.clickable(onClickLabel = "Open the outline") { outline = true }) {
                        Text("Changelog", style = MaterialTheme.typography.titleLarge, maxLines = 1)
                        if (here != null) Breadcrumb(entries, here)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(SoftFogIcons.Back, contentDescription = "Back") } },
                actions = {
                    if (long) PositionReadout(position, "release", onClick = { outline = true })
                    if (entries.any { it.hasNotes }) Box {
                        IconButton(onClick = { menu = true }) { Icon(SoftFogIcons.More, contentDescription = "More") }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Expand all") }, onClick = { menu = false; show(entries.map { it.name }.toSet(), position.number - 1, all = true) })
                            DropdownMenuItem(text = { Text("Collapse all") }, enabled = open.isNotEmpty(), onClick = { menu = false; show(emptySet(), position.number - 1, all = true) })
                        }
                    }
                },
            )
            if (long) PositionGauge(position)
        }
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (entries.isEmpty()) Text("No changelog in this build.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), state = list) {
                for (row in rows) when (row) {
                    // Every header sticks, so the next one pushes the last one out.
                    is ChangelogRow.Series -> stickyHeader(row.key, "series") { SeriesHeader(row.series) }
                    is ChangelogRow.Release -> stickyHeader(row.key, "release") {
                        val name = row.entry.name
                        ReleaseHeader(row.entry, name == installed, name in open, jumped == row.index) {
                            show(if (name in open) open - name else open + name, row.index)
                        }
                    }
                    is ChangelogRow.Note -> item(row.key, "note") { NoteLine(row) }
                }
            }
        }
    }
    if (outline) OutlineSheet(entries, installed, position.number - 1, cameFrom, onJump = ::jump, onDismiss = { outline = false })
}

/** The release at the top of the list, and how far through all of them that is. */
private fun positionIn(list: LazyListState, rows: List<ChangelogRow>, count: Int, jumped: Int?): ListPosition {
    val end = list.canScrollBackward && !list.canScrollForward
    if (jumped != null) return ListPosition.of(jumped, count, end = end && jumped == count - 1)
    val first = list.firstVisibleItemIndex.coerceAtMost(rows.lastIndex)
    val index = rows.getOrNull(first)?.index ?: 0
    // Rows of this release that are above the top, as a share of its rows.
    val start = rows.indexOfFirst { it.index == index }
    val size = rows.count { it.index == index }.coerceAtLeast(1)
    return ListPosition.of(index, count, (first - start).toFloat() / size, end)
}

/** "0.7 (since 12 Dec) › 0.7.41 (30 Dec)" */
@Composable
private fun Breadcrumb(entries: List<ChangelogEntry>, here: ChangelogEntry) {
    val series = remember(entries, here) { ChangelogOutline.series(entries).first { here in it.entries } }
    val since = series.since?.let { " (since ${ChangelogOutline.date(it)})" }.orEmpty()
    val on = here.date?.let { " (${ChangelogOutline.date(it)})" }.orEmpty()
    Text(
        if (series.name == here.name) here.name + on else "${series.name}$since › ${here.name}$on",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SeriesHeader(series: ReleaseSeries) {
    val releases = if (series.entries.size == 1) "1 release" else "${series.entries.size} releases"
    Text(
        listOfNotNull(series.name, series.since?.let { "since ${ChangelogOutline.date(it)}" }, releases).joinToString(" · "),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun ReleaseHeader(entry: ChangelogEntry, installed: Boolean, open: Boolean, marked: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background = when { marked -> colors.secondaryContainer; open -> colors.surfaceVariant; else -> colors.surface }
    val toggle = if (entry.hasNotes) {
        Modifier.clickable(onClickLabel = if (open) "Hide the full notes" else "Show the full notes", onClick = onToggle)
            .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
    } else Modifier
    Column(Modifier.fillMaxWidth().background(background).then(toggle)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(entry.name, style = MaterialTheme.typography.titleMedium)
                    entry.date?.let { Text(ChangelogOutline.date(it), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                    if (installed) Text("installed", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                }
                entry.summaryLine?.let { Text(rememberMarkdownLine(it), style = MaterialTheme.typography.bodyMedium) }
                if (!open && entry.changes > 1) Text("${entry.changes} changes", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (entry.hasNotes) Icon(SoftFogIcons.ExpandMore, contentDescription = null, modifier = Modifier.padding(start = 8.dp).rotate(if (open) 180f else 0f))
        }
        HorizontalDivider()
    }
}

@Composable
private fun NoteLine(row: ChangelogRow.Note) {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (row.block is MdBlock.Heading) 12.dp else 4.dp)) { MarkdownBlock(row.block) }
}
