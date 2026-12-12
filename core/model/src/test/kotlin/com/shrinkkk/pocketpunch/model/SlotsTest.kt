package com.shrinkkk.pocketpunch.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SlotsTest {
    @Test
    fun firstEightAreMelodicLastEightDrum() {
        assertEquals(List(8) { SlotKind.Melodic } + List(8) { SlotKind.Drum }, Slots.all.map(Slots::kindOf))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSlotZero() {
        Slots.kindOf(0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun drumSoundNeedsSixteenSlices() {
        Sound(lengthFrames = 100, slices = listOf(Slice(0, 100)))
    }
}
