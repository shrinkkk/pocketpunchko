package com.shrinkkk.pocketpunch.device

/** Everything the device asks of the audio engine. Slots and patterns are 1–16; steps 0–15. */
interface AudioPort {
    fun play(slot: Int, playback: Playback)

    /** Replaces one pattern's notes. */
    fun setPattern(pattern: Int, notes: List<ScheduledNote>)

    /**
     * The order patterns play in, one bar each, looping. While playing, the new
     * order starts when the current bar ends.
     */
    fun setChain(patterns: List<Int>)

    /** The pattern now playing, or 0 when stopped. */
    fun playingPattern(): Int

    fun setPlaying(playing: Boolean)

    fun setTempo(bpm: Float)

    /** 0 straight .. 1 strongest shuffle. */
    fun setSwing(amount: Float)

    /** 1 normal, 0.5 half-time, 2 double-time. */
    fun setSpeed(factor: Float)

    /**
     * The playhead: step (0–15) plus progress through it, e.g. 4.5 is halfway
     * through the fifth step; -1 when stopped. Polled once per screen frame.
     */
    fun playingPosition(): Float
}

/**
 * One note of the current pattern, ready for the engine. [gateSteps] cuts it
 * after that many steps (0 lets it play out); [retrigger] hits it that many
 * times within its step.
 */
data class ScheduledNote(
    val step: Int,
    val slot: Int,
    val playback: Playback,
    val gateSteps: Int = 0,
    val retrigger: Int = 1,
)

/** Battery level, 0–100. */
fun interface BatteryGauge {
    fun percent(): Int
}
