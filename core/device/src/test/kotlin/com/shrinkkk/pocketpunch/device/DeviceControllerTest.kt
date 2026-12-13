package com.shrinkkk.pocketpunch.device

import com.shrinkkk.pocketpunch.device.FunctionKey.Bpm
import com.shrinkkk.pocketpunch.device.FunctionKey.Fx
import com.shrinkkk.pocketpunch.device.FunctionKey.Sound
import com.shrinkkk.pocketpunch.device.FunctionKey.Write
import com.shrinkkk.pocketpunch.model.Slice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.shrinkkk.pocketpunch.model.Sound as SlotSound

private data class Played(val slot: Int, val start: Int, val length: Int, val semitones: Float, val gain: Float)

/** Records what the controller asks of the engine. */
private class FakeAudio : AudioPort {
    val played = mutableListOf<Played>()
    val playedChokes = mutableListOf<Int>()
    val sentPatterns = HashMap<Int, List<ScheduledNote>>()
    val sentPattern: List<ScheduledNote> get() = sentPatterns[1].orEmpty()
    var sentChain = listOf(1)
    var nowPlaying = 0
    var sequencerRunning = false
    var sentTempo = 0f
    var sentSwing = 0f
    var sentSpeed = 0f
    var position = -1f

    override fun play(slot: Int, playback: Playback) {
        played += Played(slot, playback.start, playback.length, playback.semitones, playback.gain)
        playedChokes += playback.choke
    }

    override fun setPattern(pattern: Int, notes: List<ScheduledNote>) {
        sentPatterns[pattern] = notes
    }

    override fun setChain(patterns: List<Int>) {
        sentChain = patterns
    }

    override fun playingPattern(): Int = nowPlaying

    override fun setPlaying(playing: Boolean) {
        sequencerRunning = playing
    }

    override fun setTempo(bpm: Float) {
        sentTempo = bpm
    }

    override fun setSwing(amount: Float) {
        sentSwing = amount
    }

    override fun setSpeed(factor: Float) {
        sentSpeed = factor
    }

    override fun playingPosition(): Float = position
}

class DeviceControllerTest {
    private val audio = FakeAudio()
    private val played get() = audio.played
    private var now = 0L
    private val controller = DeviceController(audio = audio, battery = { 87 }, onChange = {}, clock = { now }).apply {
        loadSounds(mapOf(1 to MELODIC, 9 to DRUM))
    }

    private val state get() = controller.uiState
    private val readout get() = state.lcd.text

    private fun tap(key: DeviceKey) {
        controller.keyDown(key)
        controller.keyUp(key)
    }

    private fun withHeld(modifier: DeviceKey, block: () -> Unit) {
        controller.keyDown(modifier)
        block()
        controller.keyUp(modifier)
    }

    private fun selectSlot(slot: Int) = withHeld(Sound) { tap(NumberKey(slot)) }

    // Selecting sounds

    @Test
    fun selectingDrumSlotPlaysItsFirstSlice() {
        selectSlot(9)
        assertEquals(Played(9, 0, 100, 0f, 1f), played.last())
        assertEquals("901", readout)
    }

    @Test
    fun tappingTheSelectedDrumSlotAgainStepsThroughItsSounds() {
        withHeld(Sound) {
            tap(NumberKey(9))
            tap(NumberKey(9))
            tap(NumberKey(9))
        }
        assertEquals("903", readout)
        assertEquals(200, played.last().start)
    }

    @Test
    fun selectingAnEmptySlotPlaysNothing() {
        selectSlot(5)
        assertTrue(played.isEmpty())
        assertEquals("501", readout)
    }

    @Test
    fun holdingSoundLightsFilledSlotsAndBlinksTheSelectedOne() {
        controller.keyDown(Sound)
        controller.keyDown(NumberKey(9))
        assertEquals(LedState.Blink, state.ledFor(NumberKey(9)))
        assertEquals(LedState.On, state.ledFor(NumberKey(1)))
        assertEquals(LedState.Off, state.ledFor(NumberKey(5)))
        controller.keyUp(NumberKey(9))
        controller.keyUp(Sound)
        assertEquals(LedState.Off, state.ledFor(NumberKey(9)))
    }

    // Playing keys

    @Test
    fun melodicKeysAreChromatic() {
        selectSlot(1)
        tap(NumberKey(5))
        assertEquals(4f, played.last().semitones)
        assertEquals("105", readout)
    }

