package app.softfog.core.update

import org.json.JSONArray
import org.json.JSONObject

/** Everything the updater remembers; saved as one JSON value, so it changes atomically. */
data class UpdateData(
    val schedule: UpdateSchedule = UpdateSchedule.OnOpen,
    val channel: UpdateChannel = UpdateChannel.Stable,
    /** The hidden Developer options section is shown (unlocked by tapping the version line). */
    val devOptions: Boolean = false,
    /** Install updates silently through Shizuku when it is running and allowed (D-014); off by default. */
    val shizuku: Boolean = false,
    val limits: LimitState = LimitState(),
    /** ETag of the last release list, so the next request can be answered with 304. */
    val etag: String? = null,
    /** Installable releases from the last list, both channels; the channel filter is applied when read. */
    val releases: List<UpdateRelease> = emptyList(),
    /** One sentence about the last check. */
    val lastResult: String? = null,
    /** The installed APK's SHA-256, keyed by its path, size and modification time. */
    val installedDigestKey: String? = null,
    val installedDigest: String? = null,
    /** An update that stopped for the install permission, to continue once it is on (D-011). */
    val permissionWait: PermissionWait? = null,
    /** The install session last committed, until it ends (D-011). */
    val committed: CommittedSession? = null,
) {
    fun toJson(): String = JSONObject().apply {
        put("v", 1)
        put("schedule", schedule.name)
        put("channel", channel.name)
        put("devOptions", devOptions)
        put("shizuku", shizuku)
        put("limits", JSONObject().apply {
            put("lastCheckAt", limits.lastCheckAt)
            put("lastSilentAt", limits.lastSilentAt)
            put("silentAts", JSONArray(limits.silentAts))
            limits.remaining?.let { put("remaining", it) }
            limits.resetAtSec?.let { put("resetAtSec", it) }
        })
        etag?.let { put("etag", it) }
        put("releases", JSONArray().apply {
            releases.forEach { r ->
                put(JSONObject().apply {
                    put("tag", r.tag); put("stable", r.stable); put("run", r.run)
                    r.version?.let { put("version", it) }
                    put("name", r.name); put("size", r.size); put("sha256", r.sha256); put("url", r.url)
                    r.notes?.let { put("notes", it) }
                    if (r.patches.isNotEmpty()) put("patches", JSONArray().apply {
                        r.patches.forEach { p -> put(JSONObject().apply { put("from", p.from); put("size", p.size); put("sha256", p.sha256); put("url", p.url) }) }
                    })
                })
            }
        })
        lastResult?.let { put("lastResult", it) }
        installedDigestKey?.let { put("installedDigestKey", it) }
        installedDigest?.let { put("installedDigest", it) }
        committed?.let { put("committed", JSONObject().apply { put("id", it.id); put("atUtcMs", it.atUtcMs) }) }
        permissionWait?.let { put("permissionWait", JSONObject().apply { put("tag", it.tag); put("sinceUtcMs", it.sinceUtcMs) }) }
    }.toString()

    companion object {
        /** Reads a saved value; anything unreadable gives the defaults rather than a crash. */
        fun fromJson(text: String?): UpdateData {
            if (text.isNullOrEmpty()) return UpdateData()
            return runCatching {
                val o = JSONObject(text)
                val l = o.optJSONObject("limits") ?: JSONObject()
                val ats = l.optJSONArray("silentAts") ?: JSONArray()
                val rels = o.optJSONArray("releases") ?: JSONArray()
                UpdateData(
                    schedule = UpdateSchedule.of(o.optString("schedule")),
                    channel = UpdateChannel.of(o.optString("channel")),
                    devOptions = o.optBoolean("devOptions", false),
                    shizuku = o.optBoolean("shizuku", false),
                    limits = LimitState(
                        lastCheckAt = l.optLong("lastCheckAt"),
                        lastSilentAt = l.optLong("lastSilentAt"),
                        silentAts = (0 until ats.length()).map { ats.getLong(it) },
                        remaining = if (l.has("remaining")) l.getInt("remaining") else null,
                        resetAtSec = if (l.has("resetAtSec")) l.getLong("resetAtSec") else null,
                    ),
                    etag = o.optStringOrNull("etag"),
                    releases = (0 until rels.length()).map { i ->
                        val r = rels.getJSONObject(i)
                        UpdateRelease(
                            r.getString("tag"), r.getBoolean("stable"), r.getInt("run"), r.optStringOrNull("version"),
                            r.getString("name"), r.getLong("size"), r.getString("sha256"), r.getString("url"),
                            r.optStringOrNull("notes"), patches(r.optJSONArray("patches")),
                        )
                    },
                    lastResult = o.optStringOrNull("lastResult"),
                    installedDigestKey = o.optStringOrNull("installedDigestKey"),
                    installedDigest = o.optStringOrNull("installedDigest"),
                    committed = o.optJSONObject("committed")?.let { CommittedSession(it.getInt("id"), it.getLong("atUtcMs")) },
                    permissionWait = o.optJSONObject("permissionWait")?.let { PermissionWait(it.getString("tag"), it.getLong("sinceUtcMs")) },
                )
            }.getOrDefault(UpdateData())
        }

        private fun patches(a: JSONArray?): List<UpdatePatch> = (0 until (a?.length() ?: 0)).map { i ->
            a!!.getJSONObject(i).let { UpdatePatch(it.getString("from"), it.getLong("size"), it.getString("sha256"), it.getString("url")) }
        }

        private fun JSONObject.optStringOrNull(key: String): String? = if (has(key) && !isNull(key)) getString(key) else null
    }
}
