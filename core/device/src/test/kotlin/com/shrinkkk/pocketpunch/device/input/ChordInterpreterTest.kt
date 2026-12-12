package com.shrinkkk.pocketpunch.device.input

import com.shrinkkk.pocketpunch.device.DeviceKey
import com.shrinkkk.pocketpunch.device.FunctionKey.Bpm
import com.shrinkkk.pocketpunch.device.FunctionKey.Fx
import com.shrinkkk.pocketpunch.device.FunctionKey.Pattern
import com.shrinkkk.pocketpunch.device.FunctionKey.Play
import com.shrinkkk.pocketpunch.device.FunctionKey.Record
import com.shrinkkk.pocketpunch.device.FunctionKey.Sound
import com.shrinkkk.pocketpunch.device.FunctionKey.Write
import com.shrinkkk.pocketpunch.device.Knob
import com.shrinkkk.pocketpunch.device.NumberKey
import com.shrinkkk.pocketpunch.device.input.DeviceAction.ClearPattern
import com.shrinkkk.pocketpunch.device.input.DeviceAction.CopyPattern
import com.shrinkkk.pocketpunch.device.input.DeviceAction.CopySlice
import com.shrinkkk.pocketpunch.device.input.DeviceAction.CopySound
import com.shrinkkk.pocketpunch.device.input.DeviceAction.CycleKnobPage
import com.shrinkkk.pocketpunch.device.input.DeviceAction.DeleteSound
import com.shrinkkk.pocketpunch.device.input.DeviceAction.EffectOff
import com.shrinkkk.pocketpunch.device.input.DeviceAction.EffectOn
import com.shrinkkk.pocketpunch.device.input.DeviceAction.KnobTurned
import com.shrinkkk.pocketpunch.device.input.DeviceAction.LiveNote
import com.shrinkkk.pocketpunch.device.input.DeviceAction.MonitorInput
import com.shrinkkk.pocketpunch.device.input.DeviceAction.NextTempoPreset
import com.shrinkkk.pocketpunch.device.input.DeviceAction.NumberPressed
import com.shrinkkk.pocketpunch.device.input.DeviceAction.NumberReleased
import com.shrinkkk.pocketpunch.device.input.DeviceAction.PatternPicked
import com.shrinkkk.pocketpunch.device.input.DeviceAction.RecordKnob
import com.shrinkkk.pocketpunch.device.input.DeviceAction.SelectPatterns
import com.shrinkkk.pocketpunch.device.input.DeviceAction.SelectSound
import com.shrinkkk.pocketpunch.device.input.DeviceAction.SetSwing
import com.shrinkkk.pocketpunch.device.input.DeviceAction.SetTempo
import com.shrinkkk.pocketpunch.device.input.DeviceAction.SetVolume
import com.shrinkkk.pocketpunch.device.input.DeviceAction.ShowBattery
import com.shrinkkk.pocketpunch.device.input.DeviceAction.StartRecording
import com.shrinkkk.pocketpunch.device.input.DeviceAction.StepKnob
import com.shrinkkk.pocketpunch.device.input.DeviceAction.StepRetrigger
import com.shrinkkk.pocketpunch.device.input.DeviceAction.StopRecording
import com.shrinkkk.pocketpunch.device.input.DeviceAction.ToggleWrite
import com.shrinkkk.pocketpunch.device.input.DeviceAction.TogglePlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChordInterpreterTest {
    private val interpreter = ChordInterpreter()

    private fun down(key: DeviceKey) = interpreter.keyDown(key)

    private fun up(key: DeviceKey) = interpreter.keyUp(key)

    private fun key(number: Int) = NumberKey(number)

    // Number keys on their own

    @Test
    fun numberAloneIsPressedThenReleased() {
        assertEquals(listOf(NumberPressed(5)), down(key(5)))
        assertEquals(listOf(NumberReleased(5)), up(key(5)))
    }

    @Test
    fun repeatedPressWithoutReleaseIsIgnored() {
        down(key(5))
        assertEquals(emptyList<DeviceAction>(), down(key(5)))
    }

    @Test
    fun releaseWithoutPressIsIgnored() = assertEquals(emptyList<DeviceAction>(), up(key(5)))

    // sound

    @Test
    fun soundPlusNumberSelectsSoundOnEveryTap() {
        down(Sound)
        assertEquals(listOf(SelectSound(9)), down(key(9)))
        up(key(9))
        assertEquals(listOf(SelectSound(9)), down(key(9)))
    }

    @Test
    fun soundTappedAloneDoesNothing() {
        assertEquals(emptyList<DeviceAction>(), down(Sound))
        assertEquals(emptyList<DeviceAction>(), up(Sound))
    }

    @Test
    fun recordPlusSoundDeletesSound() {
        down(Record)
        assertEquals(listOf(DeleteSound), down(Sound))
    }

    @Test
    fun writePlusSoundPlusKeyCopiesSoundOnRelease() {
        down(Write)
        down(Sound)
        assertEquals(emptyList<DeviceAction>(), down(key(3)))
        up(key(3))
        assertEquals(listOf(CopySound(toSlot = 3)), up(Write))
        assertEquals(emptyList<DeviceAction>(), up(Sound))
    }

    @Test
    fun writePlusSoundPlusDrumSlotThenKeyCopiesSlice() {
        down(Write)
        down(Sound)
        down(key(13))
        up(key(13))
        down(key(1))
        up(key(1))
        assertEquals(listOf(CopySlice(toSlot = 13, toKey = 1)), up(Sound))
    }

    @Test
    fun dataTransferCombinationsAreIgnored() {
        down(Write)
        down(Sound)
        assertEquals(emptyList<DeviceAction>(), down(Play))
        assertEquals(emptyList<DeviceAction>(), down(Record))
    }

    // pattern

    @Test
    fun patternPlusNumberSelectsPatternOnRelease() {
        down(Pattern)
        assertEquals(listOf(PatternPicked(3)), down(key(3)))
        assertEquals(listOf(NumberReleased(3)), up(key(3)))
        assertEquals(listOf(SelectPatterns(listOf(3))), up(Pattern))
    }

    @Test
    fun patternChainKeepsOrderAndRepeats() {
        down(Pattern)
        listOf(1, 1, 1, 4).forEach {
            down(key(it))
            up(key(it))
        }
        assertEquals(listOf(SelectPatterns(listOf(1, 1, 1, 4))), up(Pattern))
    }

    @Test
    fun patternTappedAloneDoesNothing() {
        down(Pattern)
        assertEquals(emptyList<DeviceAction>(), up(Pattern))
    }

    @Test
    fun writePlusPatternPlusNumberCopiesPattern() {
        down(Write)
        down(Pattern)
        assertEquals(listOf(CopyPattern(toPattern = 2)), down(key(2)))
        up(key(2))
        assertEquals(emptyList<DeviceAction>(), up(Pattern))
        assertEquals(emptyList<DeviceAction>(), up(Write))
    }

    @Test
    fun recordPlusPatternClearsPattern() {
        down(Record)
        assertEquals(listOf(ClearPattern), down(Pattern))
    }

    // bpm

    @Test
    fun bpmTapNextTempoPreset() {
        assertEquals(emptyList<DeviceAction>(), down(Bpm))
        assertEquals(listOf(NextTempoPreset), up(Bpm))
    }

    @Test
    fun bpmPlusNumberSetsVolumeWithoutChangingTempo() {
        down(Bpm)
        assertEquals(listOf(SetVolume(7)), down(key(7)))
        up(key(7))
        assertEquals(emptyList<DeviceAction>(), up(Bpm))
    }

    @Test
    fun bpmPlusKnobsSetSwingAndTempo() {
        down(Bpm)
        assertEquals(listOf(SetSwing(0.3f)), interpreter.knobTurned(Knob.A, 0.3f))
        assertEquals(listOf(SetTempo(0.8f)), interpreter.knobTurned(Knob.B, 0.8f))
        assertEquals(emptyList<DeviceAction>(), up(Bpm))
    }

    @Test
    fun soundPlusBpmShowsBattery() {
        down(Sound)
        assertEquals(listOf(ShowBattery), down(Bpm))
        assertEquals(emptyList<DeviceAction>(), up(Bpm))
    }

    @Test
    fun bpmPlusSoundAlsoShowsBattery() {
        down(Bpm)
        assertEquals(listOf(ShowBattery), down(Sound))
    }

    // record

    @Test
    fun recordAloneMonitorsInput() {
        assertEquals(listOf(MonitorInput(true)), down(Record))
        assertEquals(listOf(MonitorInput(false)), up(Record))
    }

    @Test
    fun recordPlusNumberRecordsUntilNumberReleased() {
        down(Record)
        assertEquals(listOf(StartRecording(5)), down(key(5)))
        assertEquals(listOf(NumberReleased(5), StopRecording), up(key(5)))
        assertEquals(listOf(MonitorInput(false)), up(Record))
    }

    @Test
    fun recordingAlsoStopsWhenRecordReleasedFirst() {
        down(Record)
        down(key(5))
        assertEquals(listOf(StopRecording, MonitorInput(false)), up(Record))
        assertEquals(listOf(NumberReleased(5)), up(key(5)))
    }

    // FX

    @Test
    fun fxTapCyclesKnobPage() {
        down(Fx)
        assertEquals(listOf(CycleKnobPage), up(Fx))
    }

    @Test
    fun fxPlusNumberPlaysEffectWhileHeld() {
        down(Fx)
        assertEquals(listOf(EffectOn(3)), down(key(3)))
        assertEquals(listOf(NumberReleased(3), EffectOff), up(key(3)))
        assertEquals(emptyList<DeviceAction>(), up(Fx))
    }

    @Test
    fun effectStopsWhenFxReleasedFirst() {
        down(Fx)
        down(key(16))
        assertEquals(listOf(EffectOff), up(Fx))
        assertEquals(listOf(NumberReleased(16)), up(key(16)))
    }

    // play / write

    @Test
    fun playTogglesOnPress() = assertEquals(listOf(TogglePlay), down(Play))

    @Test
    fun writeTapTogglesWriteMode() {
        down(Write)
        assertEquals(listOf(ToggleWrite), up(Write))
    }

    @Test
    fun writeHeldWithNumberIsLiveNoteNotToggle() {
        down(Write)
        assertEquals(listOf(LiveNote(6)), down(key(6)))
        up(key(6))
        assertEquals(emptyList<DeviceAction>(), up(Write))
    }

    @Test
    fun writeHeldWithKnobRecordsKnobNotToggle() {
        down(Write)
        assertEquals(listOf(RecordKnob(Knob.B, 0.2f)), interpreter.knobTurned(Knob.B, 0.2f))
        assertEquals(emptyList<DeviceAction>(), up(Write))
    }

    // Knobs and held steps

    @Test
    fun knobOnItsOwnIsTurned() =
        assertEquals(listOf(KnobTurned(Knob.A, 0.5f)), interpreter.knobTurned(Knob.A, 0.5f))

    @Test
    fun heldNumberPlusKnobEditsThatStep() {
        down(key(4))
        assertEquals(listOf(StepKnob(4, Knob.A, 0.1f)), interpreter.knobTurned(Knob.A, 0.1f))
    }

    @Test
    fun heldNumberPlusBpmRetriggersThatStep() {
        down(key(4))
        assertEquals(listOf(StepRetrigger(4)), down(Bpm))
        assertEquals(emptyList<DeviceAction>(), up(Bpm))
    }

    @Test
    fun heldKeysAreReported() {
        down(Sound)
        assertTrue(interpreter.isHeld(Sound))
        up(Sound)
        assertTrue(!interpreter.isHeld(Sound))
    }
}
