package com.shrinkkk.pocketpunch.persistence

import com.shrinkkk.pocketpunch.device.DeviceSnapshot
import com.shrinkkk.pocketpunch.storage.ProjectStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Saves the project a moment after it changes (bursts like a knob turn become
 * one write) and at once on [flush]. Main-thread API; files are written on the
 * IO dispatcher.
 */
class Autosaver(
    private val store: ProjectStore,
    private val scope: CoroutineScope,
    private val snapshot: () -> DeviceSnapshot,
) {
    private var lastSaved: DeviceSnapshot? = null
    private var pending: Job? = null
    private var started = false

    /** Begins watching; [current] is what's already on disk (or the fresh state). */
    fun start(current: DeviceSnapshot) {
        lastSaved = current
        started = true
    }

    /** Call whenever the device may have changed; cheap when nothing did. */
    fun onChanged() {
        if (!started) return
        val current = snapshot()
        if (current == lastSaved) return
        pending?.cancel()
        pending = scope.launch {
            delay(SAVE_DELAY_MS)
            withContext(Dispatchers.IO) { store.save(current) }
            lastSaved = current
        }
    }

    /** Saves anything unsaved right now, e.g. as the app goes to the background. */
    fun flush() {
        if (!started) return
        pending?.cancel()
        val current = snapshot()
        if (current == lastSaved) return
        store.save(current)
        lastSaved = current
    }

    private companion object {
        const val SAVE_DELAY_MS = 300L
    }
}
