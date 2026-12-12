package com.shrinkkk.pocketpunch.ui.device

/**
 * Seven-segment shapes for the LCD readout. Segments: a top, b top-right,
 * c bottom-right, d bottom, e bottom-left, f top-left, g middle.
 */
internal object SegmentGlyphs {
    const val A = 1
    const val B = 2
    const val C = 4
    const val D = 8
    const val E = 16
    const val F = 32
    const val G = 64

    private val glyphs: Map<Char, Int> = mapOf(
        '0' to (A or B or C or D or E or F),
        '1' to (B or C),
        '2' to (A or B or G or E or D),
        '3' to (A or B or G or C or D),
        '4' to (F or G or B or C),
        '5' to (A or F or G or C or D),
        '6' to (A or F or G or E or D or C),
        '7' to (A or B or C),
        '8' to (A or B or C or D or E or F or G),
        '9' to (A or B or C or D or F or G),
        'A' to (A or B or C or E or F or G),
        'b' to (C or D or E or F or G),
        'C' to (A or D or E or F),
        'c' to (D or E or G),
        'd' to (B or C or D or E or G),
        'E' to (A or D or E or F or G),
        'F' to (A or E or F or G),
        'H' to (B or C or E or F or G),
        'h' to (C or E or F or G),
        'i' to C,
        'l' to (E or F),
        'L' to (D or E or F),
        'n' to (C or E or G),
        'o' to (C or D or E or G),
        'P' to (A or B or E or F or G),
        'r' to (E or G),
        'S' to (A or F or G or C or D),
        't' to (D or E or F or G),
        'U' to (B or C or D or E or F),
        'u' to (C or D or E),
        'v' to (C or D or E),
        'Y' to (B or C or D or F or G),
        '-' to G,
    )

    /** Lit segments for [char]; tries the other letter case before giving up (blank). */
    fun maskFor(char: Char): Int =
        glyphs[char] ?: glyphs[char.lowercaseChar()] ?: glyphs[char.uppercaseChar()] ?: 0

    fun canShow(char: Char): Boolean = char == ' ' || maskFor(char) != 0
}
