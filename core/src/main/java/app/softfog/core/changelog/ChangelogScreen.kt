package app.softfog.core.changelog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.softfog.core.SoftFog
import app.softfog.core.util.SoftFogIcons

/** The whole bundled changelog, newest first (spec 04-changelog.md); the installed version is marked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val log = rememberBundledChangelog()
    val installed = SoftFog.config.version.name
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Changelog") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(SoftFogIcons.Back, contentDescription = "Back") } },
        )
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val entries = log?.entries?.filter { !it.notes.isEmpty || !it.unreleased }.orEmpty()
            if (entries.isEmpty()) item { Text("No changelog in this build.", style = MaterialTheme.typography.bodySmall) }
            items(entries) { e ->
                Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        e.title + if (e.name == installed) " · installed" else "",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (e.name == installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    e.notes.highlights.forEach { BulletLine(it) }
                    if (e.notes.rest.isNotBlank()) MarkdownText(e.notes.rest, Modifier.padding(top = 4.dp))
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}
