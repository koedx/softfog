package app.softfog.core.update

import org.json.JSONException
import org.json.JSONObject
import org.tukaani.xz.XZInputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile

/** The patch is damaged or doesn't fit the installed APK; the update goes on without it. */
class PatchException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * apkdelta's update patches, format 2, mode "file" (koedx/apkdelta docs/design.md, Release patches;
 * its bspatch.py is the reference): a tar of `manifest.json.xz` and the three streams of
 * one bsdiff over the whole APK. `ctrl` holds steps of three numbers: add that many bytes of `diff`
 * to the old file's, copy that many bytes of `extra`, then move in the old file.
 *
 * Reads the old APK in place and needs about 15 MB of memory for any size.
 */
object ApkPatch {
    const val FORMAT = 2
    private const val MODE = "file"
    private const val TAR_BLOCK = 512
    private const val MAX_MANIFEST = 1 shl 20
    /** xz memory limit per stream, KiB; the maker uses a 4 MiB dictionary. */
    private const val XZ_LIMIT_KIB = 64 * 1024
    private const val BUFFER = 64 * 1024
    private val STREAMS = listOf("ctrl", "diff", "extra")

    data class Manifest(val sourceSha256: String, val sourceSize: Long, val targetSha256: String, val targetSize: Long)

    /** The checked manifest of [patch]. */
    fun manifest(patch: File): Manifest = reading { RandomAccessFile(patch, "r").use { manifest(it, members(it)) } }

    /**
     * Writes the new APK to [out], made from [old] (the installed one) and [patch]. The caller
     * checks the result's SHA-256. [onWritten] gets the bytes written so far, and may throw to
     * cancel. An [IOException] of [out] passes through; anything wrong with the patch or the old
     * file is a [PatchException].
     */
    fun apply(patch: File, old: File, out: OutputStream, onWritten: (Long) -> Unit = {}): Manifest =
        reading { RandomAccessFile(patch, "r") }.use { p ->
            reading { RandomAccessFile(old, "r") }.use { o -> Applier(p, o, out, onWritten).use { it.run() } }
        }

    private class Applier(patch: RandomAccessFile, private val old: RandomAccessFile, private val out: OutputStream, private val onWritten: (Long) -> Unit) : Closeable {
        private val open = ArrayList<Closeable>()
        private val man: Manifest
        private val streams: List<InputStream>
        private val diffBytes = ByteArray(BUFFER)
        private val bytes = ByteArray(BUFFER)
        private var done = 0L

        init {
            val m = reading { members(patch) }
            man = reading { manifest(patch, m) }
            streams = STREAMS.map { name ->
                val at = m["$name.xz"] ?: throw PatchException("the patch has no $name stream")
                reading { XZInputStream(Slice(patch, at).buffered(BUFFER), XZ_LIMIT_KIB) }.also { open += it }
            }
        }

        fun run(): Manifest {
            val (ctrl, diff, extra) = streams
            val oldSize = reading { old.length() }
            if (oldSize != man.sourceSize) throw PatchException("the installed APK has $oldSize bytes, the patch expects ${man.sourceSize}")
            val step = ByteArray(24)
            var pos = 0L
            while (done < man.targetSize) {
                full("ctrl", ctrl, step, step.size)
                val add = number(step, 0)
                val copy = number(step, 8)
                val move = number(step, 16)
                val left = man.targetSize - done
                if (add < 0 || copy < 0 || add > left || copy > left - add || (add == 0L && copy == 0L && move == 0L)) throw PatchException("bad control data")
                if (add > 0 && (pos < 0 || add > oldSize - pos)) throw PatchException("control data points outside the installed APK")
                chunks(add) { n ->
                    full("diff", diff, diffBytes, n)
                    reading { old.seek(pos); old.readFully(bytes, 0, n) }
                    for (i in 0 until n) bytes[i] = (bytes[i] + diffBytes[i]).toByte()
                    pos += n
                }
                chunks(copy) { n -> full("extra", extra, bytes, n) }
                // Only sums that stay in range are ever used: the check above comes before each read.
                pos = Math.addExact(pos, move.coerceIn(-(1L shl 40), 1L shl 40))
            }
            return man
        }

