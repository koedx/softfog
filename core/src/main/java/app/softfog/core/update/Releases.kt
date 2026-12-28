package app.softfog.core.update

import app.softfog.core.ApkVariant
import app.softfog.core.changelog.ReleaseNotes
import org.json.JSONArray

/** The part of GitHub's release answer the updater reads. */
data class GhRelease(val tag: String, val draft: Boolean, val prerelease: Boolean, val assets: List<GhAsset>, val body: String? = null)
data class GhAsset(val name: String, val size: Long, val digest: String?, val url: String)

/** The installed build, as the ordering rules need it. [sha256] is computed only when a rule needs it. */
class InstalledBuild(val version: String, val run: Int, sha256: () -> String?) {
    val sha256: String? by lazy(sha256)
}

/**
 * Finds the release to offer (spec 02-updates.md, D-003). One order for both channels: version
 * first, then a stable release above dev builds of the same version, then run number. Nothing older
 * than the installed build is ever offered.
 */
object Releases {
    private val DEV_TAG = Regex("^dev-[0-9a-f]+-run(\\d+)$")
    private val STABLE_TAG = Regex("^v(\\d+\\.\\d+\\.\\d+)$")
    private val PATCH_SOURCE = Regex("^[0-9a-f]{16}$")
    private val DIGEST = Regex("^sha256:([0-9a-f]{64})$")

    fun parse(body: String): List<GhRelease> {
        val arr = JSONArray(body)
        return (0 until arr.length()).map { i ->
            val r = arr.getJSONObject(i)
            val assets = r.optJSONArray("assets") ?: JSONArray()
            GhRelease(
                tag = r.getString("tag_name"),
                draft = r.optBoolean("draft", false),
                prerelease = r.optBoolean("prerelease", false),
                assets = (0 until assets.length()).map { j ->
                    val a = assets.getJSONObject(j)
                    GhAsset(a.getString("name"), a.getLong("size"), a.optString("digest").takeIf { it.isNotEmpty() && it != "null" }, a.getString("browser_download_url"))
                },
                body = if (r.isNull("body")) null else r.optString("body").takeIf { it.isNotBlank() },
            )
        }
    }

    /** Index of the variant that fits the installed APK's native ABIs (empty set: no native code). */
    fun chooseVariant(variants: List<ApkVariant>, installedAbis: Set<String>): Int {
        val exact = variants.indexOfFirst { it.abis != null && it.abis == installedAbis }
        if (exact >= 0) return exact
        val any = variants.indexOfFirst { it.abis == null }
        return if (any >= 0) any else 0
    }

    /** True when [name] is variant [index]'s file: its glob matches and no earlier, more specific one does. */
    fun assetMatches(name: String, variants: List<ApkVariant>, index: Int): Boolean =
        globRegex(variants[index].glob).matches(name) && (0 until index).none { globRegex(variants[it].glob).matches(name) }

    fun globRegex(glob: String): Regex =
        Regex(glob.split('*').joinToString("[^/]*") { Regex.escape(it) })

    /** "0.0.9" from "amvc-0.0.9-abc1234-armeabi-v7a.apk" with the glob "amvc-*-armeabi-v7a.apk". */
    fun versionFromAsset(name: String, glob: String): String? {
        val prefix = glob.substringBefore('*')
        return Regex("^" + Regex.escape(prefix) + "(\\d+\\.\\d+\\.\\d+)(?:[-.]|$)").find(name)?.groupValues?.get(1)
    }

    /** Every installable release in a `releases` answer, for both channels. */
    fun candidates(releases: List<GhRelease>, variants: List<ApkVariant>, index: Int): List<UpdateRelease> =
        releases.asSequence().filter { !it.draft }.mapNotNull { r ->
            val stableVersion = STABLE_TAG.matchEntire(r.tag)?.groupValues?.get(1)?.takeIf { !r.prerelease }
            val run = DEV_TAG.matchEntire(r.tag)?.groupValues?.get(1)?.toIntOrNull()
            if (stableVersion == null && run == null) return@mapNotNull null
            val asset = r.assets.singleOrNull { assetMatches(it.name, variants, index) } ?: return@mapNotNull null
            val sha = DIGEST.matchEntire(asset.digest ?: "")?.groupValues?.get(1) ?: return@mapNotNull null
            UpdateRelease(
                tag = r.tag,
                stable = stableVersion != null,
                run = run ?: 0,
                version = stableVersion ?: versionFromAsset(asset.name, variants[index].glob),
                name = asset.name, size = asset.size, sha256 = sha, url = asset.url,
                notes = r.body?.let(::capNotes)?.takeIf { it.isNotEmpty() },
                patches = patches(r.assets, asset.name),
            )
        }.toList()

