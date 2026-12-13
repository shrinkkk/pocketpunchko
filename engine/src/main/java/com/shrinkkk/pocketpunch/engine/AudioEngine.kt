package com.shrinkkk.pocketpunch.engine

/**
 * Kotlin face of the native audio engine. One instance per app; call [close]
 * when done. Every method must be called from the main thread: the native side
 * relies on a single control thread.
 *
 * Slots are numbered 0 until [SLOT_COUNT] here; the device's keys 1–16 map onto them.
 */
class AudioEngine : AutoCloseable {
    private var handle: Long = nativeCreate()

    /** Opens the audio output. Returns false if the phone refused it. */
    fun start(): Boolean = nativeStart(requireHandle())

    fun stop() = nativeStop(requireHandle())

    /** Replaces the audio in [slot]. [frames] are mono samples in -1..1. */
    fun loadSample(slot: Int, frames: FloatArray, sampleRate: Int): Boolean =
        nativeLoadSample(requireHandle(), slot, frames, sampleRate)

    /**
     * Plays part of [slot]'s sample; up to eight notes sound together. [filter] and
     * [resonance] are knob positions 0..1: filter below 0.45 is low-pass, above 0.55
     * high-pass, between is off. The note cuts off any sounding note with the same
     * [choke] id; [CHOKE_BY_SLOT] uses the slot, so the slot plays one note at a time.
     */
    fun trigger(
        slot: Int,
        startFrame: Int = 0,
        lengthFrames: Int = TO_END,
        semitones: Float = 0f,
        gain: Float = 1f,
        filter: Float = FILTER_OFF,
        resonance: Float = 0f,
        choke: Int = CHOKE_BY_SLOT,
    ): Boolean = nativeTrigger(
        requireHandle(),
        slot,
        startFrame,
        lengthFrames,
        semitones,
        gain,
        filter,
        resonance,
        choke,
    )

    /** Replaces pattern [index] (0..15); takes effect from its next step. */
    fun setPattern(index: Int, notes: List<SequencedNote>): Boolean = nativeSetPattern(
        requireHandle(),
        index,
        IntArray(notes.size) { notes[it].step },
        IntArray(notes.size) { notes[it].slot },
        IntArray(notes.size) { notes[it].startFrame },
        IntArray(notes.size) { notes[it].lengthFrames },
        FloatArray(notes.size) { notes[it].semitones },
        FloatArray(notes.size) { notes[it].gain },
        FloatArray(notes.size) { notes[it].filter },
        FloatArray(notes.size) { notes[it].resonance },
        IntArray(notes.size) { notes[it].gateSteps },
        IntArray(notes.size) { notes[it].retrigger },
        IntArray(notes.size) { notes[it].choke },
    )

    /**
     * The order patterns (0..15) play in, one bar each, looping; up to 128. While
     * playing, the new order starts when the current bar ends.
     */
    fun setChain(patterns: List<Int>): Boolean = nativeSetChain(requireHandle(), patterns.toIntArray())

    /** The pattern now playing (0..15), or -1 when stopped. */
    fun playingPattern(): Int = nativePlayingPattern(requireHandle())

    /** Starting always begins at step 1 of the chain's first pattern. */
    fun setPlaying(playing: Boolean): Boolean = nativeSetPlaying(requireHandle(), playing)

    fun setTempo(bpm: Float): Boolean = nativeSetTempo(requireHandle(), bpm)

    /** 0 is straight, 1 is the strongest shuffle. */
    fun setSwing(amount: Float): Boolean = nativeSetSwing(requireHandle(), amount)

    /** 1 normal, 0.5 half-time, 2 double-time; note lengths and retriggers follow. */
    fun setSpeed(speed: Float): Boolean = nativeSetSpeed(requireHandle(), speed)

    /**
     * The playhead: step (0..15) plus progress through it, e.g. 4.5 is halfway
     * through the fifth step; -1 when stopped. Cheap enough to call every frame.
     */
    fun playingPosition(): Float = nativePlayingPosition(requireHandle())

    /** Estimated delay from the engine to the speaker, or a negative value if unknown. */
    fun outputLatencyMillis(): Double = nativeOutputLatencyMillis(requireHandle())

    override fun close() {
        if (handle != NO_HANDLE) {
            nativeDestroy(handle)
            handle = NO_HANDLE
        }
    }

    private fun requireHandle(): Long {
        check(handle != NO_HANDLE) { "AudioEngine used after close()" }
        return handle
    }

    private external fun nativeCreate(): Long

    private external fun nativeDestroy(handle: Long)

    private external fun nativeStart(handle: Long): Boolean

    private external fun nativeStop(handle: Long)

    private external fun nativeOutputLatencyMillis(handle: Long): Double

    private external fun nativeLoadSample(handle: Long, slot: Int, frames: FloatArray, sampleRate: Int): Boolean

    private external fun nativeTrigger(
        handle: Long,
        slot: Int,
        startFrame: Int,
        lengthFrames: Int,
        semitones: Float,
        gain: Float,
        filter: Float,
        resonance: Float,
        choke: Int,
    ): Boolean

    private external fun nativeSetPattern(
        handle: Long,
        index: Int,
        steps: IntArray,
        slots: IntArray,
        starts: IntArray,
        lengths: IntArray,
        semitones: FloatArray,
        gains: FloatArray,
        filters: FloatArray,
        resonances: FloatArray,
        gateSteps: IntArray,
        retriggers: IntArray,
        chokes: IntArray,
    ): Boolean

    private external fun nativeSetChain(handle: Long, patterns: IntArray): Boolean

    private external fun nativePlayingPattern(handle: Long): Int

    private external fun nativeSetPlaying(handle: Long, playing: Boolean): Boolean

    private external fun nativeSetTempo(handle: Long, bpm: Float): Boolean

    private external fun nativeSetSwing(handle: Long, amount: Float): Boolean

    private external fun nativeSetSpeed(handle: Long, speed: Float): Boolean

    private external fun nativePlayingPosition(handle: Long): Float

    companion object {
        const val SLOT_COUNT = 16

        /** Pass as `lengthFrames` to play to the end of the sample. */
        const val TO_END = -1

        /** Filter knob position at which no filtering happens. */
        const val FILTER_OFF = 0.5f

        /** Choke id meaning "the slot": the slot plays one note at a time. */
        const val CHOKE_BY_SLOT = -1

        private const val NO_HANDLE = 0L

        init {
            System.loadLibrary("pocketpunch_engine")
        }
    }
}
