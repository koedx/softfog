package app.softfog.core.update

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Environment
import android.os.StatFs
import app.softfog.core.SoftFog
import app.softfog.core.SoftFogConfig
import app.softfog.core.SoftFogCore
import app.softfog.core.util.LocalTime
import app.softfog.core.util.SpeedMeter
import app.softfog.core.util.formatBytes
import app.softfog.core.util.roundedEta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * The release to offer in the chosen channel, the newest one there (newer or not), and every
 * release between the installed build and the offered one, newest first, for their notes.
 */
data class Offer(val available: UpdateRelease?, val newest: UpdateRelease?, val newer: List<UpdateRelease> = emptyList())

/**
 * Looks for newer builds on GitHub and updates the app in place (spec 02-updates.md).
 * Checks are rate limited ([CheckLimits]); the update is rebuilt from the installed APK plus the
 * changed bytes ([ApkPatch], else [DeltaPlanner]), streamed into a PackageInstaller session and verified
 * against the release's SHA-256 before it is committed. The app's [app.softfog.core.update.BusyHook]
 * is asked before the download and again before the commit.
 */
class Updater internal constructor(private val context: Context, private val config: SoftFogConfig) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = GitHubHttp("softfog-core/${SoftFogCore.VERSION} (${config.appName}/${config.version.name})")
    private val apk = InstalledApk(context)

    /** The installed APK's native ABIs and size, for "Copy device info". */
    internal val installedApkSummary: String
        get() = (if (apk.abis.isEmpty()) "no native code" else apk.abis.sorted().joinToString("+")) +
            ", ${apk.file.length()} bytes, update file ${config.apks[variant].glob}"
    private val variant by lazy { Releases.chooseVariant(config.apks, apk.abis) }
    private val notifier = UpdateNotifier(context, config)

    val store = UpdateStore(context)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** True while an install is under way; the app should not start long work then. */
    val active: StateFlow<Boolean> = _state.map { it.active }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, false)

    /** What to offer in the chosen channel. Computed off the main thread (it may hash the installed APK once). */
    val offer: StateFlow<Offer> = store.data
        .map { d ->
            val installed = installedBuild()
            val pick = Releases.pick(d.releases, d.channel, installed)
            Offer(pick, Releases.newest(d.releases, d.channel), pick?.let { Releases.newerUpTo(d.releases, d.channel, installed, it) } ?: emptyList())
        }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, Offer(null, null))

    private var job: Job? = null

    /** Installs without Android's confirmation; a test puts its own here. */
    internal var silentInstaller: SilentInstaller = ShizukuInstall

    private val _silentProblem = MutableStateFlow<String?>(null)

    /**
     * Why the current or last install didn't go through Shizuku although it was ready, so Android
     * asks after all; null when that didn't happen. Cleared when the next install starts.
     */
    val silentProblem: StateFlow<String?> = _silentProblem.asStateFlow()

    /** Install sessions this process created; the leftover cleanup never touches them. */
    private val ownSessions: MutableSet<Int> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Whether Android lets this app install packages; refreshed by [recheckPermission]. */
    private val permitted = MutableStateFlow(canInstall())

    /**
     * The release an update stopped at for the install permission, once Android allows installs
     * again and while it is still on offer: the card offers to continue it with one tap (D-011).
     */
    val continuable: StateFlow<UpdateRelease?> = combine(store.data, offer, permitted) { d, o, ok ->
        d.permissionWait?.continueWith(System.currentTimeMillis(), ok, o.available)
    }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Call when the screen with the update card resumes: the user may be back from Android's
     * install setting, in this process or in a new one if Android stopped the app meanwhile.
     */
    fun recheckPermission() {
        val ok = canInstall()
        permitted.value = ok
        if (ok && _state.value == UpdateState.NeedsInstallPermission) _state.value = UpdateState.Idle
        val wait = store.current().permissionWait ?: return
        if (!wait.fresh(System.currentTimeMillis())) scope.launch { store.update { it.copy(permissionWait = null) } }
        else if (ok) {
            UpdateLog.i("Install permission is on; offering to continue the update to ${wait.tag}")
            // The "needs your OK" notification may have outlived the process that posted it.
            if (!_state.value.active) notifier.clear()
        }
    }

    private fun canInstall() = context.packageManager.canRequestPackageInstalls()

    /**
     * Bytes an update to each release would fetch, by tag (D-007): the size of the patch from the
     * installed build, else planned from two small range reads of the release's zip directory
     * (GitHub's download servers, not the rate-limited API) and the installed APK. Filled by [estimate]; a release missing here hasn't been estimated.
     */
    private val _estimates = MutableStateFlow<Map<String, Long>>(emptyMap())
    val estimates: StateFlow<Map<String, Long>> = _estimates.asStateFlow()
    private var estimateJob: Job? = null

    /** Estimates [rel]'s download once, in the background; does nothing while an install runs. */
    fun estimate(rel: UpdateRelease) {
        if (rel.tag in _estimates.value || estimateJob?.isActive == true || busyNow) return
        estimateJob = scope.launch {
            val fetch = runCatching {
                withContext(Dispatchers.IO) { rel.patchFrom(installedDigest())?.size } ?: DeltaPlanner.fetchBytes(planRanges(rel))
            }.onFailure { if (it is CancellationException) throw it; UpdateLog.w("Couldn't estimate the delta for ${rel.tag}", it) }.getOrNull()
            _estimates.value = _estimates.value + (rel.tag to (fetch ?: rel.size))
        }
    }
    /** The busy hook said Ready for the install in progress, so a failure must undo it. */
    @Volatile private var prepared = false
    /** From the start of an install until it ends: only then does the state show in the shade. */
    @Volatile private var installing = false

    /** Deletes files an earlier process left; an install waits for it, or it could lose its own. */
    private val cleanup: Job

    init {
        scope.launch { abandonLeftoverSessions() }
        // A silent install's staged APK left by an earlier process (D-014): never needed again.
        cleanup = scope.launch {
            if (silentFile.delete()) UpdateLog.i("Deleted a staged update left by an earlier process")
            if (patchFile.delete()) UpdateLog.i("Deleted an update patch left by an earlier process")
        }
        scope.launch {
            _state.collect { s ->
                if (!installing) return@collect
                if (s is UpdateState.Idle || s is UpdateState.Checking) { notifier.clear(); installing = false } else notifier.show(s)
                if (s is UpdateState.Failed || s == UpdateState.NeedsInstallPermission) installing = false
            }
        }
    }

    private val busyNow get() = job?.isActive == true

    /** Automatic check, within the limits and the chosen schedule. Call on a real start of the app, not on rotation. */
    fun checkOnOpen() = launch { check(silent = true) }

    /** The "Check now" button: always allowed unless GitHub's limit is used up. */
    fun checkNow() = launch { check(silent = false) }

    fun install(release: UpdateRelease) = launch { doInstall(release) }

    /**
     * The Cancel button. While Android's confirmation is awaited ([UpdateState.Installing]) there
     * is no job to cancel: the committed session is abandoned and the app's paused work told, so
     * the card is never stuck there (D-009).
     */
    fun cancel() {
        if (_state.value == UpdateState.Installing) {
            UpdateLog.i("Cancel while waiting for Android's confirmation: abandoning session $committedSession")
            committedSession?.let { id -> runCatching { context.packageManager.packageInstaller.abandonSession(id) } }
            committedSession = null
            confirmIntent = null
            abandoned("Update cancelled; nothing was installed.")
        } else job?.cancel()
    }

    /** Opens Android's confirmation screen again (it may not have shown, or was dismissed). Returns false if there is none. */
    fun reopenConfirmation(): Boolean {
        val intent = confirmIntent ?: return false
        return runCatching { context.startActivity(intent) }.onFailure { UpdateLog.w("Couldn't reopen the confirmation", it) }.isSuccess
    }

    fun setSchedule(schedule: UpdateSchedule) = scope.launch { store.update { it.copy(schedule = schedule) } }

    fun setChannel(channel: UpdateChannel) = scope.launch { store.update { it.copy(channel = channel) } }

    /** Silent installs through Shizuku (D-014): used for an install only when [shizukuStatus] is Ready. */
    fun setShizuku(on: Boolean) = scope.launch { store.update { it.copy(shizuku = on) } }

    /** Shizuku's state now: installed, running, allowed (D-014). Cheap; call when a screen shows it. */
    fun shizukuStatus(): ShizukuStatus = silentInstaller.status(context)

    /** Asks Shizuku for its permission; Shizuku shows its own dialog. True once allowed. */
    suspend fun requestShizuku(): Boolean = ShizukuInstall.requestPermission()

    /** Shows the Developer options section (D-003). */
    fun showDevOptions() = scope.launch { store.update { it.copy(devOptions = true) } }

    /** Hides Developer options again and returns to the Stable channel. */
    fun hideDevOptions() = scope.launch { store.update { it.copy(devOptions = false, channel = UpdateChannel.Stable) } }

    fun dismissFailure() {
        if (_state.value is UpdateState.Failed || _state.value == UpdateState.NeedsInstallPermission) _state.value = UpdateState.Idle
    }

    /** Android's confirmation screen was started; the notification can reopen it. */
    internal fun confirmation(intent: Intent) {
        confirmIntent = intent
        notifier.confirmation(intent)
        // The notification went up at the commit, before Android sent this screen: point it here now.
        if (_state.value == UpdateState.Installing) notifier.show(UpdateState.Installing)
    }

    @Volatile private var confirmIntent: Intent? = null
    @Volatile private var committedSession: Int? = null

    private fun launch(block: suspend () -> Unit) {
        if (busyNow) return
        job = scope.launch { block() }
    }

    private suspend fun installedBuild(): InstalledBuild = withContext(Dispatchers.IO) {
        InstalledBuild(config.version.name, config.version.run) { installedDigest() }
    }

    /** The installed APK's SHA-256, hashed once per installed file and remembered. */
    private fun installedDigest(): String? {
        val key = apk.digestKey
        val d = store.current()
        if (d.installedDigestKey == key && d.installedDigest != null) return d.installedDigest
        val sha = apk.sha256() ?: return null
        scope.launch { store.update { it.copy(installedDigestKey = key, installedDigest = sha) } }
        return sha
    }

    // ---- checking

    private suspend fun check(silent: Boolean) {
        val now = System.currentTimeMillis()
        val d = store.current()
        val gate = if (silent) CheckLimits.silent(now, d.limits, d.schedule) else CheckLimits.manual(now, d.limits)
        if (gate is Gate.Wait) {
            // A silent check that isn't due stays quiet; a manual one explains itself.
            if (!silent) _state.value = UpdateState.Failed("${gate.why}. Try again after ${stamp(gate.untilMs)}.")
            return
        }
        UpdateLog.i("Check (${if (silent) "silent" else "manual"}) starting")
        _state.value = UpdateState.Checking
        store.update { it.copy(limits = CheckLimits.recordRequest(now, it.limits, silent)) }
        try {
            val r = http.releases(config.repo, d.etag)
            val done = System.currentTimeMillis()
            when (r.code) {
                200, 304 -> {
                    val installed = installedBuild()
                    val releases = Releases.trimSeen(
                        if (r.code == 200) Releases.candidates(Releases.parse(r.body ?: "[]"), config.apks, variant) else d.releases,
                        installed,
                    )
                    val channel = store.current().channel
                    val picked = Releases.pick(releases, channel, installed)
                    val newest = Releases.newest(releases, channel)
                    val result = when {
                        picked != null -> "Checked ${stamp(done)}: ${picked.label} is available"
                        newest == null -> "Checked ${stamp(done)}: no ${channel.label.lowercase()} release found"
                        else -> "Checked ${stamp(done)}: up to date"
                    }
                    store.update {
                        it.copy(
                            limits = CheckLimits.recordAnswer(done, it.limits, r.remaining, r.resetAtSec, ok = true),
                            etag = if (r.code == 200) r.etag else it.etag,
                            releases = releases,
                            lastResult = result,
                        )
                    }
                    UpdateLog.i(result)
                    _state.value = UpdateState.Idle
                }
                else -> {
                    val limited = r.code == 403 || r.code == 429
                    val msg = if (limited) "GitHub refused the check (request limit?)" else "GitHub answered HTTP ${r.code}"
                    store.update {
                        it.copy(limits = CheckLimits.recordAnswer(done, it.limits, r.remaining, r.resetAtSec, ok = false), lastResult = "Checked ${stamp(done)}: $msg")
                    }
                    _state.value = if (silent) UpdateState.Idle
                    else UpdateState.Failed(msg + if (limited && r.resetAtSec != null) "; resets ${stamp(r.resetAtSec * 1000)}" else "")
                }
            }
        } catch (e: CancellationException) {
            _state.value = UpdateState.Idle
            throw e
        } catch (e: Exception) {
            val msg = if (e is IOException) "No connection to GitHub (${e.message ?: e.javaClass.simpleName})"
            else "Couldn't read GitHub's answer (${e.message ?: e.javaClass.simpleName})"
            UpdateLog.w(msg, e)
            store.update { it.copy(lastResult = "Checked ${stamp(System.currentTimeMillis())}: $msg") }
            _state.value = if (silent) UpdateState.Idle else UpdateState.Failed(msg)
        }
    }

    // ---- installing

    private suspend fun doInstall(rel: UpdateRelease) {
        cleanup.join()
        installing = true
        _silentProblem.value = null
        confirmIntent = null
        notifier.confirmation(null)
        UpdateLog.i("Install of ${rel.tag} (${rel.size} bytes) requested")
        // Silent install (D-014): only when the user turned it on and Shizuku is running and allowed.
        val shizuku = silentInstaller.status(context)
        val silent = store.current().shizuku && shizuku == ShizukuStatus.Ready
        if (store.current().shizuku && !silent) UpdateLog.i("Silent install is on but ${shizuku.text}; using Android's installer")
        if (!silent && !canInstall()) {
            // Remembered so the update can continue after the user turns the permission on, even if
            // Android stops the app while they do (D-011).
            permitted.value = false
            store.update { it.copy(permissionWait = PermissionWait(rel.tag, System.currentTimeMillis())) }
            UpdateLog.i("Install permission is off; waiting for the user to allow it")
            _state.value = UpdateState.NeedsInstallPermission
            return
        }
        permitted.value = canInstall()
        if (store.current().permissionWait != null) store.update { it.copy(permissionWait = null) }
        val free = runCatching { StatFs(Environment.getDataDirectory().path).availableBytes }.getOrNull()
        if (free != null && free < rel.size + MARGIN) {
            _state.value = UpdateState.Failed("Not enough free space: the update needs about ${formatBytes(rel.size + MARGIN)} and ${formatBytes(free)} is free.")
            return
        }
        try {
            // The app is stopped while Android replaces it, so its work must be safe first.
            if (!askApp()) return
            _state.value = UpdateState.Downloading(0, rel.size, 0, null, "Planning the update", rel.size)
            val patch = withContext(Dispatchers.IO) { rel.patchFrom(installedDigest()) }
            if (patch == null) UpdateLog.i("No patch from the installed build (${rel.patches.size} from others)")
            var way: Way = patch?.let(Way::Patch) ?: rangesOrAll(rel)
            while (true) {
                if (silent) {
                    val file = try {
                        UpdateLog.i("Staging for Shizuku: ${way.note}; fetching ${way.fetch} of ${rel.size} bytes")
                        stageFile(rel, way)
                    } catch (e: UpdateException) {
                        way = next(rel, way, e) ?: throw e
                        continue
                    }
                    try {
                        if (!askApp()) return
                        if (installSilently(file, way, rel)) return
                        // Shizuku couldn't be reached: the verified file goes to Android's installer instead.
                        if (!canInstall()) {
                            abandoned("${_silentProblem.value}, and Android's install permission is off; nothing was installed.")
                            return
                        }
                        val id = stageFromFile(file, rel)
                        UpdatedReceiver.markPending(context, fetched = way.fetch, apkSize = rel.size)
                        commit(id)
                        committedSession = id
                        store.update { it.copy(committed = CommittedSession(id, System.currentTimeMillis())) }
                        UpdateLog.i("Committed session $id; waiting for Android's confirmation")
                        _state.value = UpdateState.Installing
                        return
                    } finally {
                        file.delete()
                    }
                }
                val id = try {
                    UpdateLog.i("Staging: ${way.note}; fetching ${way.fetch} of ${rel.size} bytes")
                    stage(rel, way)
                } catch (e: UpdateException) {
                    way = next(rel, way, e) ?: throw e
                    continue
                }
                // Asked again: the app may have started work during the download.
                if (!askApp()) {
                    runCatching { context.packageManager.packageInstaller.abandonSession(id) }
                    return
                }
                UpdatedReceiver.markPending(context, fetched = way.fetch, apkSize = rel.size)
                commit(id)
                committedSession = id
                store.update { it.copy(committed = CommittedSession(id, System.currentTimeMillis())) }
                UpdateLog.i("Committed session $id; waiting for Android's confirmation")
                _state.value = UpdateState.Installing
                return
            }
        } catch (e: CancellationException) {
            abandoned("Update cancelled; nothing was installed.")
            throw e
        } catch (e: Exception) {
            UpdateLog.e("Install failed", e)
            abandoned("Update failed: ${e.message ?: e.javaClass.simpleName}. Nothing was installed.")
        }
    }

    /** The changed byte ranges, planned from both APKs' zip directories. */
    private suspend fun planRanges(rel: UpdateRelease): List<Segment> = withContext(Dispatchers.IO) {
        RandomAccessFile(apk.file, "r").use { seed ->
            DeltaPlanner.plan(DeltaPlanner.parseZip(RemoteSource(rel)), DeltaPlanner.parseZip(FileSource(seed)), rel.size)
        }
    }

    private suspend fun rangesOrAll(rel: UpdateRelease): Way.Ranges = try {
        Way.Ranges(planRanges(rel), "Fetching only what changed")
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        UpdateLog.w("Delta planning failed; falling back to the whole APK", e)
        Way.Ranges(DeltaPlanner.full(rel.size), "Downloading the whole APK (the delta couldn't be planned)")
    }

    /** What to try after [failed]: ranges after a patch, the whole file after ranges, nothing after that or without a network. */
    private suspend fun next(rel: UpdateRelease, failed: Way, why: UpdateException): Way? {
        if (why is NetworkException) return null
        UpdateLog.w("${failed.note}: failed", why)
        return when (failed) {
            is Way.Patch -> rangesOrAll(rel)
            is Way.Ranges -> if (!failed.copies) null
            else Way.Ranges(DeltaPlanner.full(rel.size), "The rebuilt APK didn't verify (${why.message}); downloading the whole APK")
        }
    }

    /** Asks the app's busy hook; on Busy the update stops with the app's reason. */
    private suspend fun askApp(): Boolean {
        _state.value = UpdateState.Preparing
        UpdateLog.i("Asking the app to get ready (busy hook)")
        // Never wait forever on the app (D-009): no answer in time counts as Busy.
        val answer = withTimeoutOrNull(BUSY_TIMEOUT_MS) { config.busy.prepareForInstall() }
            ?: Readiness.Busy("it didn't reach a safe point within ${BUSY_TIMEOUT_MS / 1000} seconds")
        UpdateLog.i("Busy hook answered: $answer")
        return when (val r = answer) {
            Readiness.Ready -> { prepared = true; true }
            is Readiness.Busy -> {
                abandoned("Can't update right now: ${r.reason}. Try again when it has finished.")
                false
            }
        }
    }

    private fun abandoned(message: String) {
        UpdateLog.i("Update ended: $message")
        UpdatedReceiver.clearPending(context)
        if (prepared) { prepared = false; runCatching { config.busy.installAbandoned() } }
        _state.value = UpdateState.Failed(message)
    }

    /**
     * Install sessions left by an earlier process take space until Android drops them (D-011):
     * abandoned at startup by [LeftoverSessions]' rule, each logged with its size.
     */
    private suspend fun abandonLeftoverSessions() {
        val installer = context.packageManager.packageInstaller
        val sessions = runCatching { installer.mySessions }.onFailure { UpdateLog.w("Couldn't list install sessions", it) }.getOrNull() ?: return
        val last = store.current().committed
        val ids = LeftoverSessions.toAbandon(sessions.map { SessionSummary(it.sessionId, it.isCommitted) }, last, System.currentTimeMillis(), ownSessions)
        for (s in sessions.filter { it.sessionId in ids }) {
            val what = "install session ${s.sessionId} (${if (s.isCommitted) "committed" else "never committed"}, ${formatBytes(s.size.coerceAtLeast(0))})"
            runCatching { installer.abandonSession(s.sessionId) }
                .onSuccess { UpdateLog.i("Abandoned leftover $what") }
                .onFailure { UpdateLog.w("Couldn't abandon $what", it) }
        }
        // The record outlives its session once the install finished or was abandoned.
        if (last != null && sessions.none { it.sessionId == last.id && it.sessionId !in ids }) store.update { it.copy(committed = null) }
    }

    /** Writes the new APK into a PackageInstaller session and checks its SHA-256. Returns the session id. */
    private suspend fun stage(rel: UpdateRelease, way: Way): Int = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(rel.size)
        }
        val id = installer.createSession(params).also { ownSessions += it }
        val session = installer.openSession(id)
        try {
            session.openWrite("base.apk", 0, rel.size).use { out ->
                write(rel, way, out)
                session.fsync(out)
            }
            id
        } catch (e: Throwable) {
            runCatching { session.abandon() }
            throw e
        } finally {
            session.close()
        }
    }

    /** The staged APK for a silent install (D-014), in the app's cache; deleted after the install. */
    private val silentFile get() = java.io.File(context.cacheDir, "softfog-update.apk")

    /** The update patch while it is downloaded and applied. */
    private val patchFile get() = java.io.File(context.cacheDir, "softfog-update.apkpatch")

    /** Writes the new APK into [silentFile] and checks its SHA-256. */
    private suspend fun stageFile(rel: UpdateRelease, way: Way): java.io.File = withContext(Dispatchers.IO) {
        val f = silentFile
        try {
            java.io.FileOutputStream(f).use { out ->
                write(rel, way, out)
                out.fd.sync()
            }
            f
        } catch (e: Throwable) {
            f.delete()
            throw e
        }
    }

    /** Copies an already verified [file] into a PackageInstaller session, checking it again. */
    private suspend fun stageFromFile(file: java.io.File, rel: UpdateRelease): Int = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(rel.size)
        }
        val id = installer.createSession(params).also { ownSessions += it }
        installer.openSession(id).use { session ->
            try {
                val md = MessageDigest.getInstance("SHA-256")
                session.openWrite("base.apk", 0, rel.size).use { out ->
                    file.inputStream().use { input ->
                        val buf = ByteArray(BUFFER)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n); md.update(buf, 0, n)
                        }
                    }
                    if (md.digest().joinToString("") { "%02x".format(it) } != rel.sha256) throw UpdateException("checksum differs from GitHub's")
                    session.fsync(out)
                }
            } catch (e: Throwable) {
                runCatching { session.abandon() }
                throw e
            }
        }
        id
    }

    /**
     * Installs [file] through Shizuku (D-014). Returns true when the update is over (installed, or
     * failed with Android's reason, already shown); false when Shizuku couldn't be reached.
     */
    private suspend fun installSilently(file: java.io.File, way: Way, rel: UpdateRelease): Boolean {
        UpdatedReceiver.markPending(context, fetched = way.fetch, apkSize = rel.size)
        _state.value = UpdateState.InstallingSilently
        // The new version opens again by itself when the app was on screen (D-013's rule).
        val reopen = if (SoftFog.onScreen) SoftFog.launchIntent(context)?.component else null
        UpdateLog.i("Installing silently through Shizuku" + if (reopen != null) "; it reopens the app afterwards" else "")
        val answer = try {
            silentInstaller.install(context, file, context.packageName, reopen)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _silentProblem.value = (e as? ShizukuUnreachable)?.message ?: "Shizuku couldn't be reached (${e.message ?: e.javaClass.simpleName})"
            UpdateLog.w("${_silentProblem.value}; using Android's installer", e)
            UpdatedReceiver.clearPending(context)
            return false
        }
        UpdateLog.i("Shizuku install answered: $answer")
        // Success normally never arrives: Android stops this process while it replaces the app.
        if (answer.startsWith("Success")) _state.value = UpdateState.Idle
        else abandoned("Android couldn't install the update: $answer. Nothing was changed.")
        return true
    }

    /** The download's progress: [fetched] of [total] network bytes, shown a few times a second. */
    private inner class Progress(private val rel: UpdateRelease, private val total: Long) {
        var fetched = 0L
        private val meter = SpeedMeter()
        private var lastUi = 0L

        fun show(note: String, force: Boolean = false) {
            val t = System.nanoTime()
            if (!force && t - lastUi < UI_INTERVAL_NS) return
            lastUi = t
            val speed = meter.sample(fetched)
            _state.value = UpdateState.Downloading(fetched, total, speed, if (speed > 0) roundedEta((total - fetched) / speed) else null, note, rel.size)
        }
    }

    /** Fills [out] with the new APK, made the given [way]; checks its size and SHA-256. */
    private suspend fun write(rel: UpdateRelease, way: Way, out: java.io.OutputStream) = withContext(Dispatchers.IO) {
        val md = MessageDigest.getInstance("SHA-256")
        val progress = Progress(rel, way.fetch)
        var written = 0L
        val checked = object : java.io.OutputStream() {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) {
                out.write(b, off, len); md.update(b, off, len)
                written += len
            }
        }
        when (way) {
            is Way.Patch -> writePatched(way, checked, progress)
            is Way.Ranges -> writeRanges(rel, way, checked, progress)
        }
        if (written != rel.size) throw UpdateException("wrote $written of ${rel.size} bytes")
        if (hex(md) != rel.sha256) throw UpdateException("checksum differs from GitHub's")
    }

    /** Copied ranges from the installed APK plus fetched ones. */
    private suspend fun writeRanges(rel: UpdateRelease, way: Way.Ranges, out: java.io.OutputStream, progress: Progress) {
        RandomAccessFile(apk.file, "r").use { seed ->
            val buf = ByteArray(BUFFER)
            for (seg in way.segments) {
                if (seg.kind == SegmentKind.Copy) {
                    seed.seek(seg.seedOff)
                    var left = seg.length
                    while (left > 0) {
                        currentCoroutineContext().ensureActive()
                        val n = seed.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                        if (n < 0) throw UpdateException("The installed APK ended early")
                        out.write(buf, 0, n)
                        left -= n
                    }
                } else fetch(rel.url, seg.start, seg.end, out) { n -> progress.fetched += n; progress.show(way.note) }
            }
        }
        progress.show(way.note, force = true)
    }

    /** The patch, downloaded and checked first, applied to the installed APK. */
    private suspend fun writePatched(way: Way.Patch, out: java.io.OutputStream, progress: Progress) {
        val file = patchFile
        try {
            val md = MessageDigest.getInstance("SHA-256")
            java.io.FileOutputStream(file).use { f ->
                fetch(way.patch.url, 0, way.patch.size, java.security.DigestOutputStream(f, md)) { n -> progress.fetched += n; progress.show(way.note) }
            }
            if (hex(md) != way.patch.sha256) throw UpdateException("the patch's checksum differs from GitHub's")
            val note = "Rebuilding the APK from the installed one"
            progress.show(note, force = true)
            val ctx = currentCoroutineContext()
            val started = System.nanoTime()
            ApkPatch.apply(file, apk.file, out) { ctx.ensureActive() }
            UpdateLog.i("Rebuilt the APK from the patch in ${(System.nanoTime() - started) / 1_000_000} ms")
        } catch (e: PatchException) {
            throw UpdateException(e.message ?: "the patch doesn't apply", e)
        } finally {
            file.delete()
        }
    }

    /** Bytes [start, end) of [url] into [out], continuing after a dropped connection up to [TRIES] times. */
    private suspend fun fetch(url: String, start: Long, end: Long, out: java.io.OutputStream, onBytes: (Int) -> Unit) {
        var pos = start
        var attempts = 0
        while (pos < end) {
            try {
                http.range(url, pos, end) { bytes, n ->
                    out.write(bytes, 0, n)
                    pos += n
                    onBytes(n)
                }
            } catch (e: IOException) {
                if (++attempts >= TRIES) throw NetworkException("Network failure at byte $pos: ${e.message}", e)
                delay(2_000L * attempts)
            }
        }
    }

    private fun hex(md: MessageDigest) = md.digest().joinToString("") { "%02x".format(it) }

    /**
     * Commits the session. With the app on screen, Android's answer goes to [InstallResultActivity],
     * which may reopen the new version after a success (D-013); otherwise to the receiver, so a
     * refused background start can't swallow a failure or the confirmation.
     */
    private fun commit(sessionId: Int) {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val pi = if (SoftFog.onScreen) {
            val intent = Intent(context, InstallResultActivity::class.java).setPackage(context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            val options = if (Build.VERSION.SDK_INT >= 34) {
                // Lets Android's own send of this PendingIntent start the activity on Android 14+ (UNVERIFIED there).
                ActivityOptions.makeBasic().setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
            } else null
            UpdateLog.i("Committing with the result to an activity (the app is on screen)")
            PendingIntent.getActivity(context, sessionId, intent, flags, options)
        } else {
            UpdateLog.i("Committing with the result to a receiver (the app isn't on screen)")
            PendingIntent.getBroadcast(context, sessionId, Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName), flags)
        }
        context.packageManager.packageInstaller.openSession(sessionId).use { it.commit(pi.intentSender) }
    }

    /** Whether the app can reopen itself after an update here, and what happened last time (D-013). */
    fun reopenSupport(): ReopenSupport =
        ReopenSupport(Reopen.overlayAvailable(context), Reopen.overlayGranted(context), Reopen.last(context))

    /** Android's Display over other apps page for this app, which lets the new version reopen itself. */
    fun overlaySettingsIntent(): Intent = Reopen.overlaySettings(context)

    /** Called by [InstallResultReceiver] when Android reports the install failed or was declined. */
    internal fun installFailed(message: String) {
        UpdateLog.i("Installer reported a failure: $message")
        abandoned(message)
    }

    /** Small reads (zip structure) of the release asset; blocking, called on the IO dispatcher. */
    private inner class RemoteSource(private val rel: UpdateRelease) : ByteSource {
        override val size get() = rel.size
        override fun read(start: Long, length: Int): ByteArray = http.rangeBytes(rel.url, start, length)
    }

    private class FileSource(private val f: RandomAccessFile) : ByteSource {
        override val size get() = f.length()
        override fun read(start: Long, length: Int): ByteArray {
            val b = ByteArray(length)
            f.seek(start); f.readFully(b)
            return b
        }
    }

    /** For sentences the user reads: local time. */
    private fun stamp(ms: Long) = LocalTime.dateTime(ms)

    private companion object {
        const val BUFFER = 64 * 1024
        const val MARGIN = 32L * 1024 * 1024
        const val BUSY_TIMEOUT_MS = 30_000L
        const val TRIES = 5
        const val UI_INTERVAL_NS = 250_000_000L
    }
}
