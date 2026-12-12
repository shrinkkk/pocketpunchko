package com.shrinkkk.pocketpunch.model

/** The 16 sound slots: 1–8 melodic, 9–16 drum, as printed on the device. */
object Slots {
    const val COUNT = 16
    const val FIRST_DRUM = 9
    const val KEYS = 16
    val all: IntRange = 1..COUNT

    fun kindOf(slot: Int): SlotKind {
        require(slot in all) { "Slot $slot is outside 1..$COUNT" }
        return if (slot < FIRST_DRUM) SlotKind.Melodic else SlotKind.Drum
    }
}

enum class SlotKind {
    /** Keys play the whole sound at 16 pitches. */
    Melodic,

    /** Each key plays its own slice of the sound. */
    Drum,
}
