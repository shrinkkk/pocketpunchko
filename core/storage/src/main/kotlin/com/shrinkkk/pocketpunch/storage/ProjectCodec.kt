package com.shrinkkk.pocketpunch.storage

import com.shrinkkk.pocketpunch.device.DeviceSnapshot
import com.shrinkkk.pocketpunch.device.KnobPage
import com.shrinkkk.pocketpunch.device.PlaybackSpeed
import com.shrinkkk.pocketpunch.model.Note
import com.shrinkkk.pocketpunch.model.Pattern
import com.shrinkkk.pocketpunch.model.Slice
import com.shrinkkk.pocketpunch.model.Sound
import com.shrinkkk.pocketpunch.model.SoundParams
import com.shrinkkk.pocketpunch.model.Step
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/**
 * Turns a [DeviceSnapshot] into bytes and back. Compact binary with a magic
 * number and version, so later versions can read older files.
 *
 * Version history: 1 first release; 2 adds the playback speed at the end.
 */
object ProjectCodec {
    private const val MAGIC = 0x50504B4F // "PPKO"
    const val VERSION = 2
    private const val OLDEST_READABLE = 1

    fun encode(snapshot: DeviceSnapshot): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(VERSION)
            out.writeInt(snapshot.bpm)
            out.writeFloat(snapshot.swing)
            out.writeInt(snapshot.masterVolume)
            out.writeInt(snapshot.selectedSlot)
            out.writeUTF(snapshot.page.name)
            out.writeBoolean(snapshot.drumLayering)
            out.writeInts(snapshot.lastKeys)
            out.writeInts(snapshot.chain)
            out.writeInt(snapshot.sounds.size)
            snapshot.sounds.toSortedMap().forEach { (slot, sound) ->
                out.writeInt(slot)
                out.writeSound(sound)
            }
            out.writeInt(snapshot.patterns.size)
            snapshot.patterns.forEach { out.writePattern(it) }
            out.writeUTF(snapshot.speed.name)
        }
        return bytes.toByteArray()
    }

    /** @throws IOException if the bytes aren't a project this version can read. */
    fun decode(bytes: ByteArray): DeviceSnapshot = DataInputStream(ByteArrayInputStream(bytes)).use { input ->
        if (input.readInt() != MAGIC) throw IOException("Not a PocketPunch project")
        val version = input.readInt()
        if (version !in OLDEST_READABLE..VERSION) throw IOException("Unsupported project version $version")
        val bpm = input.readInt()
        val swing = input.readFloat()
        val masterVolume = input.readInt()
        val selectedSlot = input.readInt()
        val pageName = input.readUTF()
        val page = KnobPage.entries.firstOrNull { it.name == pageName } ?: KnobPage.Tone
        val drumLayering = input.readBoolean()
        val lastKeys = input.readInts()
        val chain = input.readInts()
        val sounds = List(input.readCount()) { input.readInt() to input.readSound() }.toMap()
        val patterns = List(input.readCount()) { input.readPattern() }
        val speed = if (version >= 2) input.readSpeed() else PlaybackSpeed.Normal
        DeviceSnapshot(
            sounds = sounds,
            patterns = patterns,
            chain = chain,
            bpm = bpm,
            swing = swing,
            masterVolume = masterVolume,
            selectedSlot = selectedSlot,
            lastKeys = lastKeys,
            page = page,
            drumLayering = drumLayering,
            speed = speed,
        )
    }

    private fun DataInputStream.readSpeed(): PlaybackSpeed {
        val name = readUTF()
        return PlaybackSpeed.entries.firstOrNull { it.name == name } ?: PlaybackSpeed.Normal
    }

    private fun DataOutputStream.writeInts(values: List<Int>) {
        writeInt(values.size)
        values.forEach { writeInt(it) }
    }

    private fun DataInputStream.readInts(): List<Int> = List(readCount()) { readInt() }

    /** A list length, checked so a damaged file can't ask for a huge allocation. */
    private fun DataInputStream.readCount(): Int {
        val count = readInt()
        if (count !in 0..MAX_COUNT) throw IOException("Damaged project: bad count $count")
        return count
    }

    private fun DataOutputStream.writeSound(sound: Sound) {
        writeInt(sound.lengthFrames)
        with(sound.params) {
            writeFloat(pitch)
            writeFloat(volume)
            writeFloat(filter)
            writeFloat(resonance)
            writeFloat(trimStart)
            writeFloat(trimLength)
        }
        writeInt(sound.slices.size)
        sound.slices.forEach {
            writeInt(it.start)
            writeInt(it.length)
        }
    }

    private fun DataInputStream.readSound(): Sound {
        val lengthFrames = readInt()
        val params = SoundParams(readFloat(), readFloat(), readFloat(), readFloat(), readFloat(), readFloat())
        val slices = List(readCount()) { Slice(readInt(), readInt()) }
        return try {
            Sound(lengthFrames, slices, params)
        } catch (invalid: IllegalArgumentException) {
            throw IOException("Damaged project: ${invalid.message}")
        }
    }

    private fun DataOutputStream.writePattern(pattern: Pattern) {
        pattern.steps.forEach { step ->
            writeInt(step.notes.size)
            step.notes.forEach { note ->
                writeInt(note.slot)
                writeInt(note.key)
                writeFloat(note.pitch)
                writeFloat(note.volume)
                writeFloat(note.filter)
                writeFloat(note.resonance)
                writeInt(note.lengthSteps)
                writeInt(note.retrigger)
            }
        }
    }

    private fun DataInputStream.readPattern(): Pattern = Pattern(
        List(Pattern.STEPS) {
            Step(
                List(readCount()) {
                    Note(
                        slot = readInt(),
                        key = readInt(),
                        pitch = readFloat(),
                        volume = readFloat(),
                        filter = readFloat(),
                        resonance = readFloat(),
                        lengthSteps = readInt(),
                        retrigger = readInt(),
                    )
                },
            )
        },
    )

    private const val MAX_COUNT = 4096
}
