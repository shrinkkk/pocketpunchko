package com.shrinkkk.pocketpunch.kit

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reads 16-bit PCM WAV files and mixes them down to mono. */
object WavDecoder {
    private const val RIFF_HEADER_SIZE = 12
    private const val CHUNK_HEADER_SIZE = 8
    private const val FORMAT_PCM = 1
    private const val BITS_PER_SAMPLE = 16
    private const val BYTES_PER_SAMPLE = 2
    private const val FULL_SCALE = 32768f

    fun decode(bytes: ByteArray): PcmAudio {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(bytes.size >= RIFF_HEADER_SIZE && buffer.tag(0) == "RIFF" && buffer.tag(8) == "WAVE") {
            "Not a WAV file"
        }

        var format: Format? = null
        var position = RIFF_HEADER_SIZE
        while (position + CHUNK_HEADER_SIZE <= bytes.size) {
            val id = buffer.tag(position)
            val size = buffer.getInt(position + 4)
            val body = position + CHUNK_HEADER_SIZE
            when (id) {
                "fmt " -> format = buffer.readFormat(body)
                "data" -> {
                    val fmt = requireNotNull(format) { "WAV data before format chunk" }
                    val frames = buffer.readMono(body, minOf(size, bytes.size - body), fmt.channels)
                    return PcmAudio(frames, fmt.sampleRate)
                }
            }
            position = body + size + (size and 1) // chunks are padded to even sizes
        }
        error("WAV file has no data chunk")
    }

    private class Format(val channels: Int, val sampleRate: Int)

    private fun ByteBuffer.tag(offset: Int): String = String(ByteArray(4) { get(offset + it) }, Charsets.US_ASCII)

    private fun ByteBuffer.readFormat(offset: Int): Format {
        val encoding = getShort(offset).toInt()
        val channels = getShort(offset + 2).toInt()
        val bits = getShort(offset + 14).toInt()
        require(encoding == FORMAT_PCM && bits == BITS_PER_SAMPLE) { "Only 16-bit PCM WAV is supported" }
        require(channels >= 1) { "WAV has no channels" }
        return Format(channels, getInt(offset + 4))
    }

    private fun ByteBuffer.readMono(offset: Int, size: Int, channels: Int): FloatArray {
        val frameCount = size / (BYTES_PER_SAMPLE * channels)
        return FloatArray(frameCount) { frame ->
            var sum = 0f
            for (channel in 0 until channels) {
                sum += getShort(offset + (frame * channels + channel) * BYTES_PER_SAMPLE)
            }
            sum / channels / FULL_SCALE
        }
    }
}
