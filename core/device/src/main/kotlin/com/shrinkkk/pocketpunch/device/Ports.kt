package com.shrinkkk.pocketpunch.device

/** Where the device sends sound. Slots are 1–16; frames index the slot's audio. */
fun interface SoundOutput {
    fun play(slot: Int, startFrame: Int, lengthFrames: Int, semitones: Float, gain: Float)
}

/** Battery level, 0–100. */
fun interface BatteryGauge {
    fun percent(): Int
}
