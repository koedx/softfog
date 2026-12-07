package app.softfog.core.about

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.softfog.core.SoftFog
import app.softfog.core.util.SoftFogIcons
import com.mikepenz.aboutlibraries.ui.compose.android.produceLibraries
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer

/**
 * Open-source licences (spec 03-about-licences.md): the app's own licence, its native libraries
 * with their texts from assets and the notice file, then the Maven libraries AboutLibraries
 * collected at build time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val config = SoftFog.config
    var open by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    open?.let { (title, assets) -> AssetTextDialog(title, assets) { open = null } }

    val header: LazyListScope.() -> Unit = {
        config.license?.let { lic ->
            item { Section("This app") }
            item {
                ListItem(
                    headlineContent = { Text(config.appName) },
                    supportingContent = { Text("${lic.spdx} · Copyright ${lic.holder}") },
                    modifier = lic.textAsset?.let { a -> Modifier.clickable { open = "${config.appName} licence" to listOf(a) } } ?: Modifier,
                )
            }
        }
        if (config.nativeLibs.isNotEmpty() || config.noticeAsset != null) item { Section(if (config.nativeLibs.isNotEmpty()) "Native libraries" else "Notices") }
        config.nativeLibs.forEach { lib ->
            item {
                ListItem(
                    headlineContent = { Text("${lib.name} ${lib.version}") },
                    supportingContent = { Text(lib.spdx + (lib.url?.let { " · $it" } ?: "")) },
                    modifier = Modifier.clickable { open = "${lib.name} licence" to lib.textAssets },
                )
            }
        }
        config.noticeAsset?.let { notice ->
            item {
                ListItem(
                    headlineContent = { Text("Notice") },
                    supportingContent = { Text("Versions, sources and how to relink") },
                    modifier = Modifier.clickable { open = "Notice" to listOf(notice) },
                )
            }
        }
        item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
        item { Section("Libraries") }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Open-source licences") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(SoftFogIcons.Back, contentDescription = "Back") } },
        )
    }) { padding ->
        val res = config.aboutLibraries
        if (res != null) {
            val libraries by produceLibraries(res)
            LibrariesContainer(libraries, Modifier.fillMaxSize(), contentPadding = padding, header = header)
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())) {
                header()
                item { Text("No library list in this build.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}
