package app.softfog.core.update

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import app.softfog.core.ApkVariant
import app.softfog.core.AppVersion
import app.softfog.core.SoftFog
import app.softfog.core.SoftFogConfig
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowPackageInstaller
import org.robolectric.shadows.ShadowStatFs
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import java.util.concurrent.CopyOnWriteArrayList
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Keeps what the updater writes into the install session. */
@Implements(PackageInstaller.Session::class)
class RecordingSession : ShadowPackageInstaller.ShadowSession() {
    @Implementation override fun openWrite(name: String, offset: Long, length: Long): OutputStream = ByteArrayOutputStream().also { written = it }
    @Implementation override fun fsync(out: OutputStream) = Unit
    /** Android's answer comes later, or never: the tests end at the commit. */
    @Implementation override fun commit(statusReceiver: IntentSender) = Unit
    companion object { @Volatile var written: ByteArrayOutputStream? = null }
}

/**
 * The updater in a simulated Android 10, against a local server with real range requests: the
 * install session must get exactly the release's APK, by the cheapest way that works.
 */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
@Config(sdk = [29], application = Application::class, shadows = [RecordingSession::class])
class UpdaterTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val files = HashMap<String, ByteArray>()
    /** "name bytes" of each answered request. */
    private val requests = CopyOnWriteArrayList<String>()
    @Volatile private var dropAfter = Int.MAX_VALUE

    private val random = Random(5)
    private fun noise(n: Int) = ByteArray(n).also(random::nextBytes)
    private val shared = noise(300_000)
    private val code = noise(200_000)
    private val old = zip("lib.so" to shared, "classes.dex" to code)
    private val new = zip("lib.so" to shared, "classes.dex" to code.clone().also { c -> for (i in c.indices step 1000) c[i]++ }, "new.txt" to noise(500))

    @Before fun setUp() {
        server.createContext("/") { x ->
            val name = x.requestURI.path.removePrefix("/")
            val body = files[name]
            if (body == null) { x.sendResponseHeaders(404, -1); x.close(); return@createContext }
            val (a, b) = Regex("bytes=(\\d+)-(\\d+)").matchEntire(x.requestHeaders.getFirst("Range"))!!.destructured.let { (a, b) -> a.toInt() to b.toInt() + 1 }
            requests += "$name ${b - a}"
            x.responseHeaders.add("Content-Range", "bytes $a-${b - 1}/${body.size}")
            x.sendResponseHeaders(206, (b - a).toLong())
            val n = minOf(b - a, dropAfter)
            if (n < b - a) dropAfter = Int.MAX_VALUE                   // the connection breaks once
            runCatching { x.responseBody.write(body, a, n); if (n == b - a) x.responseBody.close() }
            x.close()
        }
        server.start()
        app.applicationInfo.sourceDir = File(app.cacheDir, "base.apk").apply { writeBytes(old) }.path
        shadowOf(app.packageManager).setCanRequestPackageInstalls(true)
        ShadowStatFs.registerStats(Environment.getDataDirectory().path, 1 shl 20, 1 shl 20, 1 shl 20)
        RecordingSession.written = null
    }

    @After fun stop() = server.stop(0)

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { z ->
            for ((name, data) in entries) {
                z.putNextEntry(ZipEntry(name).apply {
                    method = ZipEntry.STORED; size = data.size.toLong(); time = 0
                    crc = CRC32().apply { update(data) }.value
                })
                z.write(data)
            }
        }
    }.toByteArray()

    /** A release patch as apkdelta makes them, with one long step. */
    private fun patch(from: ByteArray, to: ByteArray): ByteArray {
        val n = minOf(from.size, to.size)
        fun xz(b: ByteArray) = ByteArrayOutputStream().also { o -> XZOutputStream(o, LZMA2Options()).use { it.write(b) } }.toByteArray()
        fun side(b: ByteArray) = JSONObject().put("sha256", sha256(b)).put("size", b.size)
        val parts = listOf(
            "manifest.json.xz" to JSONObject().put("format", 2).put("mode", "file").put("source", side(from)).put("target", side(to)).toString().toByteArray(),
            "ctrl.xz" to ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).putLong(n.toLong()).putLong((to.size - n).toLong()).putLong(0).array(),
            "diff.xz" to ByteArray(n) { (to[it] - from[it]).toByte() },
            "extra.xz" to to.copyOfRange(n, to.size),
        )
        return ByteArrayOutputStream().also { o ->
            for ((name, raw) in parts) {
                val data = xz(raw)
                val head = ByteArray(512)
                name.toByteArray().copyInto(head)
                "%011o".format(data.size).toByteArray().copyInto(head, 124)
                o.write(head); o.write(data); o.write(ByteArray((512 - data.size % 512) % 512))
            }
            o.write(ByteArray(1024))
        }.toByteArray()
    }

    private fun url(name: String) = "http://127.0.0.1:${server.address.port}/$name"

    private fun release(patch: ByteArray?, patchSha: String? = null, from: String = sha256(old).take(16)): UpdateRelease {
        files["new.apk"] = new
        if (patch != null) files["patch"] = patch
        return UpdateRelease("dev-abc1234-run2", false, 2, "0.1.0", "new.apk", new.size.toLong(), sha256(new), url("new.apk"),
            patches = listOfNotNull(patch?.let { UpdatePatch(from, it.size.toLong(), patchSha ?: sha256(it), url("patch")) }))
    }

    /** A fresh updater, as in a new process: Core is initialised once per process and refuses a second time. */
    private fun updater(): Updater {
        for (f in listOf("_config", "_updater")) SoftFog::class.java.getDeclaredField(f).apply { isAccessible = true }.set(SoftFog, null)
        SoftFog.init(app, SoftFogConfig(
            appName = "test", icon = android.R.drawable.ic_menu_help, version = AppVersion("0.1.0", "2026-12-28", 1, ""),
            repo = "x/y", apks = listOf(ApkVariant("*.apk")),
        ))
        return SoftFog.updater
    }

    private fun install(rel: UpdateRelease, u: Updater = updater()): UpdateState {
        val notes = CopyOnWriteArrayList<String>()
        u.install(rel)
        val end = System.nanoTime() + 60_000_000_000
        while (u.state.value.let { it !is UpdateState.Failed && it != UpdateState.Installing }) {
            (u.state.value as? UpdateState.Downloading)?.note?.let { if (notes.lastOrNull() != it) notes += it }
            if (System.nanoTime() > end) fail("stuck at ${u.state.value}")
            Thread.sleep(1)
        }
        println("states: $notes, then ${u.state.value}; requests $requests")
        assertEquals("the text goes back", notes.distinct(), notes)
        assertTrue("the patch file stays in the cache", app.cacheDir.list()!!.none { "patch" in it })
        return u.state.value
    }

    /** Shizuku is ready, but its install service never answers (seen on an Android 14 phone). */
    private object SilentShizuku : SilentInstaller {
        override fun status(context: Context) = ShizukuStatus.Ready
        override suspend fun install(context: Context, apk: File, installer: String, reopen: ComponentName?): String {
            ShizukuInstall.connect(200) { }
            return "Success"
        }
    }

    @Test fun `an install service that never answers is no cancel, Android's installer takes over`() {
        val u = updater()
        u.silentInstaller = SilentShizuku
        runBlocking { u.setShizuku(true).join() }
        assertInstalled(install(release(patch(old, new)), u))
        assertEquals("Shizuku's install helper didn't start within 0 s", u.silentProblem.value)
        assertTrue("the staged APK is deleted", app.cacheDir.list()!!.none { it == "softfog-update.apk" })
    }

    @Test fun `without the install permission either, the failure says why`() {
        val u = updater()
        u.silentInstaller = SilentShizuku
        runBlocking { u.setShizuku(true).join() }
        shadowOf(app.packageManager).setCanRequestPackageInstalls(false)
        val s = install(release(patch(old, new)), u)
        assertTrue("$s", s is UpdateState.Failed && "helper didn't start" in s.message && "cancelled" !in s.message)
    }

    private fun assertInstalled(state: UpdateState) {
        assertEquals(UpdateState.Installing, state)
        assertArrayEquals(new, RecordingSession.written!!.toByteArray())
    }

    @Test fun `a patch from the installed build is all that is fetched`() {
        val p = patch(old, new)
        assertTrue("${p.size} of ${new.size}", p.size < new.size / 20)
        val rel = release(p)
        runBlocking { updater().let { u ->
            u.estimate(rel)
            while (rel.tag !in u.estimates.value) Thread.sleep(1)
            assertEquals(p.size.toLong(), u.estimates.value[rel.tag])
        } }
        assertTrue("the estimate needs no request: $requests", requests.isEmpty())
        assertInstalled(install(rel))
        assertEquals(listOf("patch ${p.size}"), requests)
    }

    @Test fun `a broken connection goes on where it stopped`() {
        val p = patch(old, new)
        dropAfter = 1000
        assertInstalled(install(release(p)))
        assertEquals(2, requests.size)
        assertTrue(requests.all { it.startsWith("patch ") })
    }

    @Test fun `without a patch for the installed build the changed files are fetched`() {
        assertInstalled(install(release(patch(old, new), from = "0123456789abcdef")))
        assertTrue(requests.none { it.startsWith("patch") })
        assertTrue("$requests", requests.sumOf { it.substringAfter(' ').toInt() } < new.size * 2 / 3)
    }

    @Test fun `a patch that doesn't check out or apply gives way to the changed files`() {
        val good = patch(old, new)
        for ((p, sha) in listOf(good to "0".repeat(64), patch(old + 1, new) to null, noise(5000) to null, patch(old, new + 1) to null)) {
            requests.clear()
            assertInstalled(install(release(p, sha)))
            assertEquals("patch ${p.size}", requests.first())
            assertTrue("$requests", requests.any { it.startsWith("new.apk") })
        }
    }

    @Test fun `a missing patch file gives way too`() {
        val rel = release(patch(old, new))
        files.remove("patch")
        assertInstalled(install(rel))
    }

    @Test fun `nothing is installed when the APK isn't the release's`() {
        val rel = release(patch(old, new))
        files["new.apk"] = new.clone().also { it[400_000]++ }
        files["patch"] = noise(files.getValue("patch").size)
        assertTrue(install(rel) is UpdateState.Failed)
    }
}
