package app.softfog.core.update

/** Which releases the updater offers (spec 02-updates.md, D-003). Beta is reserved. */
enum class UpdateChannel(val label: String) {
    /** Normal GitHub releases tagged vX.Y.Z: the default for everyone. */
    Stable("Stable"),
    /** CI's dev-<sha7>-run<N> pre-releases, plus stable releases. Chosen in Developer options. */
    Dev("Dev");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: Stable
    }
}

/** How often the app looks for updates by itself (spec 02-updates.md). */
enum class UpdateSchedule(val label: String, val minIntervalMs: Long?) {
    OnOpen("When the app opens", 0),
    Daily("Daily (when the app opens)", 24L * 3_600_000),
    Weekly("Weekly (when the app opens)", 7L * 24 * 3_600_000),
    Never("Never (manual only)", null);

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: OnOpen
    }
}

/** A release the updater can install: its APK, size and the SHA-256 GitHub reports for it. */
data class UpdateRelease(
    val tag: String,
    /** A vX.Y.Z release; false for a dev pre-release. */
    val stable: Boolean,
    /** The dev build's CI run number; 0 for stable releases (their tag doesn't carry it). */
    val run: Int,
    /** "0.0.9": from a stable tag, or from a dev asset's name; null when the name doesn't say. */
    val version: String?,
    val name: String,
    val size: Long,
    val sha256: String,
    val url: String,
    /** The release's notes from GitHub (Markdown, capped); null when it has none or they were already seen. */
    val notes: String? = null,
    /** Update patches from older builds; none on a release no newer than the installed build. */
    val patches: List<UpdatePatch> = emptyList(),
) {
    /**
     * The patch from the installed APK with [installedSha256], or null: none was published for it,
     * or it would fetch more than [MAX_PATCH_PERCENT] of the whole APK.
     */
    fun patchFrom(installedSha256: String?): UpdatePatch? =
        patches.firstOrNull { installedSha256?.startsWith(it.from) == true && it.size * 100 <= size * MAX_PATCH_PERCENT }

    /** "v0.1.0" for a stable release, "0.0.9 · build 53" for a dev build. */
    val label: String get() = if (stable) "v$version" else "${version ?: "?"} · build $run"

    /** The short commit hash in a dev build's tag (dev-<sha7>-run<N>); null for stable releases. */
    val commit: String? get() = if (stable) null else Regex("^dev-([0-9a-f]+)-run\\d+$").matchEntire(tag)?.groupValues?.get(1)
}

/** apkdelta's limit for a delta that is worth taking. */
const val MAX_PATCH_PERCENT = 90L

/**
 * An update patch of apkdelta (its docs/design.md, Release patches): rebuilds the release's
 * APK from the installed one whose SHA-256 starts with [from] (16 hex digits).
 */
data class UpdatePatch(val from: String, val size: Long, val sha256: String, val url: String)

/** What the app answers when the updater asks whether it may be replaced now. */
sealed interface Readiness {
    data object Ready : Readiness
    /** Not now; [reason] is shown to the user ("A benchmark is running"). */
    data class Busy(val reason: String) : Readiness
}

/**
 * The app's say before an install (spec 01-config.md). Android stops the app while it replaces
 * it, so work in progress must be safe first. [prepareForInstall] is called before the download
 * starts and again just before the install is committed; it may suspend, for example while a job
 * reaches a checkpoint, and must be safe to call twice. [installAbandoned] undoes what it did when
 * the update fails, is cancelled or is declined.
 */
interface BusyHook {
    suspend fun prepareForInstall(): Readiness
    fun installAbandoned() {}

    companion object {
        val None: BusyHook = object : BusyHook {
            override suspend fun prepareForInstall(): Readiness = Readiness.Ready
        }
    }
}

