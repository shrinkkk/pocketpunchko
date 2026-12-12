package com.shrinkkk.pocketpunch.device

/** A snapshot of everything visible on the device: screen, LEDs and knob positions. */
data class DeviceUiState(
    val lcd: LcdState = LcdState(),
    val leds: Map<DeviceKey, LedState> = emptyMap(),
    val knobA: Float = KNOB_CENTRE,
    val knobB: Float = KNOB_CENTRE,
) {
    fun ledFor(key: DeviceKey): LedState = leds[key] ?: LedState.Off

    fun knobValue(knob: Knob): Float = when (knob) {
        Knob.A -> knobA
        Knob.B -> knobB
    }

    companion object {
        const val KNOB_CENTRE = 0.5f
    }
}
