package com.shrinkkk.pocketpunch.device

import com.shrinkkk.pocketpunch.device.input.ChordInterpreter
import com.shrinkkk.pocketpunch.device.input.DeviceAction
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
import com.shrinkkk.pocketpunch.model.Note
import com.shrinkkk.pocketpunch.model.Pattern
import com.shrinkkk.pocketpunch.model.SlotKind
import com.shrinkkk.pocketpunch.model.Slots
import com.shrinkkk.pocketpunch.model.Sound
import com.shrinkkk.pocketpunch.model.SoundParams
import kotlin.math.roundToInt

/**
 * The device's behaviour: takes key and knob events, drives the engine through
 * [audio], and publishes what the screen and LEDs show through [onChange].
 * Call [tick] once per screen frame so the playhead can be shown.
 *
 * Actions that later phases implement (sampling, effects, copying, chains)
 * already show their code on the screen but don't change anything yet.
 */
class DeviceController(
    private val audio: AudioPort,
    private val battery: BatteryGauge,
    private val onChange: (DeviceUiState) -> Unit,
) {
    private val interpreter = ChordInterpreter()
    private var sounds: Map<Int, Sound> = emptyMap()
    private var selectedSlot = 1
    private val lastKey = IntArray(Slots.COUNT + 1) { 1 } // last key played per slot, indexed by slot
    private var page = KnobPage.Tone
    private var writeMode = false
    private var playing = false
    private var bpm = TempoPreset.Disco.bpm
    private var swing = 0f
    private var masterVolume = Playback.UNITY_VOLUME
    private var pattern = 1
    private var readout = ""
    private var bar: LcdBar = LcdBar.Hidden
    private var pulse = 0
    private var batteryPending = false
    private val patterns = MutableList(Pattern.COUNT) { Pattern() }
    private var playStep = -1
    private var patternDirty = true

    var uiState: DeviceUiState = render()
        private set

    /** Replaces every slot's sound; keys are slots 1–16. */
    fun loadSounds(loaded: Map<Int, Sound>) {
        sounds = loaded
        patternDirty = true
        audio.setTempo(bpm.toFloat())
        audio.setSwing(swing)
        showSelected()
        publish()
    }

    /** Follows the engine's playhead; cheap when nothing changed. */
    fun tick() {
        val step = audio.playingStep()
        if (step != playStep) {
            playStep = step
            publish()
        }
    }

    fun keyDown(key: DeviceKey) {
        interpreter.keyDown(key).forEach(::handle)
        publish()
    }

    fun keyUp(key: DeviceKey) {
        interpreter.keyUp(key).forEach(::handle)
        if (batteryPending && (key == FunctionKey.Sound || key == FunctionKey.Bpm)) {
            batteryPending = false
            show("${battery.percent()}")
        }
        publish()
    }

    fun knobTurned(knob: Knob, value: Float) {
        interpreter.knobTurned(knob, value).forEach(::handle)
        publish()
    }

    private fun handle(action: DeviceAction) {
        when (action) {
            is NumberPressed -> if (writeMode) toggleStep(action.number - 1) else play(selectedSlot, action.number)
            is NumberReleased -> Unit
            is SelectSound -> selectSound(action.slot)
            is KnobTurned -> turnKnob(action.knob, action.value)
            is StepKnob -> if (!writeMode) turnKnob(action.knob, action.value) // step editing: phase 7
            CycleKnobPage -> {
                page = page.next()
                show(page.code)
            }

            NextTempoPreset -> nextTempo()
            is SetSwing -> {
                swing = action.value
                audio.setSwing(swing)
                show("${(swing * PERCENT).roundToInt()}", LcdBar.FromLeft(swing))
            }
            is SetTempo -> {
                bpm = (MIN_BPM + action.value * (MAX_BPM - MIN_BPM)).roundToInt()
                audio.setTempo(bpm.toFloat())
                show("$bpm")
            }
            is SetVolume -> {
                masterVolume = action.level
                patternDirty = true
                show("${action.level}", LcdBar.FromLeft(action.level.toFloat() / Slots.KEYS))
            }
            ShowBattery -> {
                batteryPending = true
                show("bAt")
            }

            TogglePlay -> {
                playing = !playing
                audio.setPlaying(playing)
                if (!playing) playStep = -1
                show(patternCode(pattern))
            }
            ToggleWrite -> {
                writeMode = !writeMode
                if (writeMode) show("Edt") else showSelected()
            }

            is PatternPicked -> show(patternCode(action.pattern))
            is SelectPatterns -> {
                pattern = action.patterns.first() // chains play in phase 9
                patternDirty = true
                show(patternCode(pattern))
            }

            // Shown now, implemented later: copy/clear (9, 11), delete and recording (11), effects (12).
            is CopySound, is CopySlice, is CopyPattern -> show("CPY")
            ClearPattern -> show("CLr")
            DeleteSound -> show("dEL")
            is MonitorInput -> if (action.on) show("rEC") else showSelected()
            is StartRecording, StopRecording -> Unit
            is EffectOn -> show("F${action.effect}")
            EffectOff -> showSelected()
            is LiveNote, is RecordKnob, is StepRetrigger -> Unit // phases 7–8
        }
    }

    /** First tap selects and plays; tapping a selected drum slot again steps to its next sound. */
    private fun selectSound(slot: Int) {
        if (slot == selectedSlot && Slots.kindOf(slot) == SlotKind.Drum && slot in sounds) {
            lastKey[slot] = lastKey[slot] % Slots.KEYS + 1
        }
        selectedSlot = slot
        play(slot, lastKey[slot])
    }

    private fun play(slot: Int, key: Int) {
        val sound = sounds[slot]
        if (sound != null) {
            lastKey[slot] = key
            audio.play(slot, Playback.of(slot, key, sound, sound.params, masterVolume))
            pulse++
        }
        show(soundCode(slot, key))
    }

    /**
     * Write mode: the step gets the last sound played, with its current tone and
     * filter settings. Pressing a step that already plays this sound removes it.
     */
    private fun toggleStep(index: Int) {
        val slot = selectedSlot
        val sound = sounds[slot] ?: return
        patterns[pattern - 1] = currentPattern().toggle(index, Note.of(slot, lastKey[slot], sound.params))
        patternDirty = true
    }

    private fun currentPattern(): Pattern = patterns[pattern - 1]

    private fun turnKnob(knob: Knob, value: Float) {
        when (page) {
            KnobPage.Tone -> when (knob) {
                Knob.A -> {
                    updateParams { copy(pitch = value) }
                    show("Ptc", LcdBar.FromCentre(value * 2 - 1))
                }
                Knob.B -> {
                    updateParams { copy(volume = value) }
                    show("vol", LcdBar.FromLeft(value))
                }
            }
            KnobPage.Filter -> when (knob) {
                Knob.A -> {
                    updateParams { copy(filter = value) }
                    showFilter(value)
                }
                Knob.B -> {
                    updateParams { copy(resonance = value) }
                    show("rES", LcdBar.Spread(value))
                }
            }
            KnobPage.Trim -> trim(knob, value)
        }
    }

    /** Trim only works while stopped. Melodic sounds trim the whole sound; drums trim the last-played slice. */
    private fun trim(knob: Knob, value: Float) {
        if (playing) return
        val slot = selectedSlot
        val sound = sounds[slot] ?: return
        val trimmed = when (Slots.kindOf(slot)) {
            SlotKind.Melodic -> sound.copy(
                params = when (knob) {
                    Knob.A -> sound.params.copy(trimStart = value)
                    Knob.B -> sound.params.copy(trimLength = value)
                },
            )
            SlotKind.Drum -> sound.withTrimmedSlice(lastKey[slot] - 1, knob, value)
        }
        sounds = sounds + (slot to trimmed)
        patternDirty = true // trim isn't stored in notes, so the pattern follows it
        if (knob == Knob.A) play(slot, lastKey[slot]) // hear where the sound now starts
        show(KnobPage.Trim.code, trimBar(trimmed, lastKey[slot] - 1))
    }

    private fun Sound.withTrimmedSlice(index: Int, knob: Knob, value: Float): Sound {
        val slice = slices.getOrNull(index) ?: return this
        val newSlice = when (knob) {
            Knob.A -> {
                val start = (value * lengthFrames).toInt().coerceIn(0, lengthFrames - 1)
                slice.copy(start = start, length = slice.length.coerceAtMost(lengthFrames - start))
            }
            Knob.B -> slice.copy(length = (value * (lengthFrames - slice.start)).toInt().coerceAtLeast(1))
        }
        return copy(slices = slices.toMutableList().also { it[index] = newSlice })
    }

    private fun trimBar(sound: Sound, sliceIndex: Int): LcdBar {
        val slice = sound.slices.getOrNull(sliceIndex)
        if (slice != null) {
            val total = sound.lengthFrames.toFloat()
            return LcdBar.Range(slice.start / total, slice.length / total)
        }
        val start = sound.params.trimStart
        return LcdBar.Range(start, (1 - start) * sound.params.trimLength)
    }

    /** Knob A runs low-pass (left) → no filter (middle) → high-pass (right). */
    private fun showFilter(value: Float) = when {
        value < LOW_PASS_END -> show("LPF", LcdBar.FromLeft(value / LOW_PASS_END))
        value > HIGH_PASS_START -> show("HPF", LcdBar.FromRight(1 - (value - HIGH_PASS_START) / (1 - HIGH_PASS_START)))
        else -> show("noF")
    }

    private fun updateParams(transform: SoundParams.() -> SoundParams) {
        val sound = sounds[selectedSlot] ?: return
        sounds = sounds + (selectedSlot to sound.copy(params = sound.params.transform()))
    }

    private fun nextTempo() {
        val presets = TempoPreset.entries
        val current = presets.indexOfFirst { it.bpm == bpm }
        bpm = presets[(current + 1) % presets.size].bpm // not on a preset (-1) → first preset
        audio.setTempo(bpm.toFloat())
        show("$bpm")
    }

    private fun showSelected() = show(soundCode(selectedSlot, lastKey[selectedSlot]))

    private fun show(text: String, newBar: LcdBar = LcdBar.Hidden) {
        readout = text
        bar = newBar
    }

    private fun publish() {
        if (patternDirty) {
            patternDirty = false
            audio.setPattern(PatternCompiler.compile(currentPattern(), sounds, masterVolume))
        }
        uiState = render()
        onChange(uiState)
    }

    private fun render() = DeviceUiState(
        lcd = LcdState(
            text = readout,
            tempoName = TempoPreset.entries.firstOrNull { it.bpm == bpm }?.label,
            playing = playing,
            writeMode = writeMode,
            pageIcon = page.icon,
            bar = bar,
            stepMarker = playStep.takeIf { it >= 0 },
            pulse = pulse,
        ),
        leds = leds(),
        knobA = knobPosition(Knob.A),
        knobB = knobPosition(Knob.B),
    )

    /**
     * On-screen knobs aren't physical, so each one shows the stored value of
     * whatever it controls right now: switching page or sound moves it there.
     */
    private fun knobPosition(knob: Knob): Float {
        if (interpreter.isHeld(FunctionKey.Bpm)) {
            return if (knob == Knob.A) swing else (bpm - MIN_BPM).toFloat() / (MAX_BPM - MIN_BPM)
        }
        val sound = sounds[selectedSlot]
        val params = sound?.params ?: SoundParams()
        return when (page) {
            KnobPage.Tone -> if (knob == Knob.A) params.pitch else params.volume
            KnobPage.Filter -> if (knob == Knob.A) params.filter else params.resonance
            KnobPage.Trim -> {
                val slice = sound?.slices?.getOrNull(lastKey[selectedSlot] - 1)
                when {
                    sound == null || slice == null -> if (knob == Knob.A) params.trimStart else params.trimLength
                    knob == Knob.A -> slice.start.toFloat() / sound.lengthFrames
                    else -> slice.length.toFloat() / (sound.lengthFrames - slice.start)
                }
            }
        }
    }

    private fun leds(): Map<DeviceKey, LedState> {
        val leds = HashMap<DeviceKey, LedState>()
        FunctionKey.entries.filter(interpreter::isHeld).forEach { leds[it] = LedState.On }
        when {
            // Holding sound: filled slots lit, the selected one blinking.
            interpreter.isHeld(FunctionKey.Sound) -> Slots.all.forEach { slot ->
                leds[NumberKey(slot)] = when {
                    slot == selectedSlot -> LedState.Blink
                    slot in sounds -> LedState.On
                    else -> LedState.Off
                }
            }
            interpreter.isHeld(FunctionKey.Pattern) -> leds[NumberKey(pattern)] = LedState.Blink
            else -> {
                // Write mode: the steps that play the selected sound.
                if (writeMode) {
                    currentPattern().stepsWith(selectedSlot).forEach { leds[NumberKey(it + 1)] = LedState.On }
                }
                // Playhead: lights the current step, or darkens it if already lit.
                if (playStep >= 0) {
                    val key = NumberKey(playStep + 1)
                    leds[key] = if (leds[key] == LedState.On) LedState.Off else LedState.On
                }
                NumberKey.all.filter(interpreter::isHeld).forEach { leds[it] = LedState.On }
            }
        }
        return leds
    }

    private companion object {
        const val MIN_BPM = 60
        const val MAX_BPM = 240
        const val PERCENT = 100
        const val LOW_PASS_END = 0.45f
        const val HIGH_PASS_START = 0.55f

        fun soundCode(slot: Int, key: Int) = "$slot${key.toString().padStart(2, '0')}"

        fun patternCode(pattern: Int) = "P${pattern.toString().padStart(2, '0')}"
    }
}
