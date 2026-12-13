package com.shrinkkk.pocketpunch.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PatternTest {
    private fun note(slot: Int, key: Int = 1) = Note(slot, key, 0.5f, 0.5f, 0.5f, 0f)

    @Test
    fun placeAddsAndRemoveTakesAway() {
        val placed = Pattern().place(0, note(9))
        assertEquals(note(9), placed.noteAt(0, inSlot(9)))
        assertNull(placed.remove(0, inSlot(9)).noteAt(0, inSlot(9)))
    }

    @Test
    fun byDefaultANewNoteReplacesItsSlotsNote() {
        val pattern = Pattern().place(0, note(9, key = 1)).place(0, note(9, key = 5))
        assertEquals(listOf(note(9, key = 5)), pattern.steps[0].notes)
    }

    @Test
    fun replacingOnlyTheSameSoundLetsASlotLayer() {
        val pattern = Pattern()
            .place(0, note(9, key = 1), sameSound(9, 1))
            .place(0, note(9, key = 5), sameSound(9, 5))
            .place(0, note(9, key = 1), sameSound(9, 1))
        assertEquals(listOf(note(9, key = 5), note(9, key = 1)), pattern.steps[0].notes)
    }

    @Test
    fun differentSlotsStackOnOneStep() {
        val pattern = Pattern().place(4, note(9)).place(4, note(10)).place(4, note(1))
        assertEquals(listOf(9, 10, 1), pattern.steps[4].notes.map { it.slot })
    }

    @Test
    fun aStepHoldsAtMostEightNotesDroppingTheOldest() {
        val step = (1..9).fold(Step()) { acc, slot -> acc.with(note(slot)) }
        assertEquals((2..9).toList(), step.notes.map { it.slot })
    }

    @Test
    fun removeTakesOnlyMatchingNotes() {
        val pattern = Pattern().place(0, note(9, 1), sameSound(9, 1)).place(0, note(9, 2), sameSound(9, 2))
        assertEquals(listOf(note(9, 2)), pattern.remove(0, sameSound(9, 1)).steps[0].notes)
    }

    @Test
    fun editNotesChangesOnlyMatches() {
        val pattern = Pattern().place(2, note(9)).place(2, note(10)).editNotes(2, inSlot(9)) { it.copy(retrigger = 4) }
        assertEquals(4, pattern.noteAt(2, inSlot(9))?.retrigger)
        assertEquals(1, pattern.noteAt(2, inSlot(10))?.retrigger)
    }

    @Test
    fun editNotesWithoutAMatchChangesNothing() {
        assertEquals(Pattern(), Pattern().editNotes(3, inSlot(9)) { it.copy(key = 2) })
    }

    @Test
    fun stepsWithFindsMatches() {
        val pattern = Pattern().place(0, note(9)).place(12, note(9)).place(4, note(10))
        assertEquals(setOf(0, 12), pattern.stepsWith(inSlot(9)))
    }

    @Test
    fun noteOverridesToneAndFilterButKeepsTrim() {
        val params = SoundParams(trimStart = 0.3f)
        val applied = Note(1, 1, pitch = 0.9f, volume = 0.2f, filter = 0.1f, resonance = 0.7f).applyTo(params)
        assertEquals(SoundParams(0.9f, 0.2f, 0.1f, 0.7f, trimStart = 0.3f), applied)
    }
}
