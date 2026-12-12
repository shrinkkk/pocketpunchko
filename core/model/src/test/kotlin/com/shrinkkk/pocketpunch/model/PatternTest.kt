package com.shrinkkk.pocketpunch.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternTest {
    private fun note(slot: Int, key: Int = 1) = Note(slot, key, 0.5f, 0.5f, 0.5f, 0f)

    @Test
    fun toggleAddsThenRemoves() {
        val added = Pattern().toggle(0, note(9))
        assertEquals(listOf(note(9)), added.steps[0].notes)
        assertTrue(added.toggle(0, note(9, key = 5)).steps[0].notes.isEmpty())
    }

    @Test
    fun differentSlotsStackOnOneStep() {
        val pattern = Pattern().toggle(4, note(9)).toggle(4, note(10)).toggle(4, note(1))
        assertEquals(listOf(9, 10, 1), pattern.steps[4].notes.map { it.slot })
    }

    @Test
    fun aStepHoldsAtMostFourNotesDroppingTheOldest() {
        val step = (1..5).fold(Step()) { acc, slot -> acc.with(note(slot)) }
        assertEquals(listOf(2, 3, 4, 5), step.notes.map { it.slot })
    }

    @Test
    fun withReplacesTheSameSlot() {
        val step = Step().with(note(9, key = 1)).with(note(9, key = 2))
        assertEquals(listOf(note(9, key = 2)), step.notes)
    }

    @Test
    fun stepsWithFindsASlot() {
        val pattern = Pattern().toggle(0, note(9)).toggle(12, note(9)).toggle(4, note(10))
        assertEquals(setOf(0, 12), pattern.stepsWith(9))
    }

    @Test
    fun noteOverridesToneAndFilterButKeepsTrim() {
        val params = SoundParams(trimStart = 0.3f)
        val applied = Note(1, 1, pitch = 0.9f, volume = 0.2f, filter = 0.1f, resonance = 0.7f).applyTo(params)
        assertEquals(SoundParams(0.9f, 0.2f, 0.1f, 0.7f, trimStart = 0.3f), applied)
    }
}