    @Test
    fun drumKeysPlayTheirSlice() {
        selectSlot(9)
        tap(NumberKey(16))
        assertEquals(Played(9, 1500, 100, 0f, 1f), played.last())
    }

    @Test
    fun keyLedIsOnWhileHeld() {
        controller.keyDown(NumberKey(3))
        assertEquals(LedState.On, state.ledFor(NumberKey(3)))
        controller.keyUp(NumberKey(3))
        assertEquals(LedState.Off, state.ledFor(NumberKey(3)))
    }

    @Test
    fun eachHitBumpsTheScreenAnimation() {
        val before = state.lcd.pulse
        tap(NumberKey(1))
        assertEquals(before + 1, state.lcd.pulse)
    }

    // Knob pages

    @Test
    fun fxCyclesToneFilterTrim() {
        assertEquals(PageIcon.Exclamation, state.lcd.pageIcon)
        tap(Fx)
        assertEquals("FLt", readout)
        assertEquals(PageIcon.Question, state.lcd.pageIcon)
        tap(Fx)
        assertEquals("tri", readout)
        assertEquals(PageIcon.None, state.lcd.pageIcon)
        tap(Fx)
        assertEquals("ton", readout)
    }

    @Test
    fun tonePageSetsPitchAndVolumeOfTheSelectedSound() {
        selectSlot(1)
        controller.knobTurned(Knob.A, 1f)
        assertEquals("Ptc", readout)
        controller.knobTurned(Knob.B, 1f)
        assertEquals("vol", readout)
        tap(NumberKey(1))
        assertEquals(12f, played.last().semitones)
        assertEquals(2f, played.last().gain)
    }

    @Test
    fun knobPositionsAreShown() {
        controller.knobTurned(Knob.B, 0.8f)
        assertEquals(0.8f, state.knobB)
    }

    @Test
    fun eachKnobPageRemembersItsOwnPosition() {
        tap(Fx) // filter
        controller.knobTurned(Knob.A, 0.8f)
        tap(Fx) // trim
        assertEquals(0f, state.knobA) // trim start untouched
        controller.knobTurned(Knob.A, 0.3f)
        tap(Fx) // tone
        assertEquals(0.5f, state.knobA)
        tap(Fx) // filter again
        assertEquals(0.8f, state.knobA)
        tap(Fx) // trim again
        assertEquals(0.3f, state.knobA)
    }

    @Test
    fun knobsFollowTheSelectedSound() {
        controller.knobTurned(Knob.A, 0.9f) // slot 1 pitch
        selectSlot(9)
        assertEquals(0.5f, state.knobA)
        selectSlot(1)
        assertEquals(0.9f, state.knobA)
    }

    @Test
    fun holdingBpmShowsSwingAndTempoOnTheKnobs() {
        controller.keyDown(Bpm)
        controller.knobTurned(Knob.A, 0.25f)
        assertEquals(0.25f, state.knobA)
        assertEquals(1f / 3, state.knobB, 1e-6f) // 120 bpm on a 60–240 range
        controller.keyUp(Bpm)
        assertEquals(0.5f, state.knobA) // back to the tone page's pitch
    }

    @Test
    fun filterKnobRunsLowPassToNoneToHighPass() {
        tap(Fx)
        controller.knobTurned(Knob.A, 0.1f)
        assertEquals("LPF", readout)
        controller.knobTurned(Knob.A, 0.5f)
        assertEquals("noF", readout)
        controller.knobTurned(Knob.A, 0.9f)
        assertEquals("HPF", readout)
        controller.knobTurned(Knob.B, 0.6f)
        assertEquals("rES", readout)
    }

    @Test
    fun trimOnMelodicSoundMovesStartAndReplays() {
        selectSlot(1)
        tap(Fx)
        tap(Fx)
        controller.knobTurned(Knob.A, 0.5f)
        assertEquals(500, played.last().start)
        assertEquals("tri", readout)
    }

    @Test
    fun trimOnDrumSoundChangesOnlyTheLastPlayedSlice() {
        selectSlot(9)
        tap(NumberKey(2))
        tap(Fx)
        tap(Fx)
        controller.knobTurned(Knob.B, 0.0f) // shortest
        tap(NumberKey(2))
        assertEquals(1, played.last().length)
        tap(NumberKey(3))
        assertEquals(100, played.last().length)
    }

    // bpm

