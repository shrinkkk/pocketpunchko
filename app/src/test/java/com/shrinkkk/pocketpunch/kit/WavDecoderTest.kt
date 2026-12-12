package com.shrinkkk.pocketpunch.kit

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavDecoderTest {
    @Test
    fun decodesMono() {
        val audio = WavDecoder.decode(wav(channels = 1, samples = shortArrayOf(0, 16384, -16384, 32767)))
        assertEquals(48_000, audio.sampleRate)
        assertArrayEquals(floatArrayOf(0f, 0.5f, -0.5f, 32767f / 32768f), audio.frames, 1e-6f)
    }

    @Test
    fun mixesStereoToMono() {
        val audio = WavDecoder.decode(wav(channels = 2, samples = shortArrayOf(16384, 0, -16384, -16384)))
        assertArrayEquals(floatArrayOf(0.25f, -0.5f), audio.frames, 1e-6f)
    }

    @Test
    fun skipsUnknownChunks() {
        val audio = WavDecoder.decode(wav(channels = 1, samples = shortArrayOf(8192), extraChunk = true))
        assertArrayEquals(floatArrayOf(0.25f), audio.frames, 1e-6f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonWav() {
        WavDecoder.decode(ByteArray(16))
    }

    private fun wav(channels: Int, samples: ShortArray, extraChunk: Boolean = false): ByteArray {
        val extra = if (extraChunk) 8 + 3 + 1 else 0 // odd-sized chunk plus its padding byte
        val dataSize = samples.size * 2
        val buffer = ByteBuffer.allocate(12 + 24 + extra + 8 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(buffer.capacity() - 8).put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(channels.toShort())
            .putInt(48_000).putInt(48_000 * channels * 2).putShort((channels * 2).toShort()).putShort(16)
        if (extraChunk) buffer.put("LIST".toByteArray()).putInt(3).put(byteArrayOf(1, 2, 3, 0))
        buffer.put("data".toByteArray()).putInt(dataSize)
        samples.forEach { buffer.putShort(it) }
        return buffer.array()
    }
}
