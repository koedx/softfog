package app.softfog.core.update

import app.softfog.core.ApkVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {
    private val variants = listOf(ApkVariant("amvc-*-armeabi-v7a.apk", setOf("armeabi-v7a")), ApkVariant("amvc-*.apk"))
    private fun sha(c: Char) = c.toString().repeat(64)

    private fun asset(name: String, digest: String? = "sha256:" + sha('a')) =
        """{"name":"$name","size":100,"digest":${digest?.let { "\"$it\"" } ?: "null"},"browser_download_url":"https://x/$name"}"""

    private fun rel(tag: String, vararg assets: String, prerelease: Boolean = tag.startsWith("dev-"), draft: Boolean = false) =
        """{"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,"assets":[${assets.joinToString(",")}],"id":5}"""

    private fun pair(version: String, sha7: String, digest: Char = 'a') = arrayOf(
        asset("amvc-$version-$sha7.apk", "sha256:" + sha(digest)),
        asset("amvc-$version-$sha7-armeabi-v7a.apk", "sha256:" + sha(digest.inc())),
    )

    @Test fun `variant follows the installed ABIs`() {
        assertEquals(0, Releases.chooseVariant(variants, setOf("armeabi-v7a")))
        assertEquals(1, Releases.chooseVariant(variants, setOf("armeabi-v7a", "arm64-v8a")))
        assertEquals(1, Releases.chooseVariant(variants, emptySet()))
        assertEquals(0, Releases.chooseVariant(listOf(ApkVariant("tbdm-*.apk")), emptySet()))
    }

    @Test fun `the universal glob skips the more specific file`() {
        assertTrue(Releases.assetMatches("amvc-0.0.9-abc1234-armeabi-v7a.apk", variants, 0))
        assertFalse(Releases.assetMatches("amvc-0.0.9-abc1234-armeabi-v7a.apk", variants, 1))
        assertTrue(Releases.assetMatches("amvc-0.0.9-abc1234.apk", variants, 1))
        assertFalse(Releases.assetMatches("amvc-0.0.9-abc1234.apk", variants, 0))
        assertFalse(Releases.assetMatches("amvc-encode-check-armeabi-v7a.tar.xz", variants, 0))
    }

    @Test fun `versions come from stable tags and dev asset names`() {
        assertEquals("0.0.9", Releases.versionFromAsset("amvc-0.0.9-abc1234-armeabi-v7a.apk", "amvc-*-armeabi-v7a.apk"))
        assertEquals("0.4.3", Releases.versionFromAsset("tbdm-0.4.3-abc1234.apk", "tbdm-*.apk"))
        assertNull(Releases.versionFromAsset("amvc-dev.apk", "amvc-*.apk"))
        val body = "[" + listOf(
            rel("v0.1.0", *pair("0.1.0", "aaaaaaa"), prerelease = false),
            rel("dev-bbbbbbb-run52", *pair("0.1.1", "bbbbbbb", 'c')),
            rel("dev-ccccccc-run53", asset("amvc-0.1.1-ccccccc-armeabi-v7a.apk", null)),   // no digest: skipped
            rel("dev-ddddddd-run54", *pair("0.1.1", "ddddddd"), draft = true),              // draft: skipped
            rel("v0.2.0-beta.1", *pair("0.2.0", "eeeeeee"), prerelease = true),            // Beta is reserved: skipped
            rel("calibration", asset("calib.zip")),
        ).joinToString(",") + "]"
        val all = Releases.candidates(Releases.parse(body), variants, 0)
        assertEquals(listOf("v0.1.0", "dev-bbbbbbb-run52"), all.map { it.tag })
        val stable = all[0]
        assertTrue(stable.stable); assertEquals("0.1.0", stable.version); assertEquals(0, stable.run)
        assertEquals(sha('b'), stable.sha256)                    // the armeabi-v7a file's digest
        assertEquals("amvc-0.1.0-aaaaaaa-armeabi-v7a.apk", stable.name)
        val dev = all[1]
        assertFalse(dev.stable); assertEquals("0.1.1", dev.version); assertEquals(52, dev.run)
        assertEquals("v0.1.0", stable.label); assertEquals("0.1.1 · build 52", dev.label)
    }

    private fun stable(v: String, s: Char) = UpdateRelease("v$v", true, 0, v, "amvc-$v.apk", 1, sha(s), "u")
    private fun dev(v: String?, run: Int, s: Char) = UpdateRelease("dev-x-run$run", false, run, v, "amvc-$v.apk", 1, sha(s), "u")
    private fun installed(v: String, run: Int, s: Char?) = InstalledBuild(v, run) { s?.let(::sha) }

    @Test fun `the Stable channel offers only stable releases`() {
        val all = listOf(stable("0.1.0", 'a'), dev("0.1.1", 60, 'b'))
        assertEquals("v0.1.0", Releases.pick(all, UpdateChannel.Stable, installed("0.0.9", 40, 'z'))?.tag)
        assertNull(Releases.pick(all, UpdateChannel.Stable, installed("0.1.1", 59, 'z')))
        assertEquals("dev-x-run60", Releases.pick(all, UpdateChannel.Dev, installed("0.1.1", 59, 'z'))?.tag)
    }

    @Test fun `a stable release is above dev builds of the same version`() {
        val all = listOf(stable("0.1.0", 'a'), dev("0.1.0", 45, 'a'), dev("0.1.0", 44, 'c'))
        // A dev build of 0.1.0 is installed: the stable release of 0.1.0 is newer, in both channels.
        assertEquals("v0.1.0", Releases.pick(all, UpdateChannel.Dev, installed("0.1.0", 44, 'c'))?.tag)
        assertEquals("v0.1.0", Releases.pick(all, UpdateChannel.Stable, installed("0.1.0", 44, 'c'))?.tag)
        // The promoted build itself is installed (same bytes): nothing to offer.
        assertNull(Releases.pick(all, UpdateChannel.Dev, installed("0.1.0", 45, 'a')))
        assertNull(Releases.pick(all, UpdateChannel.Stable, installed("0.1.0", 45, 'a')))
        assertTrue(Releases.ORDER.compare(stable("0.1.0", 'a'), dev("0.1.0", 99, 'b')) > 0)
    }

    @Test fun `nothing older is ever offered`() {
        // On a dev build of 0.1.1, switching to Stable doesn't go back to 0.1.0.
        val all = listOf(stable("0.1.0", 'a'), dev("0.1.1", 50, 'b'))
        assertNull(Releases.pick(all, UpdateChannel.Stable, installed("0.1.1", 50, 'b')))
        assertNull(Releases.pick(all, UpdateChannel.Dev, installed("0.1.1", 50, 'b')))
        // A lower version never wins, whatever its run number.
        assertNull(Releases.pick(listOf(dev("0.0.9", 99, 'c')), UpdateChannel.Dev, installed("0.1.0", 10, 'z')))
    }

    @Test fun `dev builds of the same version go by run number`() {
        val all = listOf(dev("0.1.1", 51, 'a'), dev("0.1.1", 53, 'b'), dev("0.1.1", 52, 'c'))
        assertEquals(53, Releases.pick(all, UpdateChannel.Dev, installed("0.1.1", 51, 'a'))?.run)
        assertNull(Releases.pick(all, UpdateChannel.Dev, installed("0.1.1", 53, 'b')))
    }

    @Test fun `local builds compare by version only`() {
        val all = listOf(dev("0.1.1", 53, 'b'), stable("0.1.1", 'c'), stable("0.1.2", 'd'))
        assertEquals("v0.1.2", Releases.pick(all, UpdateChannel.Dev, installed("0.1.1", 0, 'z'))?.tag)
        assertEquals("v0.1.1", Releases.pick(all.take(2), UpdateChannel.Dev, installed("0.1.1", 0, 'z'))?.tag)
        assertNull(Releases.pick(listOf(dev("0.1.1", 53, 'b')), UpdateChannel.Dev, installed("0.1.1", 0, 'z')))
    }

    @Test fun `the installed APK is hashed only when a rule needs it`() {
        var hashed = 0
        val inst = InstalledBuild("0.1.0", 40) { hashed++; sha('z') }
        Releases.pick(listOf(dev("0.1.1", 50, 'b'), stable("0.0.9", 'a')), UpdateChannel.Dev, inst)
        assertEquals(0, hashed)
        Releases.pick(listOf(stable("0.1.0", 'a')), UpdateChannel.Stable, inst)
        assertEquals(1, hashed)
    }

    @Test fun `an unreadable installed APK never offers the same version`() {
        assertNull(Releases.pick(listOf(stable("0.1.0", 'a')), UpdateChannel.Stable, installed("0.1.0", 40, null)))
    }

    @Test fun `a dev build without a version is ordered by run number`() {
        assertTrue(Releases.isNewer(dev(null, 41, 'a'), installed("0.1.0", 40, 'z')) { false })
        assertFalse(Releases.isNewer(dev(null, 41, 'a'), installed("0.1.0", 0, 'z')) { false })
    }

    @Test fun `version comparison is numeric`() {
        assertTrue(Releases.compareVersions("0.10.0", "0.9.9") > 0)
        assertEquals(0, Releases.compareVersions("1.0", "1.0.0"))
    }
}