    /** The patches to [apkName] among a release's files: `<name without .apk>.from-<16 hex digits>.apkpatch`. */
    private fun patches(assets: List<GhAsset>, apkName: String): List<UpdatePatch> {
        val prefix = apkName.removeSuffix(".apk") + ".from-"
        return assets.mapNotNull { a ->
            val from = a.name.takeIf { it.startsWith(prefix) && it.endsWith(PATCH_SUFFIX) }
                ?.removePrefix(prefix)?.removeSuffix(PATCH_SUFFIX)?.takeIf(PATCH_SOURCE::matches) ?: return@mapNotNull null
            val sha = DIGEST.matchEntire(a.digest ?: "")?.groupValues?.get(1) ?: return@mapNotNull null
            UpdatePatch(from, a.size, sha, a.url)
        }
    }

    private const val PATCH_SUFFIX = ".apkpatch"

    /** Longest release notes kept, in characters; longer ones are cut at a line end. */
    const val MAX_NOTES = 6000

    fun capNotes(body: String): String {
        // The release page's footer after the end marker is never shown in the app.
        val text = body.replace("\r\n", "\n").substringBefore(ReleaseNotes.END_MARKER).trim()
        if (text.length <= MAX_NOTES) return text
        val cut = text.lastIndexOf('\n', MAX_NOTES).takeIf { it > MAX_NOTES / 2 } ?: MAX_NOTES
        return text.take(cut).trimEnd() + "\n\n…"
    }

    /** Release order: version, then stable above dev, then run number. Releases without a version sort lowest. */
    val ORDER: Comparator<UpdateRelease> = Comparator { a, b ->
        val v = compareVersions(a.version ?: "0", b.version ?: "0")
        when {
            v != 0 -> v
            a.stable != b.stable -> if (a.stable) 1 else -1
            else -> a.run.compareTo(b.run)
        }
    }

    fun inChannel(all: List<UpdateRelease>, channel: UpdateChannel) =
        if (channel == UpdateChannel.Stable) all.filter { it.stable } else all

    /** The newest release in [channel], newer or not; for "you're up to date" lines. */
    fun newest(all: List<UpdateRelease>, channel: UpdateChannel): UpdateRelease? = inChannel(all, channel).maxWithOrNull(ORDER)

    /** The release to offer in [channel], or null when the installed build is as new as any. */
    fun pick(all: List<UpdateRelease>, channel: UpdateChannel, installed: InstalledBuild): UpdateRelease? {
        val installedIsStable = { all.any { it.stable && it.version == installed.version && it.sha256 == installed.sha256 } }
        return inChannel(all, channel).filter { isNewer(it, installed, installedIsStable) }.maxWithOrNull(ORDER)
    }

    /**
     * Every release in [channel] newer than the installed build, up to and including [offered],
     * newest first: the notes the user hasn't seen yet (spec 04-changelog.md).
     */
    fun newerUpTo(all: List<UpdateRelease>, channel: UpdateChannel, installed: InstalledBuild, offered: UpdateRelease): List<UpdateRelease> {
        val installedIsStable = { all.any { it.stable && it.version == installed.version && it.sha256 == installed.sha256 } }
        return inChannel(all, channel)
            .filter { isNewer(it, installed, installedIsStable) && ORDER.compare(it, offered) <= 0 }
            .sortedWith(ORDER.reversed())
    }

    /** [all] with notes and patches kept only on releases newer than the installed build (either channel), to keep saved state small. */
    fun trimSeen(all: List<UpdateRelease>, installed: InstalledBuild): List<UpdateRelease> {
        val installedIsStable = { all.any { it.stable && it.version == installed.version && it.sha256 == installed.sha256 } }
        return all.map { r ->
            if ((r.notes == null && r.patches.isEmpty()) || isNewer(r, installed, installedIsStable)) r
            else r.copy(notes = null, patches = emptyList())
        }
    }

    fun isNewer(rel: UpdateRelease, installed: InstalledBuild, installedIsStable: () -> Boolean): Boolean {
        val version = rel.version
            // A dev build whose asset name lacks a version can still be ordered by run number.
            ?: return !rel.stable && installed.run > 0 && rel.run > installed.run
        val c = compareVersions(version, installed.version)
        if (c != 0) return c > 0
        // Same version. A stable release is newer than the dev builds before it (the version is
        // bumped right after a stable release), unless it is the very build installed.
        if (rel.stable) return installed.sha256.let { it != null && it != rel.sha256 }
        // A dev build of the same version: by run number, and never above the stable release itself.
        return installed.run > 0 && rel.run > installed.run && !installedIsStable()
    }

    fun compareVersions(a: String, b: String): Int {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d
        }
        return 0
    }
}
