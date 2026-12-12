package com.shrinkkk.pocketpunch.ui.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentGlyphsTest {
    /** Every code the device shows, from the guide and the tutorial video. */
    private val deviceCodes = listOf(
        "Ptc", "vol", "LPF", "noF", "HPF", "tri", "Edt", "tr2", "tr3", "tr4", "tr6", "tr8", "L F",
        "CLr", "CPY", "dEL", "CLP", "bAt", "P01", "906", "1002", "1216", "----", "rES", "rEC", "ton", "FLt", "F12",
    )

    @Test
    fun everyDeviceCodeCanBeShown() {
        deviceCodes.forEach { code ->
            code.forEach { char -> assertTrue("'$char' in \"$code\"", SegmentGlyphs.canShow(char)) }
        }
    }

    @Test
    fun eightLightsEverySegment() = assertEquals(127, SegmentGlyphs.maskFor('8'))

    @Test
    fun unknownCharactersAreBlank() = assertEquals(0, SegmentGlyphs.maskFor('#'))
}
