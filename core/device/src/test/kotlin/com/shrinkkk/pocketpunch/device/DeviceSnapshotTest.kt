package com.shrinkkk.pocketpunch.device

import com.shrinkkk.pocketpunch.model.Slice
import com.shrinkkk.pocketpunch.model.Sound
import com.shrinkkk.pocketpunch.model.SoundParams
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceSnapshotTest {
    private val kit = mapOf(
        1 to Sound(1000),
        9 to Sound(1600, slices = List(16) { Slice(it * 100, 100) }),
    )

    private fun saved(sounds: Map<Int, Sound>) = DeviceSnapshot(
        sounds = sounds,
        patterns = emptyList(),
        chain = listOf(1),
        bpm = 120,
        swing = 0f,
        masterVolume = 10,
        selectedSlot = 1,
        lastKeys = List(16) { 1 },
        page = KnobPage.Tone,
        drumLayering = true,
    )

    @Test
    fun savedSoundsThatStillMatchTheirAudioAreKept() {
        val tuned = Sound(1000, params = SoundParams(pitch = 0.9f))
        assertEquals(tuned, saved(mapOf(1 to tuned)).reconciledWith(kit).sounds[1])
    }

    @Test
    fun savedSoundsWhoseAudioChangedFallBackToTheLoadedOnes() {
        val stale = Sound(999, params = SoundParams(pitch = 0.9f))
        assertEquals(kit[1], saved(mapOf(1 to stale)).reconciledWith(kit).sounds[1])
    }

    @Test
    fun slotsWithoutLoadedAudioAreDropped() {
        val result = saved(mapOf(5 to Sound(10))).reconciledWith(kit)
        assertEquals(setOf(1, 9), result.sounds.keys)
    }
}
