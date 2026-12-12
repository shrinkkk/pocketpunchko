package com.shrinkkk.pocketpunch.playtest

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.shrinkkk.pocketpunch.device.DeviceKey
import com.shrinkkk.pocketpunch.device.DeviceUiState
import com.shrinkkk.pocketpunch.device.FunctionKey
import com.shrinkkk.pocketpunch.device.Knob
import com.shrinkkk.pocketpunch.device.LcdBar
import com.shrinkkk.pocketpunch.device.LcdState
import com.shrinkkk.pocketpunch.device.LedState
import com.shrinkkk.pocketpunch.device.NumberKey
import com.shrinkkk.pocketpunch.device.PageIcon
import com.shrinkkk.pocketpunch.engine.AudioEngine
import com.shrinkkk.pocketpunch.kit.KitSlot

/**
 * Temporary wiring so phases 1–2 can be tried on the phone; replaced by the
 * real device logic in phases 3–4.
 *
 * sound: next starter-kit slot. 1–16: play it (notes on melodic slots, slices
 * on drum slots). Knob A: pitch ±12 semitones. Knob B: volume. write, play and
 * FX only toggle their screen icons for now.
 */
class PlayTestController(private val engine: AudioEngine) {
    var uiState by mutableStateOf(
        DeviceUiState(lcd = LcdState(text = LOADING_TEXT, tempoName = TEMPO_NAME)),
    )
        private set

    private var kit: List<KitSlot> = emptyList()
    private var selected = 0

    fun onKitLoaded(slots: List<KitSlot>) {
        kit = slots
        showSelectedSlot()
    }

    fun onKeyDown(key: DeviceKey) {
        when (key) {
            is NumberKey -> play(key.number)
            FunctionKey.Sound -> selectNextSlot()
            FunctionKey.Write -> updateLcd { copy(writeMode = !writeMode) }
            FunctionKey.Play -> updateLcd { copy(playing = !playing) }
            FunctionKey.Fx -> updateLcd { copy(pageIcon = nextPageIcon(pageIcon)) }
            FunctionKey.Pattern, FunctionKey.Bpm, FunctionKey.Record -> Unit
        }
        setLed(key, LedState.On)
    }

    fun onKeyUp(key: DeviceKey) = setLed(key, restingLed(key))

    fun onKnobChange(knob: Knob, value: Float) {
        uiState = when (knob) {
            Knob.A -> uiState.copy(
                knobA = value,
                lcd = uiState.lcd.copy(text = "Ptc", bar = LcdBar.FromCentre(value * 2 - 1)),
            )
            Knob.B -> uiState.copy(
                knobB = value,
                lcd = uiState.lcd.copy(text = "vol", bar = LcdBar.FromLeft(value)),
            )
        }
    }

    private fun play(number: Int) {
        val slot = kit.getOrNull(selected) ?: return
        val pitch = (uiState.knobA * 2 - 1) * PITCH_RANGE_SEMITONES
        val gain = uiState.knobB * MAX_GAIN
        val readout = when (slot) {
            is KitSlot.Melodic -> {
                // Chromatic: each key is a half step above the one before.
                engine.trigger(slot.index, semitones = number - 1 + pitch, gain = gain)
                "${slot.index + 1}"
            }
            is KitSlot.Drum -> {
                val slice = slot.slices[number - 1]
                engine.trigger(slot.index, slice.start, slice.length, pitch, gain)
                "${slot.index + 1}${number.toString().padStart(2, '0')}"
            }
        }
        updateLcd { copy(text = readout, bar = LcdBar.Hidden, pulse = pulse + 1) }
    }

    private fun selectNextSlot() {
        if (kit.isEmpty()) return
        selected = (selected + 1) % kit.size
        showSelectedSlot()
    }

    private fun showSelectedSlot() {
        val slot = kit.getOrNull(selected) ?: return
        val leds = uiState.leds.filterKeys { it !is NumberKey } + (NumberKey(slot.index + 1) to LedState.Blink)
        uiState = uiState.copy(
            lcd = uiState.lcd.copy(text = "${slot.index + 1}", bar = LcdBar.Hidden),
            leds = leds,
        )
    }

    private fun restingLed(key: DeviceKey): LedState {
        val selectedKey = kit.getOrNull(selected)?.let { NumberKey(it.index + 1) }
        return if (key == selectedKey) LedState.Blink else LedState.Off
    }

    private fun setLed(key: DeviceKey, state: LedState) {
        uiState = uiState.copy(leds = uiState.leds + (key to state))
    }

    private fun nextPageIcon(icon: PageIcon): PageIcon =
        PageIcon.entries[(icon.ordinal + 1) % PageIcon.entries.size]

    private fun updateLcd(transform: LcdState.() -> LcdState) {
        uiState = uiState.copy(lcd = uiState.lcd.transform())
    }

    private companion object {
        const val LOADING_TEXT = "----"
        const val TEMPO_NAME = "DISCO"
        const val PITCH_RANGE_SEMITONES = 12f
        const val MAX_GAIN = 1.6f
    }
}
