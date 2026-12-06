package app.softfog.core.util

/** Smoothed transfer speed: an exponential average weighted by elapsed time. */
class SpeedMeter(private val now: () -> Long = System::nanoTime) {
    private var lastT = 0L
    private var lastBytes = 0L
    private var started = false
    private var avg = 0.0

    /** Smoothed bytes per second, or 0 until a second of data exists. */
    fun sample(bytes: Long): Long {
        val t = now()
        if (!started) {
            started = true; lastT = t; lastBytes = bytes
            return 0
        }
        val dt = t - lastT
        if (dt < TICK_NS) return avg.toLong()
        val rate = (bytes - lastBytes) * 1e9 / dt
        // Weight by elapsed time so a long gap counts more than a short one.
        val alpha = 1 - Math.exp(-dt / TAU_NS)
        avg = if (avg == 0.0) rate else avg + alpha * (rate - avg)
        lastT = t; lastBytes = bytes
        return avg.toLong()
    }

    private companion object {
        const val TICK_NS = 1_000_000_000L
        const val TAU_NS = 8e9
    }
}
