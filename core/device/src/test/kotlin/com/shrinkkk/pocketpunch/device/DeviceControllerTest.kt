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
    var sentPattern: List<ScheduledNote> = emptyList()
    var sequencerRunning = false
    var sentTempo = 0f
    var sentSwing = 0f
    var step = -1

    override fun play(slot: Int, playback: Playback) {
        played += Played(slot, playback.start, playback.length, playback.semitones, playback.gain)
    }

    override fun setPattern(notes: List<ScheduledNote>) {
        sentPattern = notes
    }

    override fun setPlaying(playing: Boolean) {
        sequencerRunning = playing
    }

    override fun setTempo(bpm: Float) {
        sentTempo = bpm
    }

    override fun setSwing(amount: Float) {
        sentSwing = amount
    }

    override fun playingStep(): Int = step
}

class DeviceControllerTest {
    private val audio = FakeAudio()
    private val played get() = audio.played
    private val controller = DeviceController(audio = audio, battery = { 87 }, onChange = {}).apply {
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
    fun bpmTapCyclesTempoPresets() {
        assertEquals("DISCO", state.lcd.tempoName)
        tap(Bpm)
        assertEquals("TENCHO", state.lcd.tempoName)
        tap(Bpm)
        assertEquals("HIP HOP", state.lcd.tempoName)
        assertEquals("80", readout)
    }

    @Test
    fun fineTempoClearsThePresetName() {
        withHeld(Bpm) { controller.knobTurned(Knob.B, 0.5f) }
        assertEquals("150", readout)
        assertNull(state.lcd.tempoName)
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
        audio.step = 3
        controller.tick()
        assertEquals(LedState.On, state.ledFor(NumberKey(4)))
        assertEquals(3, state.lcd.stepMarker)
    }

    @Test
    fun playheadDarkensALitStepInWriteMode() {
        selectSlot(9)
        tap(Write)
        tap(NumberKey(4))
        audio.step = 3
        controller.tick()
        assertEquals(LedState.Off, state.ledFor(NumberKey(4)))
    }

    @Test
    fun tempoAndSwingReachTheSequencer() {
        assertEquals(120f, audio.sentTempo)
        tap(Bpm)
        assertEquals(140f, audio.sentTempo)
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

    private companion object {
        val MELODIC = SlotSound(lengthFrames = 1000)
        val DRUM = SlotSound(lengthFrames = 1600, slices = List(16) { Slice(it * 100, 100) })
    }
}
