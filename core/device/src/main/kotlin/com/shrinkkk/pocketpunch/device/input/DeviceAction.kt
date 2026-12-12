package com.shrinkkk.pocketpunch.device.input

import com.shrinkkk.pocketpunch.device.Knob

/** What a key press, release or knob turn means once combinations are taken into account. */
sealed interface DeviceAction {
    // Number keys on their own: play a sound, or edit a step in write mode.
    data class NumberPressed(val number: Int) : DeviceAction
    data class NumberReleased(val number: Int) : DeviceAction

    // sound
    data class SelectSound(val slot: Int) : DeviceAction
    data object DeleteSound : DeviceAction
    data class CopySound(val toSlot: Int) : DeviceAction
    data class CopySlice(val toSlot: Int, val toKey: Int) : DeviceAction

    // pattern
    data class PatternPicked(val pattern: Int) : DeviceAction
    /** One pattern selects it; several make a chain, in the order pressed. */
    data class SelectPatterns(val patterns: List<Int>) : DeviceAction
    data class CopyPattern(val toPattern: Int) : DeviceAction
    data object ClearPattern : DeviceAction

    // bpm
    data object NextTempoPreset : DeviceAction
    data class SetSwing(val value: Float) : DeviceAction
    data class SetTempo(val value: Float) : DeviceAction
    data class SetVolume(val level: Int) : DeviceAction
    data object ShowBattery : DeviceAction

    // record
    data class MonitorInput(val on: Boolean) : DeviceAction
    data class StartRecording(val slot: Int) : DeviceAction
    data object StopRecording : DeviceAction

    // FX
    data object CycleKnobPage : DeviceAction
    data class EffectOn(val effect: Int) : DeviceAction
    data object EffectOff : DeviceAction

    // play / write
    data object TogglePlay : DeviceAction
    data object ToggleWrite : DeviceAction
    /** write held while a number is pressed: punch a note into the playing pattern. */
    data class LiveNote(val number: Int) : DeviceAction
    /** write held while a knob turns: record the value into the playing pattern. */
    data class RecordKnob(val knob: Knob, val value: Float) : DeviceAction

    // Knobs
    data class KnobTurned(val knob: Knob, val value: Float) : DeviceAction
    /** A knob turned while a number key is held (step editing in write mode). */
    data class StepKnob(val step: Int, val knob: Knob, val value: Float) : DeviceAction
    /** bpm pressed while a number key is held (retrigger in write mode). */
    data class StepRetrigger(val step: Int) : DeviceAction
}
