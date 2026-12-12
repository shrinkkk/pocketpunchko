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
     * Plays part of [slot]'s sample. A slot sounds one note at a time; at most
     * four slots sound together.
     */
    fun trigger(
        slot: Int,
        startFrame: Int = 0,
        lengthFrames: Int = TO_END,
        semitones: Float = 0f,
        gain: Float = 1f,
    ): Boolean = nativeTrigger(requireHandle(), slot, startFrame, lengthFrames, semitones, gain)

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
    ): Boolean

    companion object {
        const val SLOT_COUNT = 16

        /** Pass as `lengthFrames` to play to the end of the sample. */
        const val TO_END = -1

        private const val NO_HANDLE = 0L

        init {
            System.loadLibrary("pocketpunch_engine")
        }
    }
}
