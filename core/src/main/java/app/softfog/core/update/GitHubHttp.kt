package app.softfog.core.update

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** GitHub's answer to the release list, with the rate-limit headers the limiter reads. */
class ListAnswer(val code: Int, val body: String?, val etag: String?, val remaining: Int?, val resetAtSec: Long?)

/**
 * The updater's HTTP, on the platform's HttpURLConnection (D-002): one unauthenticated API request
 * for the release list, and range requests for the APK. Redirects are followed by hand so the
 * Range header goes along to the release CDN. All calls block; run them on the IO dispatcher.
 */
class GitHubHttp(private val userAgent: String) {

    fun releases(repo: String, etag: String?): ListAnswer {
        val c = open("https://api.github.com/repos/$repo/releases?per_page=30")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        etag?.let { c.setRequestProperty("If-None-Match", it) }
        try {
            val code = c.responseCode
            val body = if (code == 200) c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } else null
            return ListAnswer(
                code, body, c.getHeaderField("ETag"),
                c.getHeaderField("X-RateLimit-Remaining")?.toIntOrNull(),
                c.getHeaderField("X-RateLimit-Reset")?.toLongOrNull(),
            )
        } finally {
            c.disconnect()
        }
    }

    /** Exactly [length] bytes from [start] of [url]; for the zip structure of a release asset. */
    fun rangeBytes(url: String, start: Long, length: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(length)
        rangeBlocking(url, start, start + length) { b, n -> out.write(b, 0, n) }
        return out.toByteArray().also { if (it.size != length) throw UpdateException("Short range answer") }
    }

    /** Streams bytes [start, end) with ONE Range header; [sink] gets each chunk. Cancellable between chunks. */
    suspend fun range(url: String, start: Long, end: Long, sink: (ByteArray, Int) -> Unit) {
        val ctx = currentCoroutineContext()
        rangeBlocking(url, start, end) { b, n -> ctx.ensureActive(); sink(b, n) }
    }

    private fun rangeBlocking(url: String, start: Long, end: Long, sink: (ByteArray, Int) -> Unit) {
        val c = openFollowing(url) { it.setRequestProperty("Range", "bytes=$start-${end - 1}") }
        try {
            if (c.responseCode != 206) throw UpdateException("Server answered HTTP ${c.responseCode} to a range request")
            val cr = c.getHeaderField("Content-Range")
            if (cr?.startsWith("bytes $start-") != true) throw UpdateException("Unexpected Content-Range $cr")
            c.inputStream.use { input ->
                val buf = ByteArray(BUFFER)
                var got = 0L
                while (got < end - start) {
                    val n = input.read(buf, 0, minOf(buf.size.toLong(), end - start - got).toInt())
                    if (n < 0) throw IOException("short read")
                    sink(buf, n); got += n
                }
            }
        } finally {
            c.disconnect()
        }
    }

    /** Opens [url], following up to 5 redirects by hand and applying [setup] to every hop. */
    private fun openFollowing(url: String, setup: (HttpURLConnection) -> Unit): HttpURLConnection {
        var target = url
        repeat(MAX_REDIRECTS + 1) {
            val c = open(target)
            setup(c)
            val code = c.responseCode
            if (code !in REDIRECTS) return c
            val location = c.getHeaderField("Location") ?: run { c.disconnect(); throw UpdateException("Redirect without a location") }
            c.disconnect()
            target = URL(URL(target), location).toString()
            if (!target.startsWith("https://")) throw UpdateException("Refused a redirect away from HTTPS")
        }
        throw UpdateException("Too many redirects")
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 30_000
            useCaches = false
            setRequestProperty("User-Agent", userAgent)
        }

    private companion object {
        const val BUFFER = 64 * 1024
        const val MAX_REDIRECTS = 5
        val REDIRECTS = setOf(301, 302, 303, 307, 308)
    }
}
