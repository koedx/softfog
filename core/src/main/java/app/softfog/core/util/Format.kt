package app.softfog.core.util

import java.util.Locale

/** "12.3 MiB": binary units, one decimal; plain bytes below 1 KiB. */
fun formatBytes(bytes: Long): String {
    val units = listOf("B", "KiB", "MiB", "GiB", "TiB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) { value /= 1024; unit++ }
    return if (unit == 0) "$bytes B" else String.format(Locale.ROOT, "%.1f %s", value, units[unit])
}

/** "45s", "12 min", "2 h 5 min". */
fun formatDuration(seconds: Long): String = when {
    seconds < 60 -> "${seconds}s"
    seconds < 3600 -> "${seconds / 60} min"
    else -> "${seconds / 3600} h ${(seconds % 3600) / 60} min"
}

/** Rounds a time-left estimate so it doesn't flicker: seconds below a minute, then 5 s, then whole minutes. */
fun roundedEta(seconds: Long): Long = when {
    seconds < 60 -> seconds
    seconds < 600 -> (seconds + 2) / 5 * 5
    else -> (seconds + 30) / 60 * 60
}
