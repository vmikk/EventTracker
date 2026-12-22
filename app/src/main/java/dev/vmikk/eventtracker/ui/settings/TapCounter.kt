package dev.vmikk.eventtracker.ui.settings

/** Detects [needed] taps in a row with less than [maxGapMs] between neighbours; starts over after each success. */
internal class TapCounter(private val needed: Int, private val maxGapMs: Long) {
    private var count = 0
    private var lastTapMs = 0L

    /** Registers a tap at [nowMs]; returns true when it completes the series. */
    fun tap(nowMs: Long): Boolean {
        val inSeries = count > 0 && nowMs - lastTapMs in 0 until maxGapMs
        count = if (inSeries) count + 1 else 1
        lastTapMs = nowMs
        if (count < needed) return false
        count = 0
        return true
    }
}
