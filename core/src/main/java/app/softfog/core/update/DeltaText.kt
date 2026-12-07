package app.softfog.core.update

import app.softfog.core.util.formatBytes

/**
 * How the updater words the bandwidth a delta update saves (spec 02-updates.md, D-007): the full
 * APK size next to what actually crosses the network. A saving is only claimed when there is one.
 */
object DeltaText {
    /** Below this share of the full APK saved, the update is described as a whole download. */
    private const val MIN_SAVING_PERCENT = 5

    private fun savedPercent(full: Long, fetch: Long): Int =
        if (full <= 0) 0 else ((full - fetch).coerceAtLeast(0) * 100 / full).toInt()

    /**
     * The offer: "full APK 9.4 MiB · this update ≈ 1.3 MiB (86% less)". [fetch] null = not
     * estimated yet; a fetch close to the full size says the whole file is needed.
     */
    fun offer(full: Long, fetch: Long?): String = when {
        fetch == null -> "full APK ${formatBytes(full)}"
        savedPercent(full, fetch) < MIN_SAVING_PERCENT -> "full APK ${formatBytes(full)} (whole file needed)"
        else -> "full APK ${formatBytes(full)} · this update ≈ ${formatBytes(fetch)} (${savedPercent(full, fetch)}% less)"
    }

    /** Under the progress: "Full APK 9.4 MiB; 8.1 MiB copied from the installed version". Null when nothing is copied. */
    fun copied(full: Long, fetchTotal: Long): String? {
        if (full <= 0 || savedPercent(full, fetchTotal) < MIN_SAVING_PERCENT) return null
        return "Full APK ${formatBytes(full)}; ${formatBytes(full - fetchTotal)} copied from the installed version"
    }

    /** In the "updated" notification: "Downloaded 1.3 MiB instead of 9.4 MiB". Null without a saving. */
    fun updated(full: Long, fetched: Long): String? {
        if (full <= 0 || fetched <= 0 || savedPercent(full, fetched) < MIN_SAVING_PERCENT) return null
        return "Downloaded ${formatBytes(fetched)} instead of ${formatBytes(full)}"
    }
}
