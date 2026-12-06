package app.softfog.core.about

/**
 * The hidden Developer options gesture (D-003): tapping the version line [needed] times in a row
 * shows the section, as Android's own "Build number" does. Taps more than [gapMs] apart start
 * over. From the fourth tap a countdown is shown.
 */
class TapUnlock(private val needed: Int = 7, private val gapMs: Long = 3_000) {
    private var count = 0
    private var last = 0L

    sealed interface Result {
        data object Nothing : Result
        /** "3 more taps to show developer options". */
        data class Countdown(val left: Int) : Result
        data object Unlocked : Result
        data object AlreadyUnlocked : Result
    }

    fun tap(now: Long, unlocked: Boolean): Result {
        if (unlocked) { count = 0; return Result.AlreadyUnlocked }
        count = if (count > 0 && now - last <= gapMs) count + 1 else 1
        last = now
        val left = needed - count
        return when {
            left <= 0 -> { count = 0; Result.Unlocked }
            count >= COUNTDOWN_FROM -> Result.Countdown(left)
            else -> Result.Nothing
        }
    }

    private companion object {
        const val COUNTDOWN_FROM = 4
    }
}
