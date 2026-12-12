package com.shrinkkk.pocketpunch.device

import org.junit.Assert.assertEquals
import org.junit.Test

class LcdBarTest {
    private fun LcdBar.pattern(count: Int = 8) = filledCells(count).joinToString("") { if (it) "#" else "." }

    @Test
    fun hiddenShowsNothing() = assertEquals("........", LcdBar.Hidden.pattern())

    @Test
    fun fromLeftGrowsRightward() = assertEquals("###.....", LcdBar.FromLeft(0.375f).pattern())

    @Test
    fun fromRightGrowsLeftward() = assertEquals("......##", LcdBar.FromRight(0.25f).pattern())

    @Test
    fun fromCentreGoesBothWays() {
        assertEquals("....##..", LcdBar.FromCentre(0.5f).pattern())
        assertEquals("..##....", LcdBar.FromCentre(-0.5f).pattern())
        assertEquals("........", LcdBar.FromCentre(0f).pattern())
    }

    @Test
    fun spreadGrowsOutward() = assertEquals("..####..", LcdBar.Spread(0.5f).pattern())

    @Test
    fun rangeIsClampedToTheEnd() = assertEquals("......##", LcdBar.Range(0.75f, 0.5f).pattern())

    @Test
    fun valuesOutsideRangeAreClamped() = assertEquals("########", LcdBar.FromLeft(3f).pattern())
}
