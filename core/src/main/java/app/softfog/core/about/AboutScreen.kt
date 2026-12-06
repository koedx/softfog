package app.softfog.core.about

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.softfog.core.SoftFog
import app.softfog.core.SoftFogCore
import app.softfog.core.update.ui.UpdateCard
import app.softfog.core.update.ui.UpdateScheduleSetting
import app.softfog.core.util.SoftFogIcons
import kotlinx.coroutines.launch

/**
 * The About screen (spec 03-about-licences.md): version, revision date, build run and commit, the
 * update card, the schedule (until the app has Settings), the hidden Developer options, the source
 * link, the app's licence, the licences screen and "Copy device info". Tapping the version 7 times
 * shows Developer options.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit, onLicenses: () -> Unit, showSchedule: Boolean = true) {
    BackHandler(onBack = onBack)
    val config = SoftFog.config
    val updater = SoftFog.updater
    val context = LocalContext.current
    val data by updater.store.data.collectAsStateWithLifecycle()
    val state by updater.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val taps = remember { TapUnlock() }
    var licenceOpen by remember { mutableStateOf(false) }
    val v = config.version

    fun say(message: String) = scope.launch {
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(message)
    }

    if (licenceOpen && config.license.textAsset != null) {
        AssetTextDialog("${config.appName} licence", listOf(config.license.textAsset)) { licenceOpen = false }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(SoftFogIcons.Back, contentDescription = "Back") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Icon(painterResource(config.icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                    // The version block is the hidden Developer options gesture's target.
                    Column(
                        Modifier.weight(1f).clickable {
                            when (val r = taps.tap(System.currentTimeMillis(), data.devOptions)) {
                                is TapUnlock.Result.Countdown -> say("${r.left} more ${if (r.left == 1) "tap" else "taps"} to show developer options")
                                TapUnlock.Result.Unlocked -> { updater.showDevOptions(); say("Developer options are shown below") }
                                TapUnlock.Result.AlreadyUnlocked -> say("Developer options are already shown")
                                TapUnlock.Result.Nothing -> Unit
                            }
                        },
                    ) {
                        Text(config.appName, style = MaterialTheme.typography.headlineSmall)
                        Text("Version ${v.name} · ${v.revisionDate}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            (if (v.run > 0) "Build ${v.run}" else "Local build") + if (v.commit.isNotEmpty()) " · commit ${v.shortCommit}" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                UpdateCard()

                if (showSchedule) {
                    Card(Modifier.fillMaxWidth()) { UpdateScheduleSetting(Modifier.padding(16.dp)) }
                }

                if (data.devOptions) DevOptionsCard(data, enabled = !state.active)

                Card(Modifier.fillMaxWidth()) {
                    Column {
                        ListItem(
                            headlineContent = { Text("Source code") },
                            supportingContent = { Text(config.sourceUrl) },
                            modifier = Modifier.clickable { open(context, config.sourceUrl) { say(it) } },
                        )
                        if (v.commit.isNotEmpty()) {
                            ListItem(
                                headlineContent = { Text("This build's commit") },
                                supportingContent = { Text(v.shortCommit) },
                                modifier = Modifier.clickable { open(context, "${config.sourceUrl}/commit/${v.commit}") { say(it) } },
                            )
                        }
                        HorizontalDivider()
                        ListItem(
                            headlineContent = { Text("Licence: ${config.license.spdx}") },
                            supportingContent = { Text("Copyright ${config.license.holder}") },
                            modifier = if (config.license.textAsset != null) Modifier.clickable { licenceOpen = true } else Modifier,
                        )
                        ListItem(
                            headlineContent = { Text("Open-source licences") },
                            supportingContent = { Text("Libraries this app is built with") },
                            modifier = Modifier.clickable(onClick = onLicenses),
                        )
                        HorizontalDivider()
                        ListItem(
                            headlineContent = { Text("Copy device info") },
                            supportingContent = { Text("Version, build and device details for a bug report") },
                            modifier = Modifier.clickable {
                                copy(context, "${config.appName} device info", DeviceInfo.text(context, config, data.channel))
                                if (Build.VERSION.SDK_INT < 33) say("Device info copied")
                            },
                        )
                    }
                }

                Text(
                    "SoftFog core ${SoftFogCore.VERSION}",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

private fun open(context: Context, url: String, say: (String) -> Unit) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        copy(context, "Link", url)
        say("No app can open links; the link was copied")
    }
}

private fun copy(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
}
