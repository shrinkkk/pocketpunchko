package com.shrinkkk.pocketpunch.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PatternTest {
    private fun note(slot: Int, key: Int = 1) = Note(slot, key, 0.5f, 0.5f, 0.5f, 0f)

    @Test
    fun placeAddsAndRemoveTakesAway() {
        val placed = Pattern().place(0, note(9))
        assertEquals(note(9), placed.noteAt(0, 9))
        assertNull(placed.remove(0, 9).noteAt(0, 9))
    }

    @Test
    fun placeReplacesTheSameSlotsNote() {
        val pattern = Pattern().place(0, note(9, key = 1)).place(0, note(9, key = 5))
        assertEquals(listOf(note(9, key = 5)), pattern.steps[0].notes)
    }

    @Test
    fun differentSlotsStackOnOneStep() {
        val pattern = Pattern().place(4, note(9)).place(4, note(10)).place(4, note(1))
        assertEquals(listOf(9, 10, 1), pattern.steps[4].notes.map { it.slot })
    }

    @Test
    fun editNoteChangesOnlyThatSlot() {
        val pattern = Pattern().place(2, note(9)).place(2, note(10)).editNote(2, 9) { it.copy(retrigger = 4) }
        assertEquals(4, pattern.noteAt(2, 9)?.retrigger)
        assertEquals(1, pattern.noteAt(2, 10)?.retrigger)
    }

    @Test
    fun editNoteWithoutANoteChangesNothing() {
        assertEquals(Pattern(), Pattern().editNote(3, 9) { it.copy(key = 2) })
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
        val pattern = Pattern().place(0, note(9)).place(12, note(9)).place(4, note(10))
        assertEquals(setOf(0, 12), pattern.stepsWith(9))
    }

    @Test
    fun noteOverridesToneAndFilterButKeepsTrim() {
        val params = SoundParams(trimStart = 0.3f)
        val applied = Note(1, 1, pitch = 0.9f, volume = 0.2f, filter = 0.1f, resonance = 0.7f).applyTo(params)
        assertEquals(SoundParams(0.9f, 0.2f, 0.1f, 0.7f, trimStart = 0.3f), applied)
    }
}