    @Test
    fun bpmTapCyclesNormalHalfDoubleSpeed() {
        assertEquals(1f, audio.sentSpeed)
        assertNull(state.lcd.tempoName)
        tap(Bpm)
        assertEquals("HALF", readout)
        assertEquals("HALF TIME", state.lcd.tempoName)
        assertEquals(0.5f, audio.sentSpeed)
        tap(Bpm)
        assertEquals("dbL", readout)
        assertEquals(2f, audio.sentSpeed)
        tap(Bpm)
        assertEquals("nor", readout)
        assertEquals(1f, audio.sentSpeed)
        assertEquals(120f, audio.sentTempo) // the tempo itself never changes
    }

    @Test
    fun knobBWhileHoldingBpmSetsTheTempo() {
        withHeld(Bpm) { controller.knobTurned(Knob.B, 0.5f) }
        assertEquals("150", readout)
        assertEquals(150f, audio.sentTempo)
    }

    @Test
    fun masterVolumeScalesEverySound() {
        withHeld(Bpm) { tap(NumberKey(16)) }
        selectSlot(1)
        assertEquals(1.6f, played.last().gain, 1e-6f)
    }

    @Test
    fun batteryShowsLabelThenPercent() {
        controller.keyDown(Sound)
        controller.keyDown(Bpm)
        assertEquals("bAt", readout)
        controller.keyUp(Bpm)
        assertEquals("87", readout)
        controller.keyUp(Sound)
    }

    // write

    @Test
    fun writeTapTogglesEditMode() {
        tap(Write)
        assertTrue(state.lcd.writeMode)
        assertEquals("Edt", readout)
        tap(Write)
        assertFalse(state.lcd.writeMode)
    }

    // Sequencer

    @Test
    fun writeModeEntersTheLastPlayedSoundOnSteps() {
        selectSlot(9)
        tap(NumberKey(3))
        tap(Write)
        tap(NumberKey(1))
        tap(NumberKey(5))
        assertEquals(listOf(0, 4), audio.sentPattern.map { it.step })
        assertTrue(audio.sentPattern.all { it.slot == 9 && it.playback.start == 200 })
    }

    @Test
    fun writeModeKeysDoNotPlaySounds() {
        tap(Write)
        val before = played.size
        tap(NumberKey(2))
        assertEquals(before, played.size)
    }

