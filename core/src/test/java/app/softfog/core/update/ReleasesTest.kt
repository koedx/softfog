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

    // ---- release notes (spec 04-changelog.md)

    private fun withBody(json: String, body: String?) =
        json.replace(",\"id\":5}", ",\"id\":5,\"body\":${body?.let { org.json.JSONObject.quote(it) } ?: "null"}}")

    @Test fun `notes come from the body, without the footer, capped`() {
        val long = "- x\n".repeat(3000)
        val body = "[" + listOf(
            withBody(rel("dev-aaaaaaa-run10", *pair("0.1.0", "aaaaaaa")), "## Highlights\n- New\n\n<!-- softfog-notes-end -->\nLicences"),
            withBody(rel("dev-bbbbbbb-run11", *pair("0.1.0", "bbbbbbb")), null),
            withBody(rel("dev-ccccccc-run12", *pair("0.1.0", "ccccccc")), long),
            withBody(rel("dev-ddddddd-run13", *pair("0.1.0", "ddddddd")), "<!-- softfog-notes-end -->\nonly footer"),
        ).joinToString(",") + "]"
        val all = Releases.candidates(Releases.parse(body), variants, 0).associateBy { it.run }
        assertEquals("## Highlights\n- New", all[10]!!.notes)
        assertNull(all[11]!!.notes)
        assertTrue(all[12]!!.notes!!.length <= Releases.MAX_NOTES + 3)
        assertTrue(all[12]!!.notes!!.endsWith("…"))
        assertNull(all[13]!!.notes)
        assertEquals("aaaaaaa", all[10]!!.commit)
    }

    private fun r(tag: String, version: String, run: Int, notes: String? = "n", digest: Char = 'a') =
        UpdateRelease(tag, tag.startsWith("v"), run, version, "x", 1, sha(digest), "https://x", notes)

    @Test fun `newer releases up to the offer, newest first, by channel`() {
        val all = listOf(
            r("v0.1.0", "0.1.0", 0, digest = 'b'),
            r("dev-a-run20", "0.1.1", 20), r("dev-b-run21", "0.1.1", 21), r("dev-c-run22", "0.1.1", 22),
            r("v0.1.1", "0.1.1", 0, digest = 'c'),
        )
        val installed = InstalledBuild("0.1.1", 20) { sha('a') }
        val offered = all.first { it.tag == "dev-b-run21" }
        assertEquals(listOf("dev-b-run21"), Releases.newerUpTo(all, UpdateChannel.Dev, installed, offered).map { it.tag })
        val top = Releases.pick(all, UpdateChannel.Dev, installed)!!
        assertEquals("v0.1.1", top.tag)
        assertEquals(listOf("v0.1.1", "dev-c-run22", "dev-b-run21"), Releases.newerUpTo(all, UpdateChannel.Dev, installed, top).map { it.tag })
        assertEquals(listOf("v0.1.1"), Releases.newerUpTo(all, UpdateChannel.Stable, installed, top).map { it.tag })
        assertNull(top.commit)
        assertEquals("b", offered.commit)
    }

    @Test fun `notes and patches of releases already seen are dropped from saved state`() {
        val p = listOf(UpdatePatch("0123456789abcdef", 1, sha('c'), "https://x/p"))
        val all = listOf(r("dev-a-run20", "0.1.1", 20), r("dev-b-run21", "0.1.1", 21), r("v0.1.0", "0.1.0", 0, digest = 'b')).map { it.copy(patches = p) }
        val kept = Releases.trimSeen(all, InstalledBuild("0.1.1", 20) { sha('a') })
        assertEquals(mapOf("dev-a-run20" to null, "dev-b-run21" to "n", "v0.1.0" to null), kept.associate { it.tag to it.notes })
        assertEquals(listOf(0, 1, 0), kept.map { it.patches.size })
    }

    @Test fun `patches belong to the variant's file and match the installed build`() {
        val from = "9e2b43a2c65058ac"
        fun patch(apk: String, size: Int = 30) =
            """{"name":"$apk.from-$from.apkpatch","size":$size,"digest":"sha256:${sha('d')}","browser_download_url":"https://x/p"}"""
        val v7a = "amvc-0.1.1-bbbbbbb-armeabi-v7a"
        val body = "[" + rel("dev-bbbbbbb-run52", *pair("0.1.1", "bbbbbbb"), patch(v7a), patch("amvc-0.1.1-bbbbbbb"),
            asset("$v7a.from-xyz.apkpatch"), asset("$v7a.from-0123456789abcdef.apkpatch", null)) + "]"
        val r = Releases.candidates(Releases.parse(body), variants, 0).single()
        assertEquals(listOf(UpdatePatch(from, 30, sha('d'), "https://x/p")), r.patches)
        val big = r.copy(size = 5_000_000)
        assertEquals(r.patches[0], big.patchFrom(from + "0".repeat(48)))
        assertNull(big.patchFrom("0".repeat(64)))
        assertNull(big.patchFrom(null))
        fun of(size: Long) = r.patches[0].copy(size = size).let { it to big.copy(patches = listOf(it)).patchFrom(from + "0".repeat(48)) }
        of(4_000_000).let { (patch, chosen) -> assertEquals("saves exactly 1 MB", patch, chosen) }
        assertNull("saves less than 1 MB", of(4_000_001).second)
        assertEquals(1, Releases.candidates(Releases.parse(body), variants, 1).single().patches.size)
    }
}
