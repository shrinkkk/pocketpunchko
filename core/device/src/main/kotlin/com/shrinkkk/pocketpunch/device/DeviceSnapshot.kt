package com.shrinkkk.pocketpunch.device

import com.shrinkkk.pocketpunch.model.Pattern
import com.shrinkkk.pocketpunch.model.Sound

/**
 * Everything about the device worth keeping between launches. Sounds hold
 * settings and slices only; their audio is stored separately.
 */
data class DeviceSnapshot(
    val sounds: Map<Int, Sound>,
    val patterns: List<Pattern>,
    val chain: List<Int>,
    val bpm: Int,
    val swing: Float,
    val masterVolume: Int,
    val selectedSlot: Int,
    /** The last key played on each slot, slots 1–16 in order. */
    val lastKeys: List<Int>,
    val page: KnobPage,
    val drumLayering: Boolean,
    val speed: PlaybackSpeed = PlaybackSpeed.Normal,
) {
    /**
     * Fits a saved project to the audio actually loaded: a saved sound is kept
     * only if it still matches its slot's audio, otherwise the loaded sound is used.
     */
    fun reconciledWith(loaded: Map<Int, Sound>): DeviceSnapshot = copy(
        sounds = loaded.mapValues { (slot, sound) ->
            sounds[slot]?.takeIf { it.lengthFrames == sound.lengthFrames && it.slices.size == sound.slices.size }
                ?: sound
        },
    )
}
