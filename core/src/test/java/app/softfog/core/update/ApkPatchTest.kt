package app.softfog.core.update

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest

/**
 * The sample patches of koedx/apkdelta (tests/samples/, made by its make_samples.py), which apd runs
 * too: both must agree on every one. CI compares this copy with apkdelta's.
 */
class ApkPatchTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun sample(name: String): File = tmp.root.resolve(name).also { f ->
        if (!f.exists()) f.writeBytes(javaClass.getResourceAsStream("/apkpatch/$name")!!.readBytes())
    }

    @Test fun `every sample gives what apd gives`() {
        val samples = JSONArray(sample("samples.json").readText())
        assertTrue(samples.length() >= 9)
        for (i in 0 until samples.length()) {
            val s = samples.getJSONObject(i)
            val what = "${s.getString("patch")}: ${s.getString("note")}"
            val out = ByteArrayOutputStream()
            val apply = { ApkPatch.apply(sample(s.getString("patch")), sample("old.bin"), out) }
            if (s.getBoolean("ok")) {
                val target = s.getJSONObject("target")
                val man = apply()
                assertEquals(what, target.getString("sha256"), sha256(out.toByteArray()))
                assertEquals(what, target.getString("sha256"), man.targetSha256)
                assertEquals(what, target.getLong("size"), out.size().toLong())
            } else assertThrows(what, PatchException::class.java) { apply() }
        }
    }

    @Test fun `progress counts up, and a problem writing isn't the patch's fault`() {
        val seen = ArrayList<Long>()
        val size = ApkPatch.apply(sample("good.apkpatch"), sample("old.bin"), OutputStream.nullOutputStream(), seen::add).targetSize
        assertEquals(seen.sorted(), seen)
        assertEquals(size, seen.last())
        val full = object : OutputStream() { override fun write(b: Int) = throw IOException("disk full") }
        assertThrows(IOException::class.java) { ApkPatch.apply(sample("good.apkpatch"), sample("old.bin"), full) }
    }

    @Test fun `something else than a patch is refused`() {
        for (bytes in listOf(ByteArray(0), ByteArray(3), ByteArray(4096), ByteArray(4096) { 65 })) {
            val f = tmp.newFile().apply { writeBytes(bytes) }
            assertThrows(PatchException::class.java) { ApkPatch.manifest(f) }
        }
    }
}

internal fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
