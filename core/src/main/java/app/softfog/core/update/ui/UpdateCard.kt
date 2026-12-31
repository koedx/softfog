package app.softfog.core.update.ui

import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import app.softfog.core.update.DeltaText
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.softfog.core.SoftFog
import app.softfog.core.changelog.BulletLine
import app.softfog.core.changelog.ReleaseNotes
import app.softfog.core.changelog.WhatsNewSheet
import app.softfog.core.update.CheckLimits
import app.softfog.core.update.UpdateChannel
import app.softfog.core.update.UpdateRelease
import app.softfog.core.update.UpdateState
import app.softfog.core.util.LocalTime
import app.softfog.core.util.SoftFogIcons
import app.softfog.core.util.formatBytes
import app.softfog.core.util.formatDuration

/**
 * The update card on the About screen (spec 03-about-licences.md): what is new, the check and the
 * install with its progress, and GitHub's remaining requests. Never silent: every state is shown.
 */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val updater = SoftFog.updater
    val context = LocalContext.current
    val data by updater.store.data.collectAsStateWithLifecycle()
    val state by updater.state.collectAsStateWithLifecycle()
    val offer by updater.offer.collectAsStateWithLifecycle()
    val estimates by updater.estimates.collectAsStateWithLifecycle()
    val continuable by updater.continuable.collectAsStateWithLifecycle()
    // Back from Android's install setting (possibly in a new process): offer to continue (D-011).
    // Whether the app reopens itself after an update (D-013); rechecked when back from Android's setting.
    var reopen by remember { mutableStateOf(updater.reopenSupport()) }
    LifecycleResumeEffect(Unit) {
        updater.recheckPermission()
        reopen = updater.reopenSupport()
        onPauseOrDispose { }
    }
    // The download size of the offer, planned once in the background when the card shows it (D-007).
    LaunchedEffect(offer.available?.tag) { offer.available?.let(updater::estimate) }
    val busy = state is UpdateState.Checking || state.active
    var pendingInstall by remember { mutableStateOf<UpdateRelease?>(null) }
    var notesOpen by rememberSaveable { mutableStateOf(false) }
    // Android 13+ asks for the notification permission at the first install; the update runs either way.
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingInstall?.let(updater::install); pendingInstall = null
    }
    fun install(rel: UpdateRelease) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingInstall = rel
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else updater.install(rel)
    }

    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Updates", style = MaterialTheme.typography.titleMedium)
            if (data.channel != UpdateChannel.Stable) {
                Text("Channel: ${data.channel.label} (development builds)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            val available = offer.available
            val newest = offer.newest
            if (available != null) {
                // The offered build, its commit, and the What's new button (spec 04-changelog.md).
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "New: ${available.label}" + (available.commit?.let { " · commit $it" } ?: "") + " · " +
                            DeltaText.offer(available.size, estimates[available.tag]),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { notesOpen = true }) { Icon(SoftFogIcons.Info, contentDescription = "What's new in ${available.label}") }
                }
                val highlights = remember(available.notes) { ReleaseNotes.parse(available.notes).highlights }
                highlights.take(3).forEach { BulletLine(it, style = MaterialTheme.typography.bodySmall) }
                if (highlights.size > 3) Text("…and ${highlights.size - 3} more: tap ⓘ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (notesOpen) WhatsNewSheet(available, offer.newer, onDismiss = { notesOpen = false }, onInstall = if (busy) null else ({ install(available) }))
            } else {
                Text(
                    if (newest != null) "Newest ${data.channel.label.lowercase()} release: ${newest.label}. You're up to date."
                    else "No check has found a ${data.channel.label.lowercase()} release yet.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            data.lastResult?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

            when (val s = state) {
                UpdateState.Checking -> { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Checking GitHub…", style = MaterialTheme.typography.bodySmall) }
                UpdateState.Preparing -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Getting ready: waiting for work in progress to reach a safe point…", style = MaterialTheme.typography.bodySmall)
                }
                is UpdateState.Downloading -> {
                    LinearProgressIndicator(progress = { if (s.total > 0) (s.done.toFloat() / s.total).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth())
                    Text(s.note, style = MaterialTheme.typography.bodySmall)
                    DeltaText.copied(s.apkSize, s.total)?.takeIf { s.total > 0 }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text(
                        "${formatBytes(s.done)} of ${formatBytes(s.total)} to fetch" +
                            (if (s.bytesPerSecond > 0) " · ${formatBytes(s.bytesPerSecond)}/s" else "") +
                            (s.etaSeconds?.let { " · ${formatDuration(it)} left" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                UpdateState.Installing -> {
                    val problem by updater.silentProblem.collectAsStateWithLifecycle()
                    problem?.let { Text("$it, so Android asks this time.", style = MaterialTheme.typography.bodySmall) }
                    Text("Waiting for Android's confirmation. Allow the update when it asks; the app then restarts.", style = MaterialTheme.typography.bodySmall)
                    Text("No confirmation screen? Open it again, or Cancel.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { updater.reopenConfirmation() }) { Text("Open the confirmation") }
                }
                UpdateState.InstallingSilently -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Installing through Shizuku: no confirmation needed. The app restarts in a moment.", style = MaterialTheme.typography.bodySmall)
                }
                UpdateState.NeedsInstallPermission -> {
                    Text("Android needs your OK once to let ${SoftFog.config.appName} install updates.", color = MaterialTheme.colorScheme.error)
                    Button(onClick = {
                        updater.dismissFailure()
                        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
                    }) { Text("Open the Android setting") }
                    Text("Turn on \"Allow from this source\", then come back here to continue.", style = MaterialTheme.typography.bodySmall)
                }
                is UpdateState.Failed -> {
                    Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = updater::dismissFailure) { Text("Dismiss") }
                }
                UpdateState.Idle -> continuable?.let {
                    Text("Android now lets ${SoftFog.config.appName} install updates: continue where the update stopped.", style = MaterialTheme.typography.bodySmall)
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = updater::checkNow, enabled = !busy) { Text("Check now") }
                available?.let { rel -> Button(onClick = { install(rel) }, enabled = !busy) {
                    Text((if (continuable?.tag == rel.tag) "Continue update to " else "Update to ") + rel.label)
                } }
                if (state is UpdateState.Downloading || state is UpdateState.Preparing || state == UpdateState.Installing) OutlinedButton(onClick = updater::cancel) { Text("Cancel") }
            }
            Text(
                "The update is rebuilt from the installed app plus only what changed, and checked against GitHub's SHA-256 before Android installs it.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(reopen.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (reopen.canOffer) TextButton(onClick = { runCatching { context.startActivity(updater.overlaySettingsIntent()) } }) {
                Text("Allow Display over other apps")
            }
            ShizukuSetting()
            val l = data.limits
            Text(
                "GitHub requests left: ${l.remaining ?: "not known yet"}" + (l.resetAtSec?.let { " · window resets ${LocalTime.dateTime(it * 1000)}" } ?: ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The schedule of automatic checks: on the About screen until the app has Settings, then in Settings. */
@Composable
fun UpdateScheduleSetting(modifier: Modifier = Modifier) {
    val updater = SoftFog.updater
    val data by updater.store.data.collectAsStateWithLifecycle()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Automatic update checks", style = MaterialTheme.typography.titleSmall)
        RadioList(
            options = app.softfog.core.update.UpdateSchedule.entries,
            selected = data.schedule,
            label = { it.label },
            onSelect = { updater.setSchedule(it) },
        )
        Text(
            "Automatic checks only look and tell you; they never download or install. They keep at least ${CheckLimits.MIN_GAP_MS / 60_000} minutes " +
                "apart, run at most ${CheckLimits.MAX_PER_HOUR} an hour, and stop when GitHub reports fewer than ${CheckLimits.RESERVE} requests left " +
                "(GitHub allows 60 an hour per network address). \"Check now\" always works until GitHub's limit is used up.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Silent installs through Shizuku (D-014): the switch, Shizuku's state in one line, and a button
 * that asks Shizuku for its permission. Rechecked whenever the screen resumes.
 */
@Composable
fun ShizukuSetting(modifier: Modifier = Modifier) {
    val updater = SoftFog.updater
    val data by updater.store.data.collectAsStateWithLifecycle()
    var status by remember { mutableStateOf(updater.shizukuStatus()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        status = updater.shizukuStatus()
        onPauseOrDispose { }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Install silently with Shizuku", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = data.shizuku, onCheckedChange = { updater.setShizuku(it) })
        }
        Text(
            if (data.shizuku) status.text + if (status != app.softfog.core.update.ShizukuStatus.Ready) "; until then Android asks as usual" else ""
            else "Off: Android asks you to confirm each update",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (data.shizuku && status == app.softfog.core.update.ShizukuStatus.NoPermission) TextButton(onClick = {
            scope.launch { updater.requestShizuku(); status = updater.shizukuStatus() }
        }) { Text("Allow in Shizuku") }
    }
}