    @Test
    fun pressingALitStepRemovesIt() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(1))
        tap(NumberKey(1))
        assertTrue(audio.sentPattern.isEmpty())
    }

    @Test
    fun soundsFromDifferentSlotsStackOnAStep() {
        tap(Write)
        selectSlot(1)
        tap(NumberKey(1))
        selectSlot(9)
        tap(NumberKey(1))
        assertEquals(listOf(1, 9), audio.sentPattern.map { it.slot })
    }

    @Test
    fun stepsKeepTheKnobSettingsTheyWereEnteredWith() {
        selectSlot(1)
        controller.knobTurned(Knob.A, 1f) // pitch +12
        tap(Write)
        tap(NumberKey(1))
        tap(Write)
        controller.knobTurned(Knob.A, 0.5f) // back to centre for later notes
        assertEquals(12f, audio.sentPattern.single().playback.semitones)
    }

    @Test
    fun writeModeLightsTheStepsOfTheSelectedSound() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(3))
        assertEquals(LedState.On, state.ledFor(NumberKey(3)))
        assertEquals(LedState.Off, state.ledFor(NumberKey(4)))
    }

    @Test
    fun playStartsAndStopsTheSequencer() {
        tap(FunctionKey.Play)
        assertTrue(audio.sequencerRunning)
        assertTrue(state.lcd.playing)
        tap(FunctionKey.Play)
        assertFalse(audio.sequencerRunning)
    }

    @Test
    fun playheadIsShownOnKeysAndScreen() {
        tap(FunctionKey.Play)
        audio.position = 3f
        controller.tick()
        assertEquals(LedState.On, state.ledFor(NumberKey(4)))
        assertEquals(3, state.lcd.stepMarker)
    }

    @Test
    fun playheadDarkensALitStepInWriteMode() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(4))
        audio.position = 3f
        controller.tick()
        assertEquals(LedState.Off, state.ledFor(NumberKey(4)))
    }

    @Test
    fun tempoAndSwingReachTheSequencer() {
        assertEquals(120f, audio.sentTempo)
        withHeld(Bpm) { controller.knobTurned(Knob.A, 0.4f) }
        assertEquals(0.4f, audio.sentSwing)
    }

    @Test
    fun trimFollowsIntoThePattern() {
        selectSlot(1)
        tap(Write)
        tap(NumberKey(1))
        tap(Write)
        tap(Fx)
        tap(Fx)
        controller.knobTurned(Knob.A, 0.5f)
        assertEquals(500, audio.sentPattern.single().playback.start)
    }

    // Held steps (phase 7)

    private fun holdStep(number: Int, block: () -> Unit) = withHeld(NumberKey(number), block)

    @Test
    fun holdingALitStepCopiesItAndKeepsIt() {
        selectSlot(1)
        tap(Write)
        tap(NumberKey(1))
        holdStep(1) {
            controller.knobTurned(Knob.A, 0.9f) // this step's pitch
        }
        holdStep(1) {
            now += 500
            controller.tick()
            assertEquals("CPY", readout)
        }
        assertEquals(0.9f, audio.sentPattern.single { it.step == 0 }.playback.semitones / 24 + 0.5f, 1e-4f)
        tap(NumberKey(5)) // a new step reuses the copied one
        assertEquals(audio.sentPattern.single { it.step == 0 }.playback, audio.sentPattern.single { it.step == 4 }.playback)
    }

    @Test
    fun playingASoundEndsTheCopy() {
        selectSlot(1)
        tap(Write)
        tap(NumberKey(1))
        holdStep(1) { controller.knobTurned(Knob.A, 0.9f) }
        holdStep(1) {
            now += 500
            controller.tick()
        }
        selectSlot(1) // plays slot 1 again: new steps get the sound as it is now
        tap(NumberKey(2))
        assertEquals(0f, audio.sentPattern.single { it.step == 1 }.playback.semitones)
    }

    @Test
    fun heldMelodicStepKnobBSetsItsLength() {
        selectSlot(1)
        tap(Write)
        tap(NumberKey(3))
        holdStep(3) {
            controller.knobTurned(Knob.B, 3f / 15)
            assertEquals("L 3", readout)
            assertEquals(listOf(3, 4, 5, 6), NumberKey.all.filter { state.ledFor(it) == LedState.On }.map { it.number })
        }
        assertEquals(4, audio.sentPattern.single().gateSteps)
        assertEquals(LedState.Off, state.ledFor(NumberKey(4))) // back to showing the steps themselves
    }

    @Test
    fun fullLengthReadsLF() {
        selectSlot(1)
        tap(Write)
        tap(NumberKey(1))
        holdStep(1) { controller.knobTurned(Knob.B, 1f) }
        assertEquals("L F", readout)
        assertEquals(16, audio.sentPattern.single().gateSteps)
    }

    @Test
    fun heldDrumStepKnobAPicksTheSlice() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(2))
        holdStep(2) { controller.knobTurned(Knob.A, 5f / 15) }
        assertEquals("906", readout)
        assertEquals(500, audio.sentPattern.single().playback.start)
    }

    @Test
    fun heldDrumStepKnobBDoesNothing() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(2))
        val before = audio.sentPattern
        holdStep(2) { controller.knobTurned(Knob.B, 0.1f) }
        assertEquals(before, audio.sentPattern)
    }

    @Test
    fun editingAHeldStepDoesNotRemoveIt() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(2))
        holdStep(2) { controller.knobTurned(Knob.A, 0f) }
        assertEquals(1, audio.sentPattern.size)
    }

    @Test
    fun heldStepPlusBpmCyclesRetrigger() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(1))
        holdStep(1) {
            tap(Bpm)
            assertEquals("tr2", readout)
            tap(Bpm)
            assertEquals("tr3", readout)
        }
        assertEquals(3, audio.sentPattern.single().retrigger)
        assertEquals(120f, audio.sentTempo)
    }

    // Recording while playing (phase 8)

    @Test
    fun liveNotesLandOnTheNearestStep() {
        selectSlot(9)
        tap(FunctionKey.Play)
        audio.position = 4.3f
        controller.tick()
        val playedBefore = played.size
        withHeld(Write) { tap(NumberKey(7)) }
        assertEquals(4, audio.sentPattern.single().step)
        assertEquals(600, audio.sentPattern.single().playback.start)
        assertEquals(playedBefore + 1, played.size) // heard straight away
        assertFalse(state.lcd.writeMode) // holding write doesn't toggle it
    }

    @Test
    fun lateLiveNotesWaitForTheNextStep() {
        selectSlot(9)
        tap(FunctionKey.Play)
        audio.position = 4.7f
        controller.tick()
        val playedBefore = played.size
        withHeld(Write) { tap(NumberKey(7)) }
        assertEquals(5, audio.sentPattern.single().step)
        assertEquals(playedBefore, played.size) // the sequencer plays it in a moment
    }

    @Test
    fun liveNoteWhileStoppedJustPlays() {
        selectSlot(9)
        withHeld(Write) { tap(NumberKey(7)) }
        assertTrue(audio.sentPattern.isEmpty())
        assertEquals(600, played.last().start)
    }

    @Test
    fun knobMovesWhileHoldingWriteAreRecordedIntoPassingSteps() {
        selectSlot(1)
        tap(Write)
        listOf(3, 4, 5).forEach { tap(NumberKey(it)) }
        tap(Write)
        tap(FunctionKey.Play)
        audio.position = 2f
        controller.tick()
        controller.keyDown(Write)
        controller.knobTurned(Knob.B, 1f) // volume up on step 3
        audio.position = 3f
        controller.tick() // still held on step 4
        controller.keyUp(Write)
        audio.position = 4f
        controller.tick() // released: step 5 unchanged
        val gains = audio.sentPattern.sortedBy { it.step }.map { it.playback.gain }
        assertEquals(listOf(2f, 2f, 1f), gains)
    }

    // Drum layering

    /** Plays [key] on the selected slot outside write mode, then returns to write mode. */
    private fun playThenWrite(key: Int) {
        tap(Write)
        tap(NumberKey(key))
        tap(Write)
    }

    @Test
    fun drumSoundsFromOneSlotLayerOnAStep() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(1)) // kick on step 1
        playThenWrite(13) // short kick
        tap(NumberKey(1)) // also on step 1
        val notes = audio.sentPattern.filter { it.step == 0 }
        assertEquals(listOf(0, 1200), notes.map { it.playback.start })
        assertEquals(2, notes.map { it.playback.choke }.distinct().size)
    }

    @Test
    fun pressingALitStepRemovesOnlyThatDrumSound() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(1))
        playThenWrite(13)
        tap(NumberKey(1))
        tap(NumberKey(1)) // removes the short kick, keeps the kick
        assertEquals(listOf(0), audio.sentPattern.map { it.playback.start })
    }

    @Test
    fun writeModeLightsTheStepsOfTheLastPlayedDrumSound() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(1))
        playThenWrite(13)
        tap(NumberKey(5))
        assertEquals(LedState.On, state.ledFor(NumberKey(5)))
        assertEquals(LedState.Off, state.ledFor(NumberKey(1))) // the kick's step, not this sound's
    }

    @Test
    fun withLayeringOffADrumSlotPlaysOneSoundAtATime() {
        controller.setDrumLayering(false)
        selectSlot(9)
        tap(Write)
        tap(NumberKey(1))
        playThenWrite(13)
        tap(NumberKey(1)) // the step already has slot 9: removes it, like the device
        assertTrue(audio.sentPattern.isEmpty())
        tap(NumberKey(1))
        assertEquals(listOf(1200), audio.sentPattern.map { it.playback.start })
        assertTrue(audio.sentPattern.all { it.playback.choke == Playback.CHOKE_BY_SLOT })
    }

    @Test
    fun layeredDrumSoundsGetTheirOwnChokeAndMelodicSoundsChokeBySlot() {
        selectSlot(9)
        tap(NumberKey(3))
        selectSlot(1)
        assertEquals(listOf(9 * 16 + 1, 9 * 16 + 3, Playback.CHOKE_BY_SLOT), audio.playedChokes)
    }

    @Test
    fun turningLayeringOffRechokesThePattern() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(1))
        controller.setDrumLayering(false)
        assertEquals(Playback.CHOKE_BY_SLOT, audio.sentPattern.single().playback.choke)
    }

    // Patterns (phase 9)

    private fun pickPatterns(vararg numbers: Int) = withHeld(FunctionKey.Pattern) { numbers.forEach { tap(NumberKey(it)) } }

    private fun enterStep(step: Int) {
        tap(Write)
        tap(NumberKey(step))
        tap(Write)
    }

    @Test
    fun pickingAPatternWhileStoppedSwitchesAtOnce() {
        pickPatterns(3)
        assertEquals("P03", readout)
        enterStep(1)
        assertEquals(1, audio.sentPatterns[3]?.size)
        assertTrue(audio.sentPattern.isEmpty())
    }

    @Test
    fun pickingSeveralPatternsMakesAChainInOrder() {
        pickPatterns(1, 1, 1, 4)
        assertEquals(listOf(1, 1, 1, 4), audio.sentChain)
    }

    @Test
    fun whilePlayingTheNewPatternWaitsForTheEngine() {
        tap(FunctionKey.Play)
        pickPatterns(2)
        enterStep(1) // still pattern 1 until the bar ends
        assertEquals(1, audio.sentPattern.size)
        audio.nowPlaying = 2
        controller.tick()
        enterStep(5)
        assertEquals(1, audio.sentPatterns[2]?.size)
    }

    @Test
    fun theScreenFollowsAPlayingChain() {
        pickPatterns(1, 2)
        tap(FunctionKey.Play)
        audio.nowPlaying = 2
        controller.tick()
        controller.keyDown(FunctionKey.Pattern)
        assertEquals(LedState.Blink, state.ledFor(NumberKey(2)))
        controller.keyUp(FunctionKey.Pattern)
    }

    @Test
    fun playStartsFromTheChainsFirstPattern() {
        pickPatterns(4, 2)
        tap(FunctionKey.Play)
        assertEquals("P04", readout)
    }

    @Test
    fun writePatternKeyCopiesTheCurrentPatternAndMovesThere() {
        enterStep(1)
        enterStep(9)
        withHeld(Write) { withHeld(FunctionKey.Pattern) { tap(NumberKey(6)) } }
        assertEquals("CPY", readout)
        assertEquals(audio.sentPattern, audio.sentPatterns[6])
        enterStep(3) // now editing pattern 6
        assertEquals(3, audio.sentPatterns[6]?.size)
        assertEquals(2, audio.sentPattern.size)
    }

    @Test
    fun recordPatternClearsTheCurrentPattern() {
        enterStep(1)
        withHeld(FunctionKey.Record) {
            tap(FunctionKey.Pattern)
            assertEquals("CLr", readout)
        }
        assertTrue(audio.sentPattern.isEmpty())
    }

    @Test
    fun holdingPatternLightsPatternsWithNotes() {
        enterStep(1)
        pickPatterns(2)
        controller.keyDown(FunctionKey.Pattern)
        assertEquals(LedState.On, state.ledFor(NumberKey(1)))
        assertEquals(LedState.Blink, state.ledFor(NumberKey(2)))
        assertEquals(LedState.Off, state.ledFor(NumberKey(3)))
        controller.keyUp(FunctionKey.Pattern)
    }

    // Saving (phase 10)

    @Test
    fun aRestoredControllerMatchesTheSavedOne() {
        selectSlot(9)
        tap(NumberKey(4))
        enterStep(1)
        pickPatterns(2, 1)
        tap(Bpm)
        tap(Fx)
        controller.knobTurned(Knob.A, 0.2f)
        val saved = controller.snapshot()

        val otherAudio = FakeAudio()
        val restored = DeviceController(audio = otherAudio, battery = { 0 }, onChange = {})
        restored.restore(saved)
        assertEquals(saved, restored.snapshot())
        assertEquals(audio.sentPatterns[1], otherAudio.sentPatterns[1])
        assertEquals(listOf(2, 1), otherAudio.sentChain)
        assertEquals(0.5f, otherAudio.sentSpeed)
    }

    @Test
    fun restoringStopsPlayback() {
        tap(FunctionKey.Play)
        controller.restore(controller.snapshot())
        assertFalse(audio.sequencerRunning)
        assertFalse(state.lcd.playing)
    }

    @Test
    fun restoringClampsNonsense() {
        val nonsense = controller.snapshot().copy(bpm = 9999, selectedSlot = 40, chain = listOf(0, 99))
        controller.restore(nonsense)
        val clean = controller.snapshot()
        assertEquals(240, clean.bpm)
        assertEquals(16, clean.selectedSlot)
        assertEquals(listOf(1), clean.chain)
    }

    private companion object {
        val MELODIC = SlotSound(lengthFrames = 1000)
        val DRUM = SlotSound(lengthFrames = 1600, slices = List(16) { Slice(it * 100, 100) })
    }
}
