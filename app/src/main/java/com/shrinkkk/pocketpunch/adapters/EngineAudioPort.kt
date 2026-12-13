package com.shrinkkk.pocketpunch.adapters

import com.shrinkkk.pocketpunch.device.AudioPort
import com.shrinkkk.pocketpunch.device.Playback
import com.shrinkkk.pocketpunch.device.ScheduledNote
import com.shrinkkk.pocketpunch.engine.AudioEngine
import com.shrinkkk.pocketpunch.engine.SequencedNote

/** Connects the device to the native engine, which numbers slots and patterns from 0. */
class EngineAudioPort(private val engine: AudioEngine) : AudioPort {
    override fun play(slot: Int, playback: Playback) {
        engine.trigger(
            slot = slot - 1,
            startFrame = playback.start,
            lengthFrames = playback.length,
            semitones = playback.semitones,
            gain = playback.gain,
            filter = playback.filter,
            resonance = playback.resonance,
            choke = playback.choke,
        )
    }

    override fun setPattern(pattern: Int, notes: List<ScheduledNote>) {
        engine.setPattern(
            pattern - 1,
            notes.map {
                SequencedNote(
                    step = it.step,
                    slot = it.slot - 1,
                    startFrame = it.playback.start,
                    lengthFrames = it.playback.length,
                    semitones = it.playback.semitones,
                    gain = it.playback.gain,
                    filter = it.playback.filter,
                    resonance = it.playback.resonance,
                    gateSteps = it.gateSteps,
                    retrigger = it.retrigger,
                    choke = it.playback.choke,
                )
            },
        )
    }

    override fun setChain(patterns: List<Int>) {
        engine.setChain(patterns.map { it - 1 })
    }

    override fun playingPattern(): Int = engine.playingPattern() + 1 // -1 (stopped) becomes 0

    override fun setPlaying(playing: Boolean) {
        engine.setPlaying(playing)
    }

    override fun setTempo(bpm: Float) {
        engine.setTempo(bpm)
    }

    override fun setSwing(amount: Float) {
        engine.setSwing(amount)
    }

    override fun setSpeed(factor: Float) {
        engine.setSpeed(factor)
    }

    override fun playingPosition(): Float = engine.playingPosition()
}
