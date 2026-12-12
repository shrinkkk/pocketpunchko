package com.shrinkkk.pocketpunch.model

/** A region of a sound's audio, in frames. */
data class Slice(val start: Int, val length: Int)

/**
 * The knob settings of one sound, each 0..1 as the knob sits.
 * Pitch and filter are centred at 0.5 (no change).
 */
data class SoundParams(
    val pitch: Float = CENTRE,
    val volume: Float = CENTRE,
    val filter: Float = CENTRE,
    val resonance: Float = 0f,
    val trimStart: Float = 0f,
    val trimLength: Float = 1f,
) {
    companion object {
        const val CENTRE = 0.5f
    }
}

/**
 * A recorded sound in one slot. Drum sounds carry their 16 slices; melodic
 * sounds have none and use the trim settings instead.
 */
data class Sound(
    val lengthFrames: Int,
    val slices: List<Slice> = emptyList(),
    val params: SoundParams = SoundParams(),
) {
    init {
        require(lengthFrames > 0) { "A sound needs audio" }
        require(slices.isEmpty() || slices.size == Slots.KEYS) { "A drum sound has ${Slots.KEYS} slices" }
    }
}
