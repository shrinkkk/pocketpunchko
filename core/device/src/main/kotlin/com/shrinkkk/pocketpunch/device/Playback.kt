package com.shrinkkk.pocketpunch.device

import com.shrinkkk.pocketpunch.model.Slice
import com.shrinkkk.pocketpunch.model.SlotKind
import com.shrinkkk.pocketpunch.model.Slots
import com.shrinkkk.pocketpunch.model.Sound
import com.shrinkkk.pocketpunch.model.SoundParams

/**
 * What the engine plays for one note: a region of the slot's audio, pitch,
 * loudness and filter. [filter] and [resonance] are knob positions 0..1.
 */
data class Playback(
    val start: Int,
    val length: Int,
    val semitones: Float,
    val gain: Float,
    val filter: Float,
    val resonance: Float,
) {
    companion object {
        /** Semitones the pitch knob reaches at either end. */
        const val PITCH_RANGE = 12f

        /** Master volume level that plays sounds at their recorded loudness. */
        const val UNITY_VOLUME = 10

        /** [key] of [slot], using [params] (the sound's own, or a note's stored ones). */
        internal fun of(slot: Int, key: Int, sound: Sound, params: SoundParams, masterVolume: Int): Playback {
            val pitch = (params.pitch - SoundParams.CENTRE) * 2 * PITCH_RANGE
            val gain = params.volume / SoundParams.CENTRE * masterVolume / UNITY_VOLUME
            return when (Slots.kindOf(slot)) {
                SlotKind.Melodic -> {
                    val start = (params.trimStart * sound.lengthFrames).toInt()
                    val length = (params.trimLength * (sound.lengthFrames - start)).toInt().coerceAtLeast(1)
                    // Chromatic: key 1 plays the recorded pitch, each key above is a half step higher.
                    Playback(start, length, (key - 1) + pitch, gain, params.filter, params.resonance)
                }
                SlotKind.Drum -> {
                    val slice = sound.slices.getOrNull(key - 1) ?: Slice(0, sound.lengthFrames)
                    Playback(slice.start, slice.length, pitch, gain, params.filter, params.resonance)
                }
            }
        }
    }
}
