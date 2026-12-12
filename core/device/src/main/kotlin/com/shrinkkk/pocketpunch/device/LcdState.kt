package com.shrinkkk.pocketpunch.device

import kotlin.math.abs
import kotlin.math.roundToInt

/** Everything the LCD shows. */
data class LcdState(
    /** Segment readout, top right; up to [READOUT_CELLS] characters, e.g. "906", "Ptc", "L F". */
    val text: String = "",
    /** Tempo name, top left: HIP HOP, DISCO or TENCHO. */
    val tempoName: String? = null,
    val playing: Boolean = false,
    val writeMode: Boolean = false,
    val pageIcon: PageIcon = PageIcon.None,
    val bar: LcdBar = LcdBar.Hidden,
    /** Current step (0..15) shown on the bottom row, or null for none. */
    val stepMarker: Int? = null,
    /** Bumped on every hit; drives the screen animation. */
    val pulse: Int = 0,
) {
    companion object {
        const val READOUT_CELLS = 4
    }
}

/** Small icon under the readout that tells you which knob page is active. */
enum class PageIcon { None, Exclamation, Question }

/** The segmented bar along the bottom of the LCD, used for knob values. */
sealed interface LcdBar {
    data object Hidden : LcdBar

    /** Grows rightward from the left edge, e.g. volume, low-pass amount. */
    data class FromLeft(val amount: Float) : LcdBar

    /** Grows leftward from the right edge, e.g. high-pass amount. */
    data class FromRight(val amount: Float) : LcdBar

    /** Grows left or right from the centre; [value] in -1..1, e.g. pitch. */
    data class FromCentre(val value: Float) : LcdBar

    /** Grows outward from the centre to both sides, e.g. resonance. */
    data class Spread(val amount: Float) : LcdBar

    /** A window: trim start and length, both 0..1 of the sample. */
    data class Range(val start: Float, val length: Float) : LcdBar
}

/** Which of [count] bar cells are lit. */
fun LcdBar.filledCells(count: Int): BooleanArray {
    val cells = BooleanArray(count)
    val half = count / 2
    when (this) {
        LcdBar.Hidden -> Unit
        is LcdBar.FromLeft -> cells.light(0, cellsFor(amount, count))
        is LcdBar.FromRight -> cells.light(count - cellsFor(amount, count), count)
        is LcdBar.FromCentre -> {
            val n = cellsFor(abs(value), half)
            if (value >= 0) cells.light(half, half + n) else cells.light(half - n, half)
        }
        is LcdBar.Spread -> {
            val n = cellsFor(amount, half)
            cells.light(half - n, half + n)
        }
        is LcdBar.Range -> {
            val from = cellsFor(start, count)
            cells.light(from, minOf(count, from + cellsFor(length, count)))
        }
    }
    return cells
}

private fun cellsFor(amount: Float, cells: Int): Int = (amount.coerceIn(0f, 1f) * cells).roundToInt()

private fun BooleanArray.light(from: Int, end: Int) {
    for (i in from until end) this[i] = true
}
