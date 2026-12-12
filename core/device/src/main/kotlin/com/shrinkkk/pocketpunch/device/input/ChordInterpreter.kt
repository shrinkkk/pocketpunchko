package com.shrinkkk.pocketpunch.device.input

import com.shrinkkk.pocketpunch.device.DeviceKey
import com.shrinkkk.pocketpunch.device.FunctionKey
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

/**
 * Turns key presses, releases and knob turns into [DeviceAction]s, following the
 * device's key combinations. Knows nothing about sounds or patterns; the caller
 * decides what each action does.
 *
 * Keys whose meaning depends on what else is pressed (bpm, FX, write) act on
 * release, and only if they were tapped on their own.
 */
class ChordInterpreter {
    private val held = LinkedHashSet<DeviceKey>()
    private val tapCandidates = HashSet<FunctionKey>()
    private val patternPicks = mutableListOf<Int>()
    private val soundCopyKeys = mutableListOf<Int>()
    private var copyingSound = false
    private var recordingSlot: Int? = null
    private var monitoring = false
    private var effectKey: Int? = null

    fun isHeld(key: DeviceKey): Boolean = key in held

    fun keyDown(key: DeviceKey): List<DeviceAction> {
        if (key in held) return emptyList()
        tapCandidates.clear() // anything held is now part of a combination, not a tap
        val actions = when (key) {
            is NumberKey -> numberDown(key.number)
            is FunctionKey -> functionDown(key)
        }
        if (key is FunctionKey && held.isEmpty()) tapCandidates += key
        held += key
        return actions
    }

    fun keyUp(key: DeviceKey): List<DeviceAction> {
        if (!held.remove(key)) return emptyList()
        val wasTap = tapCandidates.remove(key)
        return when (key) {
            is NumberKey -> numberUp(key.number)
            is FunctionKey -> functionUp(key, wasTap)
        }
    }

    fun knobTurned(knob: Knob, value: Float): List<DeviceAction> {
        tapCandidates.clear()
        val step = held.firstNotNullOfOrNull { (it as? NumberKey)?.number }
        val action = when {
            Bpm in held -> if (knob == Knob.A) SetSwing(value) else SetTempo(value)
            Write in held -> RecordKnob(knob, value)
            step != null -> StepKnob(step, knob, value)
            else -> KnobTurned(knob, value)
        }
        return listOf(action)
    }

    private fun numberDown(n: Int): List<DeviceAction> = when {
        Write in held && Sound in held -> {
            soundCopyKeys += n
            emptyList()
        }
        Write in held && Pattern in held -> listOf(CopyPattern(n))
        Sound in held -> listOf(SelectSound(n))
        Pattern in held -> {
            patternPicks += n
            listOf(PatternPicked(n))
        }
        Bpm in held -> listOf(SetVolume(n))
        Record in held -> {
            recordingSlot = n
            listOf(StartRecording(n))
        }
        Fx in held -> {
            effectKey = n
            listOf(EffectOn(n))
        }
        Write in held -> listOf(LiveNote(n))
        else -> listOf(NumberPressed(n))
    }

    private fun functionDown(key: FunctionKey): List<DeviceAction> {
        val step = held.firstNotNullOfOrNull { (it as? NumberKey)?.number }
        val dataTransfer = Write in held && Sound in held // write + sound + play/record: cable transfer, not supported
        return when (key) {
            Play -> if (dataTransfer) emptyList() else listOf(TogglePlay)
            Record -> when {
                dataTransfer -> emptyList()
                else -> {
                    monitoring = true
                    listOf(MonitorInput(true))
                }
            }
            Sound -> when {
                Record in held -> listOf(DeleteSound)
                Bpm in held -> listOf(ShowBattery)
                Write in held -> {
                    copyingSound = true
                    soundCopyKeys.clear()
                    emptyList()
                }
                else -> emptyList()
            }
            Pattern -> if (Record in held) listOf(ClearPattern) else emptyList()
            Bpm -> when {
                Sound in held -> listOf(ShowBattery)
                step != null -> listOf(StepRetrigger(step))
                else -> emptyList()
            }
            Fx, Write -> emptyList()
        }
    }

    private fun numberUp(n: Int): List<DeviceAction> {
        val actions = mutableListOf<DeviceAction>(NumberReleased(n))
        if (n == recordingSlot) stopRecording()?.let { actions += it }
        if (n == effectKey) {
            effectKey = null
            actions += EffectOff
        }
        return actions
    }

    private fun functionUp(key: FunctionKey, wasTap: Boolean): List<DeviceAction> {
        val actions = mutableListOf<DeviceAction>()
        fun add(action: DeviceAction?) {
            if (action != null) actions += action
        }
        when (key) {
            Bpm -> if (wasTap) add(NextTempoPreset)
            Fx -> {
                if (wasTap) add(CycleKnobPage)
                if (effectKey != null) {
                    effectKey = null
                    add(EffectOff)
                }
            }
            Write -> {
                if (wasTap) add(ToggleWrite)
                add(finishSoundCopy())
            }
            Sound -> add(finishSoundCopy())
            Pattern -> if (patternPicks.isNotEmpty()) {
                add(SelectPatterns(patternPicks.toList()))
                patternPicks.clear()
            }
            Record -> {
                add(stopRecording())
                if (monitoring) {
                    monitoring = false
                    add(MonitorInput(false))
                }
            }
            Play -> Unit
        }
        return actions
    }

    private fun stopRecording(): DeviceAction? {
        if (recordingSlot == null) return null
        recordingSlot = null
        return StopRecording
    }

    /**
     * write + sound, then keys: one key copies the sound to that slot; a drum
     * slot followed by a key copies the last-played slice to that position.
     */
    private fun finishSoundCopy(): DeviceAction? {
        if (!copyingSound) return null
        copyingSound = false
        val keys = soundCopyKeys.toList()
        soundCopyKeys.clear()
        return when {
            keys.size >= 2 && keys[0] >= FIRST_DRUM_SLOT -> CopySlice(toSlot = keys[0], toKey = keys[1])
            keys.isNotEmpty() -> CopySound(toSlot = keys[0])
            else -> null
        }
    }

    private companion object {
        const val FIRST_DRUM_SLOT = 9
    }
}
