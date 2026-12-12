package com.shrinkkk.pocketpunch.adapters

import com.shrinkkk.pocketpunch.device.SoundOutput
import com.shrinkkk.pocketpunch.engine.AudioEngine

/** Sends the device's notes to the native engine, which numbers slots from 0. */
class EngineSoundOutput(private val engine: AudioEngine) : SoundOutput {
    override fun play(slot: Int, startFrame: Int, lengthFrames: Int, semitones: Float, gain: Float) {
        engine.trigger(slot - 1, startFrame, lengthFrames, semitones, gain)
    }
}
