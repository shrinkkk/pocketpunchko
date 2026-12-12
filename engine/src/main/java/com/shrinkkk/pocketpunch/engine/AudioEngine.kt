package com.shrinkkk.pocketpunch.engine

/**
 * Kotlin face of the native audio engine. One instance per app; call [close]
 * when done. Safe to call from the main thread.
 */
class AudioEngine : AutoCloseable {
    private var handle: Long = nativeCreate()

    /** Opens the audio output. Returns false if the phone refused it. */
    fun start(): Boolean = nativeStart(requireHandle())

    fun stop() = nativeStop(requireHandle())

    /** Temporary check that sound comes out (phase 0 only). */
    fun playTestTone() = nativePlayTestTone(requireHandle())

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

    private external fun nativePlayTestTone(handle: Long)

    private companion object {
        const val NO_HANDLE = 0L

        init {
            System.loadLibrary("pocketpunch_engine")
        }
    }
}
