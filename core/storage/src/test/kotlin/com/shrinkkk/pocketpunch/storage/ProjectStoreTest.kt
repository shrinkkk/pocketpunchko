package com.shrinkkk.pocketpunch.storage

import com.shrinkkk.pocketpunch.device.DeviceSnapshot
import com.shrinkkk.pocketpunch.device.KnobPage
import com.shrinkkk.pocketpunch.device.PlaybackSpeed
import com.shrinkkk.pocketpunch.model.Note
import com.shrinkkk.pocketpunch.model.Pattern
import com.shrinkkk.pocketpunch.model.Slice
import com.shrinkkk.pocketpunch.model.Sound
import com.shrinkkk.pocketpunch.model.SoundParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class ProjectStoreTest {
    private val directory: File = Files.createTempDirectory("pocketpunch").toFile()
    private val store = ProjectStore(directory)

    private val snapshot = DeviceSnapshot(
        sounds = mapOf(
            1 to Sound(1000, params = SoundParams(pitch = 0.7f, trimStart = 0.2f)),
            9 to Sound(1600, slices = List(16) { Slice(it * 100, 90) }, params = SoundParams(filter = 0.1f)),
        ),
        patterns = List(16) { index ->
            if (index == 2) {
                Pattern()
                    .place(0, Note(9, 3, 0.5f, 0.8f, 0.5f, 0f, retrigger = 4))
                    .place(4, Note(1, 5, 0.6f, 0.5f, 0.2f, 0.3f, lengthSteps = 2))
            } else {
                Pattern()
            }
        },
        chain = listOf(3, 3, 1),
        bpm = 140,
        swing = 0.25f,
        masterVolume = 12,
        selectedSlot = 9,
        lastKeys = List(16) { it % 16 + 1 },
        page = KnobPage.Filter,
        drumLayering = false,
        speed = PlaybackSpeed.Half,
    )

    @Test
    fun codecRoundTripsEverything() = assertEquals(snapshot, ProjectCodec.decode(ProjectCodec.encode(snapshot)))

    @Test
    fun storeSavesAndLoads() {
        store.save(snapshot)
        assertEquals(snapshot, store.load())
    }

    @Test
    fun savingAgainReplacesTheProjectAndLeavesNoTemporaryFile() {
        store.save(snapshot)
        store.save(snapshot.copy(bpm = 90))
        assertEquals(90, store.load()?.bpm)
        assertEquals(listOf("project.ppko"), directory.list()?.toList())
    }

    @Test
    fun nothingSavedLoadsNull() = assertNull(store.load())

    @Test
    fun aDamagedFileIsSetAsideNotDeleted() {
        store.save(snapshot)
        val file = File(directory, "project.ppko")
        file.writeBytes(file.readBytes().copyOf(20)) // truncated
        assertNull(store.load())
        assertTrue(File(directory, "project.ppko.damaged").exists())
    }

    @Test
    fun versionOneFilesStillLoadAtNormalSpeed() {
        val current = ProjectCodec.encode(snapshot)
        val speedBytes = 2 + PlaybackSpeed.Half.name.length // UTF length prefix + name
        val versionOne = current.copyOf(current.size - speedBytes)
        versionOne[7] = 1 // the version int sits in bytes 4..7
        assertEquals(snapshot.copy(speed = PlaybackSpeed.Normal), ProjectCodec.decode(versionOne))
    }

    @Test(expected = IOException::class)
    fun otherFilesAreRejected() {
        ProjectCodec.decode("not a project at all".toByteArray())
    }
}
