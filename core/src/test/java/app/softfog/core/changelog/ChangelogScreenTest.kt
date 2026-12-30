package app.softfog.core.changelog

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Full changelog screen, on 60 made-up releases: 0.3.19 down to 0.1.0. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h800dp-xhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChangelogScreenTest {
    @get:Rule val ui = createEmptyComposeRule()

    private val log = Changelog.parse(
        "# Changelog\n" + (59 downTo 0).joinToString("") { n ->
            "\n## [0.${n / 20 + 1}.${n % 20}] - 2026-12-%02d\n\nSummary $n\n\n### Added\n".format(n / 3 + 1) + (1..12).joinToString("") { "- Change $it of $n\n" }
        },
    ).entries

    @Before fun open() {
        ChangelogPlace.reset()
        show()
    }

    private var activity: org.robolectric.android.controller.ActivityController<ComponentActivity>? = null

    private fun show() {
        activity?.pause()?.stop()?.destroy()
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().visible()
        activity!!.get().setContent { MaterialTheme { ChangelogView(log, "0.3.19") {} } }
        ui.waitForIdle()
    }

    /** The readout, saying "At release [place]…". */
    private fun readout(place: String = "") = ui.onNodeWithContentDescription("At release $place", substring = true)
    private fun jump(to: String) {
        readout().performClick()
        ui.onNode(hasSetTextAction()).performTextInput(to)
        ui.onNodeWithText("Go").performClick()
        ui.waitForIdle()
    }

    @Test fun `opens as summaries, and a tap shows and hides the notes`() {
        readout("1 of 60, 0 percent").assertIsDisplayed()
        ui.onNodeWithText("Change 1 of 59").assertDoesNotExist()
        ui.onNodeWithText("Summary 59").performClick()
        ui.onNodeWithText("Change 1 of 59").assertIsDisplayed()
        ui.onNodeWithText("Summary 59").performClick()
        ui.onNodeWithText("Change 1 of 59").assertDoesNotExist()
    }

    @Test fun `closing a release from the middle of its notes stays at that release`() {
        jump("0.2.10")
        readout("30 of 60").assertIsDisplayed()
        ui.onNodeWithText("Summary 30").performClick()
        ui.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp(startY = height * 0.6f, endY = height * 0.35f, durationMillis = 800) }
        ui.waitForIdle()
        ui.onNodeWithText("Summary 30").assertIsDisplayed().performClick() // its header sticks to the top
        readout("30 of 60").assertIsDisplayed()
        ui.onNodeWithText("Change 9 of 30").assertDoesNotExist()
    }

    @Test fun `a jump near the end is where the reader is, until they scroll`() {
        jump("58")
        readout("58 of 60, 95").assertIsDisplayed()
        ui.onNodeWithText("Summary 2").assertIsDisplayed()
        ui.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        readout("60 of 60, 100 percent").assertIsDisplayed()
    }

    @Test fun `back to where the jump started`() {
        jump("50%")
        readout("31 of 60, 50 percent").assertIsDisplayed()
        jump("0.1.5")
        readout("55 of 60").performClick()
        ui.onNodeWithText("Back to where you were").performClick()
        ui.waitForIdle()
        readout("31 of 60").assertIsDisplayed()
    }

    @Test fun `text that is no place says so and can't be sent`() {
        readout("1 of 60").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("9.9")
        ui.onNodeWithText("No release matches “9.9”").assertIsDisplayed()
        ui.onNodeWithText("Go").assertIsNotEnabled()
    }

    @Test fun `expand all keeps the place, and the place is kept while the app runs`() {
        jump("0.2.10")
        ui.onNodeWithContentDescription("More").performClick()
        ui.onNodeWithText("Expand all").performClick()
        readout("30 of 60").assertIsDisplayed()
        ui.onNodeWithText("Change 1 of 30").assertIsDisplayed()
        show()
        readout("30 of 60").assertIsDisplayed()
        ui.onNodeWithText("Change 1 of 30").assertIsDisplayed()
    }
}
