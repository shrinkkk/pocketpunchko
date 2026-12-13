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
import com.shrinkkk.pocketpunch.model.NoteMatch
import com.shrinkkk.pocketpunch.model.Pattern
import com.shrinkkk.pocketpunch.model.SlotKind
import com.shrinkkk.pocketpunch.model.Slots
import com.shrinkkk.pocketpunch.model.Sound
import com.shrinkkk.pocketpunch.model.SoundParams
import com.shrinkkk.pocketpunch.model.inSlot
import com.shrinkkk.pocketpunch.model.sameSound
import kotlin.math.roundToInt

/**
 * The device's behaviour: takes key and knob events, drives the engine through
 * [audio], and publishes what the screen and LEDs show through [onChange].
 * Call [tick] once per screen frame: it follows the playhead and notices held keys.
 *
 * Actions that later phases implement (sampling, effects, copying sounds)
 * already show their code on the screen but don't change anything yet.
 */
class DeviceController(
    private val audio: AudioPort,
    private val battery: BatteryGauge,
    private val onChange: (DeviceUiState) -> Unit,
    private val clock: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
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
    private var playPosition = -1f
    private val dirtyPatterns = (1..Pattern.COUNT).toMutableSet() // patterns the engine hasn't got yet
    private var chain = listOf(1)

    /** Drum slots play several of their sounds at once (on), or one at a time like the device. */
    var drumLayering = true
        private set

    /** Write mode: steps being held, by index, in the order pressed. */
    private val heldSteps = LinkedHashMap<Int, StepHold>()

    /** A step copied by holding it; new steps reuse it until another sound is played. */
    private var copiedNote: Note? = null

    /** Knob values recorded while write is held during playback. */
    private val recordedKnobs = HashMap<Knob, Float>()

    /** A step held in write mode; [key] says which of the slot's sounds it is about. */
    private class StepHold(val pressedAt: Long, val wasFilled: Boolean, var key: Int) {
        var edited = false
        var copied = false
        var showingLength = false
    }

    var uiState: DeviceUiState = render()
        private set

    /** Replaces every slot's sound; keys are slots 1–16. */
    fun loadSounds(loaded: Map<Int, Sound>) {
        sounds = loaded
        markAllPatternsDirty()
        audio.setTempo(bpm.toFloat())
        audio.setSwing(swing)
        showSelected()
        publish()
    }

    /** Everything worth saving. */
    fun snapshot(): DeviceSnapshot = DeviceSnapshot(
        sounds = sounds,
        patterns = patterns.toList(),
        chain = chain,
        bpm = bpm,
        swing = swing,
        masterVolume = masterVolume,
        selectedSlot = selectedSlot,
        lastKeys = Slots.all.map { lastKey[it] },
        page = page,
        drumLayering = drumLayering,
    )

    /** Puts a saved device back, stopped. Out-of-range values are clamped rather than trusted. */
    fun restore(saved: DeviceSnapshot) {
        if (playing) {
            playing = false
            audio.setPlaying(false)
            playStep = -1
        }
        sounds = saved.sounds.filterKeys { it in Slots.all }
        saved.patterns.take(Pattern.COUNT).forEachIndexed { index, restored -> patterns[index] = restored }
        chain = saved.chain.filter { it in 1..Pattern.COUNT }.take(MAX_CHAIN).ifEmpty { listOf(1) }
        pattern = chain.first()
        bpm = saved.bpm.coerceIn(MIN_BPM, MAX_BPM)
        swing = saved.swing.coerceIn(0f, 1f)
        masterVolume = saved.masterVolume.coerceIn(1, Slots.KEYS)
        selectedSlot = saved.selectedSlot.coerceIn(1, Slots.COUNT)
        saved.lastKeys.take(Slots.COUNT).forEachIndexed { index, key ->
            lastKey[index + 1] = key.coerceIn(1, Slots.KEYS)
        }
        page = saved.page
        drumLayering = saved.drumLayering
        writeMode = false
        heldSteps.clear()
        copiedNote = null
        markAllPatternsDirty()
        audio.setTempo(bpm.toFloat())
        audio.setSwing(swing)
        audio.setChain(chain)
        showSelected()
        publish()
    }

    fun setDrumLayering(on: Boolean) {
        if (drumLayering == on) return
        drumLayering = on
        markAllPatternsDirty()
        publish()
    }

    /** Follows the playhead, the playing pattern and long presses; cheap when nothing changed. */
    fun tick() {
        playPosition = audio.playingPosition()
        val step = if (playPosition < 0) -1 else playPosition.toInt() % Pattern.STEPS
        var changed = copyLongHeldSteps()
        val playingPattern = audio.playingPattern()
        if (playing && playingPattern in 1..Pattern.COUNT && playingPattern != pattern) {
            pattern = playingPattern // a chain moved on, or a newly picked pattern began
            heldSteps.clear()
            changed = true
        }
        if (step != playStep) {
            playStep = step
            if (step >= 0) applyRecordedKnobs(step)
            changed = true
        }
        if (changed) publish()
    }

    fun keyDown(key: DeviceKey) {
        interpreter.keyDown(key).forEach(::handle)
        publish()
    }

    fun keyUp(key: DeviceKey) {
        interpreter.keyUp(key).forEach(::handle)
        if (key == FunctionKey.Write) recordedKnobs.clear()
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
            is NumberPressed -> if (writeMode) pressStep(action.number - 1) else play(selectedSlot, action.number)
            is NumberReleased -> if (writeMode) releaseStep(action.number - 1)
            is SelectSound -> selectSound(action.slot)
            is KnobTurned -> turnKnob(action.knob, action.value)
            is StepKnob -> if (writeMode) {
                editStep(action.step - 1, action.knob, action.value)
            } else {
                turnKnob(action.knob, action.value)
            }
            is StepRetrigger -> if (writeMode) cycleRetrigger(action.step - 1)
            is LiveNote -> liveNote(action.number)
            is RecordKnob -> recordKnob(action.knob, action.value)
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
                markAllPatternsDirty()
                show("${action.level}", LcdBar.FromLeft(action.level.toFloat() / Slots.KEYS))
            }
            ShowBattery -> {
                batteryPending = true
                show("bAt")
            }

            TogglePlay -> {
                playing = !playing
                audio.setPlaying(playing)
                if (playing) pattern = chain.first() else playStep = -1
                show(patternCode(pattern))
            }
            ToggleWrite -> {
                writeMode = !writeMode
                heldSteps.clear()
                copiedNote = null
                if (writeMode) show("Edt") else showSelected()
            }

            is PatternPicked -> show(patternCode(action.pattern))
            is SelectPatterns -> selectPatterns(action.patterns)
            is CopyPattern -> {
                patterns[action.toPattern - 1] = currentPattern()
                dirtyPatterns += action.toPattern
                selectPatterns(listOf(action.toPattern))
                show("CPY")
            }
            ClearPattern -> {
                setPattern(Pattern())
                show("CLr")
            }

            // Shown now, implemented later: copying sounds and deleting/recording (11), effects (12).
            is CopySound, is CopySlice -> show("CPY")
            DeleteSound -> show("dEL")
            is MonitorInput -> if (action.on) show("rEC") else showSelected()
            is StartRecording, StopRecording -> Unit
            is EffectOn -> show("F${action.effect}")
            EffectOff -> showSelected()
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
            audio.play(slot, Playback.of(slot, key, sound, sound.params, masterVolume, chokeFor(slot, key)))
            pulse++
            copiedNote = null // a newly played sound is what new steps get now
        }
        show(soundCode(slot, key))
    }

    /** Plays a stored note as it will sound in the pattern. */
    private fun preview(note: Note) {
        val sound = sounds[note.slot] ?: return
        val choke = chokeFor(note.slot, note.key)
        audio.play(note.slot, Playback.of(note.slot, note.key, sound, note.applyTo(sound.params), masterVolume, choke))
        pulse++
    }

    private fun currentPattern(): Pattern = patterns[pattern - 1]

    // ---- What counts as "the same sound"

    /** Whether [slot]'s sounds can play together. */
    private fun layers(slot: Int): Boolean = drumLayering && Slots.kindOf(slot) == SlotKind.Drum

    /** The notes a new note of [slot]/[key] replaces, and a step press toggles. */
    private fun soundMatch(slot: Int, key: Int): NoteMatch = if (layers(slot)) sameSound(slot, key) else inSlot(slot)

    /** Layering drum sounds each get their own choke id; everything else chokes by slot. */
    private fun chokeFor(slot: Int, key: Int): Int =
        if (layers(slot)) slot * Slots.KEYS + key else Playback.CHOKE_BY_SLOT

    private fun setPattern(edited: Pattern) {
        patterns[pattern - 1] = edited
        dirtyPatterns += pattern
    }

    private fun markAllPatternsDirty() {
        dirtyPatterns += 1..Pattern.COUNT
    }

    /**
     * One pattern, or several in order as a chain (repeats allowed). Stopped: the
     * first becomes current at once. Playing: the engine switches when the bar ends.
     */
    private fun selectPatterns(order: List<Int>) {
        chain = order.take(MAX_CHAIN)
        audio.setChain(chain)
        if (!playing) {
            pattern = chain.first()
            heldSteps.clear()
        }
        show(patternCode(chain.first()))
    }

    // ---- Write mode: entering and editing steps (phases 6–7)

    /**
     * An empty step gets the last sound played (or the copied step) at once. A
     * step that already plays this sound is removed on release, unless it was
     * held to copy or edit it.
     */
    private fun pressStep(index: Int) {
        val slot = selectedSlot
        val sound = sounds[slot] ?: return
        val note = copiedNote?.takeIf { it.slot == slot } ?: Note.of(slot, lastKey[slot], sound.params)
        val match = soundMatch(slot, note.key)
        val filled = currentPattern().noteAt(index, match) != null
        if (!filled) setPattern(currentPattern().place(index, note, match))
        heldSteps[index] = StepHold(clock(), wasFilled = filled, key = note.key)
    }

    private fun releaseStep(index: Int) {
        val hold = heldSteps.remove(index) ?: return
        if (hold.wasFilled && !hold.edited && !hold.copied) {
            setPattern(currentPattern().remove(index, soundMatch(selectedSlot, hold.key)))
        }
    }

    /** The note a held step is about, if it is still there. */
    private fun heldNoteAt(index: Int, hold: StepHold): Note? =
        currentPattern().noteAt(index, soundMatch(selectedSlot, hold.key))

    /** Holding a step for a moment copies it: CPY, and new steps reuse it. */
    private fun copyLongHeldSteps(): Boolean {
        var copiedAny = false
        for ((index, hold) in heldSteps) {
            if (hold.copied || clock() - hold.pressedAt < HOLD_TO_COPY_MS) continue
            val note = heldNoteAt(index, hold) ?: continue
            hold.copied = true
            copiedNote = note
            show("CPY")
            copiedAny = true
        }
        return copiedAny
    }

    /**
     * Held step + knob. Melodic: A pitch, B length in steps (shown as hex, L 0 = one
     * step … L F = sixteen). Drum: A picks the slice; B does nothing.
     */
    private fun editStep(index: Int, knob: Knob, value: Float) {
        val hold = heldSteps[index] ?: return
        val slot = selectedSlot
        val note = heldNoteAt(index, hold) ?: return
        val match = soundMatch(slot, hold.key)
        hold.edited = true
        when (Slots.kindOf(slot)) {
            SlotKind.Melodic -> when (knob) {
                Knob.A -> {
                    setPattern(currentPattern().editNotes(index, match) { it.copy(pitch = value) })
                    show("Ptc", LcdBar.FromCentre(value * 2 - 1))
                }
                Knob.B -> {
                    val steps = 1 + (value * (Pattern.STEPS - 1)).roundToInt()
                    setPattern(currentPattern().editNotes(index, match) { it.copy(lengthSteps = steps) })
                    hold.showingLength = true
                    show("L ${(steps - 1).toString(HEX).uppercase()}")
                }
            }
            SlotKind.Drum -> if (knob == Knob.A) {
                val key = 1 + (value * (Slots.KEYS - 1)).roundToInt()
                if (key != note.key) {
                    val moved = note.copy(key = key)
                    setPattern(currentPattern().remove(index, match).place(index, moved, soundMatch(slot, key)))
                    hold.key = key
                    lastKey[slot] = key // keep showing the steps of the sound being edited
                    if (!playing) preview(moved)
                }
                show(soundCode(slot, key))
            }
        }
    }

    /** Held step + bpm: hit the note 1, 2, 3, 4, 6 or 8 times within its step. */
    private fun cycleRetrigger(index: Int) {
        val hold = heldSteps[index] ?: return
        val note = heldNoteAt(index, hold) ?: return
        hold.edited = true
        val next = RETRIGGERS[(RETRIGGERS.indexOf(note.retrigger) + 1) % RETRIGGERS.size]
        setPattern(currentPattern().editNotes(index, soundMatch(selectedSlot, hold.key)) { it.copy(retrigger = next) })
        show("tr$next")
    }

    /** The held step's note for the selected sound, if any (the last one pressed). */
    private fun heldNote(): Note? = heldSteps.entries.lastOrNull()?.let { heldNoteAt(it.key, it.value) }

    // ---- Recording while playing (phase 8)

    /**
     * write held + key: plays the sound and puts it on the nearest step. If that
     * step is the next one, the sequencer plays it a moment later instead.
     */
    private fun liveNote(key: Int) {
        val slot = selectedSlot
        val sound = sounds[slot] ?: return
        if (!playing || playPosition < 0) {
            play(slot, key)
            return
        }
        val current = playPosition.toInt() % Pattern.STEPS
        val nearest = playPosition.roundToInt() % Pattern.STEPS
        if (nearest == current) {
            play(slot, key)
        } else {
            lastKey[slot] = key
            show(soundCode(slot, key))
        }
        setPattern(currentPattern().place(nearest, Note.of(slot, key, sound.params), soundMatch(slot, key)))
    }

    /** write held + knob while playing: the value goes into every step that passes. */
    private fun recordKnob(knob: Knob, value: Float) {
        turnKnob(knob, value)
        if (!playing || page == KnobPage.Trim) return // trim can't be recorded
        recordedKnobs[knob] = value
        if (playStep >= 0) applyRecordedKnobs(playStep)
    }

    private fun applyRecordedKnobs(step: Int) {
        if (recordedKnobs.isEmpty() || !playing || !interpreter.isHeld(FunctionKey.Write)) return
        var edited = currentPattern()
        for ((knob, value) in recordedKnobs) {
            edited = edited.editNotes(step, inSlot(selectedSlot)) { it.withKnob(page, knob, value) }
        }
        setPattern(edited)
    }

    private fun Note.withKnob(page: KnobPage, knob: Knob, value: Float): Note = when (page) {
        KnobPage.Tone -> if (knob == Knob.A) copy(pitch = value) else copy(volume = value)
        KnobPage.Filter -> if (knob == Knob.A) copy(filter = value) else copy(resonance = value)
        KnobPage.Trim -> this
    }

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
        markAllPatternsDirty() // trim isn't stored in notes, so patterns follow it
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
        for (index in dirtyPatterns) {
            audio.setPattern(index, PatternCompiler.compile(patterns[index - 1], sounds, masterVolume, ::chokeFor))
        }
        dirtyPatterns.clear()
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
        if (writeMode) heldNote()?.let { note -> stepKnobPosition(note, knob)?.let { return it } }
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

    /** Knob positions while a step is held in write mode; null leaves the knob to its page. */
    private fun stepKnobPosition(note: Note, knob: Knob): Float? = when (Slots.kindOf(note.slot)) {
        SlotKind.Melodic -> when (knob) {
            Knob.A -> note.pitch
            Knob.B -> if (note.lengthSteps == 0) 1f else (note.lengthSteps - 1f) / (Pattern.STEPS - 1)
        }
        SlotKind.Drum -> if (knob == Knob.A) (note.key - 1f) / (Slots.KEYS - 1) else null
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
            // Holding pattern: patterns with notes lit, the current one blinking.
            interpreter.isHeld(FunctionKey.Pattern) -> (1..Pattern.COUNT).forEach { index ->
                leds[NumberKey(index)] = when {
                    index == pattern -> LedState.Blink
                    patterns[index - 1] != EMPTY_PATTERN -> LedState.On
                    else -> LedState.Off
                }
            }
            else -> {
                // Write mode: the steps that play the selected sound, or, while a note's
                // length is being set, the steps it spans.
                if (writeMode) litSteps().forEach { leds[NumberKey(it + 1)] = LedState.On }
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

    private fun litSteps(): Iterable<Int> {
        val sameSteps = currentPattern().stepsWith(soundMatch(selectedSlot, lastKey[selectedSlot]))
        val (index, hold) = heldSteps.entries.lastOrNull()?.toPair() ?: return sameSteps
        val length = heldNoteAt(index, hold)?.lengthSteps ?: 0
        if (!hold.showingLength || length == 0) return sameSteps
        return index until minOf(Pattern.STEPS, index + length)
    }

    private companion object {
        const val MIN_BPM = 60
        const val MAX_BPM = 240
        const val PERCENT = 100
        const val LOW_PASS_END = 0.45f
        const val HIGH_PASS_START = 0.55f
        const val NANOS_PER_MILLI = 1_000_000L
        const val HOLD_TO_COPY_MS = 400L
        const val HEX = 16
        val RETRIGGERS = listOf(1, 2, 3, 4, 6, 8)
        const val MAX_CHAIN = 128
        val EMPTY_PATTERN = Pattern()

        fun soundCode(slot: Int, key: Int) = "$slot${key.toString().padStart(2, '0')}"

        fun patternCode(pattern: Int) = "P${pattern.toString().padStart(2, '0')}"
    }
}