        /** Fills [bytes] through [fill] and writes it, until [length] bytes are out. */
        private inline fun chunks(length: Long, fill: (Int) -> Unit) {
            var left = length
            while (left > 0) {
                val n = minOf(left, BUFFER.toLong()).toInt()
                fill(n)
                out.write(bytes, 0, n)
                left -= n
                done += n
                onWritten(done)
            }
        }

        private fun full(name: String, from: InputStream, into: ByteArray, n: Int) = reading {
            var got = 0
            while (got < n) {
                val k = from.read(into, got, n - got)
                if (k < 0) throw PatchException("the $name stream is too short")
                got += k
            }
        }

        override fun close() = open.forEach { runCatching { it.close() } }
    }

    /** Sign and magnitude, little-endian, as bsdiff writes its numbers. */
    private fun number(b: ByteArray, at: Int): Long {
        var v = 0L
        for (i in 7 downTo 0) v = (v shl 8) or (b[at + i].toLong() and 0xff)
        return if (v < 0) -(v and Long.MAX_VALUE) else v
    }

    /** Where each file of the tar lies. */
    private fun members(f: RandomAccessFile): Map<String, LongRange> {
        val found = LinkedHashMap<String, LongRange>()
        val head = ByteArray(TAR_BLOCK)
        var at = 0L
        while (at + TAR_BLOCK <= f.length()) {
            f.seek(at)
            f.readFully(head)
            if (head[0] == 0.toByte()) break
            val name = text(head, 0, 100)
            val size = text(head, 124, 12).trim().toLongOrNull(8)
            val start = at + TAR_BLOCK
            if (size == null || size > f.length() - start) throw PatchException("unreadable patch: the entry $name is cut off")
            found[name] = start until start + size
            at = start + (size + TAR_BLOCK - 1) / TAR_BLOCK * TAR_BLOCK
        }
        return found
    }

    private fun text(b: ByteArray, at: Int, max: Int): String {
        var n = 0
        while (n < max && b[at + n] != 0.toByte()) n++
        return String(b, at, n, Charsets.ISO_8859_1)
    }

    private fun manifest(f: RandomAccessFile, members: Map<String, LongRange>): Manifest {
        val at = members["manifest.json.xz"] ?: throw PatchException("not an update patch")
        val raw = ByteArray(MAX_MANIFEST)
        var n = 0
        XZInputStream(Slice(f, at), XZ_LIMIT_KIB).use { x ->
            while (n < raw.size) n += x.read(raw, n, raw.size - n).takeIf { it >= 0 } ?: break
        }
        val o = JSONObject(String(raw, 0, n, Charsets.UTF_8))
        val format = o.optInt("format")
        val mode = o.optString("mode")
        if (format != FORMAT || mode != MODE) throw PatchException("patch format $format $mode isn't supported")
        fun side(name: String) = o.getJSONObject(name).let { s ->
            val sha = s.getString("sha256")
            val size = s.getLong("size")
            if (!SHA.matches(sha) || size < 0) throw PatchException("bad $name in the patch's manifest")
            sha to size
        }
        val (source, sourceSize) = side("source")
        val (target, targetSize) = side("target")
        return Manifest(source, sourceSize, target, targetSize)
    }

    private val SHA = Regex("[0-9a-f]{64}")

    /** Problems reading the patch or the old file, told apart from problems writing the new one. */
    private inline fun <T> reading(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw PatchException("unreadable patch: ${e.message ?: e.javaClass.simpleName}", e)
    } catch (e: JSONException) {
        throw PatchException("unreadable patch: ${e.message}", e)
    }

    /** One tar entry as a stream; several slices share the file, so each read seeks. */
    private class Slice(private val f: RandomAccessFile, range: LongRange) : InputStream() {
        private var at = range.first
        private val end = range.last + 1

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (at >= end) return -1
            f.seek(at)
            val n = f.read(b, off, minOf(len.toLong(), end - at).toInt())
            if (n > 0) at += n
            return n
        }
    }
}
