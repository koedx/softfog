package app.softfog.core.changelog

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.content.Context
import android.widget.Toast
import app.softfog.core.SoftFog
import app.softfog.core.update.UpdateRelease
import app.softfog.core.util.SoftFogIcons
import app.softfog.core.util.openLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What's new in an update (spec 04-changelog.md): the offered release's highlights, then the notes
 * of every release between the installed build and the offered one, newest first. A modal bottom
 * sheet: swipe it down or tap outside to close it. [onInstall] null hides the install button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(offered: UpdateRelease, newer: List<UpdateRelease>, onDismiss: () -> Unit, onInstall: (() -> Unit)?) {
    val context = LocalContext.current
    val config = SoftFog.config
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val releases = newer.ifEmpty { listOf(offered) }
    val highlights = ReleaseNotes.parse(offered.notes).highlights
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("What's new", style = MaterialTheme.typography.headlineSmall)
            Text(
                "${config.appName} ${config.version.name}" + (if (config.version.run > 0) " · build ${config.version.run}" else "") +
                    " → ${offered.label}" + (if (releases.size > 1) " · ${releases.size} releases" else ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (highlights.isNotEmpty()) {
                Text("Highlights", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                highlights.forEach { BulletLine(it) }
            }
            releases.forEach { rel ->
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(
                    rel.label + (rel.commit?.let { " · commit $it" } ?: ""),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                )
                val notes = ReleaseNotes.parse(rel.notes)
                // The offered release's highlights are shown above; older ones are part of their release.
                if (rel != offered) notes.highlights.forEach { BulletLine(it) }
                when {
                    notes.rest.isNotBlank() -> MarkdownText(notes.rest)
                    notes.highlights.isEmpty() -> Text("No notes for this release.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            TextButton(onClick = {
                openLink(context, "${config.sourceUrl}/releases/tag/${offered.tag}") { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
            }) { Text("Release page on GitHub") }
            onInstall?.let { install -> Button(onClick = { onDismiss(); install() }, modifier = Modifier.fillMaxWidth()) { Text("Update to ${offered.label}") } }
        }
    }
}

/** The bundled changelog, read and parsed once per process. */
internal object BundledChangelog {
    @Volatile private var cached: Pair<String, Changelog?>? = null

    fun load(context: Context, asset: String): Changelog? {
        cached?.takeIf { it.first == asset }?.let { return it.second }
        val parsed = runCatching { context.assets.open(asset).bufferedReader().use { Changelog.parse(it.readText()) } }.getOrNull()
        cached = asset to parsed
        return parsed
    }
}

@Composable
internal fun rememberBundledChangelog(): Changelog? {
    val context = LocalContext.current
    val asset = SoftFog.config.changelogAsset ?: return null
    val log by produceState<Changelog?>(null, asset) { value = withContext(Dispatchers.IO) { BundledChangelog.load(context, asset) } }
    return log
}

/**
 * About's "What's new in <version>" card (spec 04-changelog.md): collapsed by default; expanded it
 * shows the installed version's section of the bundled changelog. "Full changelog" opens the
 * whole history. Shows nothing when the app bundles no changelog.
 */
@Composable
fun WhatsNewPanel(onFullChangelog: () -> Unit, modifier: Modifier = Modifier) {
    val log = rememberBundledChangelog() ?: return
    val version = SoftFog.config.version.name
    val entry = log.forVersion(version)
    var open by rememberSaveable { mutableStateOf(false) }
    Card(modifier.fillMaxWidth()) {
        Column {
            ListItem(
                headlineContent = { Text("What's new in $version" + if (entry?.unreleased == true) " (unreleased)" else "") },
                supportingContent = {
                    Text(
                        when {
                            entry == null -> "This version has no notes"
                            open -> entry.date?.let { "Released $it" } ?: "Changes since the last release"
                            entry.notes.highlights.isNotEmpty() -> Markdown.plain(entry.notes.highlights.first()) +
                                if (entry.notes.highlights.size > 1) " (+${entry.notes.highlights.size - 1} more)" else ""
                            else -> "Tap to show"
                        },
                        maxLines = 2,
                    )
                },
                trailingContent = if (entry != null) {
                    { Icon(SoftFogIcons.ExpandMore, contentDescription = if (open) "Collapse" else "Expand", modifier = Modifier.rotate(if (open) 180f else 0f)) }
                } else null,
                modifier = if (entry != null) Modifier.clickable { open = !open } else Modifier,
            )
            AnimatedVisibility(open && entry != null) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    entry?.notes?.highlights?.forEach { BulletLine(it) }
                    if (entry != null && entry.notes.rest.isNotBlank()) MarkdownText(entry.notes.rest, Modifier.padding(top = 4.dp))
                }
            }
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Full changelog") },
                supportingContent = { Text("Every version's changes, newest first") },
                modifier = Modifier.clickable(onClick = onFullChangelog),
            )
        }
    }
}