/** What the updater is doing now. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    /** Asking the app whether it may be replaced (the busy hook may be pausing work). */
    data object Preparing : UpdateState
    /**
     * [done] of [total] counts only bytes that cross the network; copied parts of the installed APK
     * are free. [apkSize] is the whole new APK, so the saving can be shown (D-007); 0 when unknown.
     */
    data class Downloading(val done: Long, val total: Long, val bytesPerSecond: Long, val etaSeconds: Long?, val note: String, val apkSize: Long = 0) : UpdateState
    /** Committed; Android shows its own confirmation, then replaces the app. */
    data object Installing : UpdateState
    /** Handed to Shizuku (D-014): Android installs it with no confirmation, then restarts the app. */
    data object InstallingSilently : UpdateState
    data object NeedsInstallPermission : UpdateState
    data class Failed(val message: String) : UpdateState

    /** An install is under way: the app should not start long work. */
    val active: Boolean get() = this is Preparing || this is Downloading || this is Installing || this is InstallingSilently
}

/**
 * An update the user started that stopped for Android's install permission (D-011). Remembered so
 * the update card can offer to continue once the permission is on, even when Android stopped the
 * app while the user changed it. [sinceUtcMs] is when the update stopped (UTC epoch milliseconds).
 */
data class PermissionWait(val tag: String, val sinceUtcMs: Long) {
    /** Still worth offering at [nowMs]: younger than [MAX_AGE_MS] and not from the future (clock change). */
    fun fresh(nowMs: Long): Boolean = nowMs >= sinceUtcMs && nowMs - sinceUtcMs < MAX_AGE_MS

    /**
     * The release to offer a one-tap continue for, or null: the wait is [fresh], Android now allows
     * installs, and the release the user started is still the one on offer.
     */
    fun continueWith(nowMs: Long, permitted: Boolean, offered: UpdateRelease?): UpdateRelease? =
        offered?.takeIf { permitted && fresh(nowMs) && it.tag == tag }

    companion object {
        const val MAX_AGE_MS = 3_600_000L
    }
}

/** The install session this app last committed and when (UTC epoch milliseconds), for the leftover cleanup (D-011). */
data class CommittedSession(val id: Int, val atUtcMs: Long)

/** An install session as the cleanup sees it: its id and whether it was committed. */
data class SessionSummary(val id: Int, val committed: Boolean)

/**
 * Which of the app's install sessions to abandon at startup (D-011). Android 10 doesn't say when a
 * session was created, so age comes from the updater's own record of its last commit. A session
 * never committed is a leftover; a committed one is kept only while it is the recorded commit and
 * under [MAX_AGE_MS] old (its confirmation may still be answered). Sessions in [own] belong to an
 * install of this process and are never touched.
 */
object LeftoverSessions {
    const val MAX_AGE_MS = 3_600_000L

    fun toAbandon(sessions: List<SessionSummary>, last: CommittedSession?, nowMs: Long, own: Set<Int> = emptySet()): List<Int> =
        sessions.filter { s ->
            when {
                s.id in own -> false
                !s.committed -> true
                last == null || s.id != last.id -> true
                else -> nowMs < last.atUtcMs || nowMs - last.atUtcMs >= MAX_AGE_MS
            }
        }.map { it.id }
}

/** A problem with an update that the user should read (never silent). */
open class UpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The network failed after every retry: another way to download would fail too, so none is tried. */
class NetworkException(message: String, cause: Throwable? = null) : UpdateException(message, cause)

/** One way to get a release's APK, cheapest first: a patch, then copied ranges, then the whole file. */
internal sealed interface Way {
    /** Bytes it takes from the network. */
    val fetch: Long
    val note: String

    data class Patch(val patch: UpdatePatch) : Way {
        override val fetch get() = patch.size
        override val note get() = "Fetching the update patch"
    }

    data class Ranges(val segments: List<Segment>, override val note: String) : Way {
        override val fetch get() = DeltaPlanner.fetchBytes(segments)
        val copies get() = segments.any { it.kind == SegmentKind.Copy }
    }
}
