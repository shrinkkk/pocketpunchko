package com.shrinkkk.pocketpunch.kit

/** One filled slot of the starter kit. [index] is 0-based (key 1 = index 0). */
sealed interface KitSlot {
    val index: Int
    val audio: PcmAudio

    /** Keys play the whole sample at different pitches. */
    class Melodic(override val index: Int, override val audio: PcmAudio, val rootMidiNote: Int) : KitSlot

    /** Each key plays one of 16 slices. */
    class Drum(override val index: Int, override val audio: PcmAudio, val slices: List<Slice>) : KitSlot
}

/** A region of a drum slot's sample, in frames. */
data class Slice(val name: String, val start: Int, val length: Int)
