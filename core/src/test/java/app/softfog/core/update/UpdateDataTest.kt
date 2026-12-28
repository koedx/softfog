package app.softfog.core.update

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateDataTest {
    @Test fun `round trip keeps everything`() {
        val d = UpdateData(
            schedule = UpdateSchedule.Weekly,
            channel = UpdateChannel.Dev,
            devOptions = true,
            limits = LimitState(1, 2, listOf(3, 4), remaining = 55, resetAtSec = 99),
            etag = "W/\"abc\"",
            releases = listOf(
                UpdateRelease("v0.1.0", true, 0, "0.1.0", "amvc-0.1.0-a.apk", 123, "f".repeat(64), "https://x/a"),
                UpdateRelease("dev-b-run5", false, 5, null, "amvc-b.apk", 7, "e".repeat(64), "https://x/b", notes = "## Highlights\n- \"quoted\" \\ notes",
                    patches = listOf(UpdatePatch("0123456789abcdef", 9, "c".repeat(64), "https://x/p"))),
            ),
            lastResult = "Checked: up to date",
            installedDigestKey = "/data/app/base.apk|1|2",
            installedDigest = "d".repeat(64),
            permissionWait = PermissionWait("dev-b-run5", 1_765_000_000_000),
            committed = CommittedSession(42, 1_765_000_000_001),
        )
        assertEquals(d, UpdateData.fromJson(d.toJson()))
        assertEquals(UpdateData(), UpdateData.fromJson(UpdateData().toJson()))
    }

    @Test fun `unreadable or missing data gives the defaults`() {
        assertEquals(UpdateData(), UpdateData.fromJson(null))
        assertEquals(UpdateData(), UpdateData.fromJson("not json"))
        assertEquals(UpdateChannel.Stable, UpdateData.fromJson("""{"channel":"Beta"}""").channel)
    }
}
