package com.mkasberg.nightstand.ui.clock

import androidx.compose.runtime.Immutable
import java.time.Instant

/** An offset in device px (on the Echo Show 5, device px are prototype px). */
@Immutable
data class Drift(val x: Int, val y: Int) {
    companion object {
        val ZERO = Drift(0, 0)
    }
}

/**
 * Guards the LCD against image retention by drifting the clock's text a few pixels. The offset depends only
 * on the wall-clock minute, so it moves on the minute tick and by at most 1 px on each axis per minute,
 * which is too slow to see. Each axis follows a triangle wave between -max and +max; the two periods differ
 * so the path wanders over the box instead of retracing one diagonal.
 */
object PixelShift {
    /** Largest offset either way, in device px. */
    data class Range(val maxX: Int, val maxY: Int)

    /** Night: the outlined time alone on black, the most static image the app shows. Lots of room around it. */
    val NIGHT = Range(maxX = 12, maxY = 7)

    /** Day: the weather, clock and alarm indicator, kept clear of the screen edges. */
    val DAY = Range(maxX = 6, maxY = 5)

    fun offset(at: Instant, range: Range): Drift {
        val minute = Math.floorDiv(at.epochSecond, 60L)
        return Drift(triangle(minute, range.maxX), triangle(minute, range.maxY))
    }

    /** Steps by 1 per [t] between -[max] and +[max], period 4 x [max]; 0 when [max] is 0. */
    internal fun triangle(t: Long, max: Int): Int {
        if (max <= 0) return 0
        val m = Math.floorMod(t, 4L * max).toInt()
        return if (m <= 2 * max) m - max else 3 * max - m
    }
}
