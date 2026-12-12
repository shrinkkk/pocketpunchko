package com.shrinkkk.pocketpunch.kit

import com.shrinkkk.pocketpunch.model.Slice as ModelSlice
import com.shrinkkk.pocketpunch.model.Sound

/** The kit as the device sees it: slot number (1–16) to sound. */
fun List<KitSlot>.toSounds(): Map<Int, Sound> = associate { slot ->
    val slices = when (slot) {
        is KitSlot.Melodic -> emptyList()
        is KitSlot.Drum -> slot.slices.map { ModelSlice(it.start, it.length) }
    }
    slot.index + 1 to Sound(lengthFrames = slot.audio.frames.size, slices = slices)
}
