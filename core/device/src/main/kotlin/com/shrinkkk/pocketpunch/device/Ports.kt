package com.shrinkkk.pocketpunch.device

/** Everything the device asks of the audio engine. Slots are 1–16; steps 0–15. */
interface AudioPort {
    fun play(slot: Int, playback: Playback)

    /** Replaces the pattern the sequencer plays. */
    fun setPattern(notes: List<ScheduledNote>)

    fun setPlaying(playing: Boolean)

    fun setTempo(bpm: Float)

    /** 0 straight .. 1 strongest shuffle. */
    fun setSwing(amount: Float)

    /** The step now playing, or -1 when stopped. Polled once per screen frame. */
    fun playingStep(): Int
}

/** One note of the current pattern, ready for the engine. */
data class ScheduledNote(val step: Int, val slot: Int, val playback: Playback)

/** Battery level, 0–100. */
fun interface BatteryGauge {
    fun percent(): Int
}
