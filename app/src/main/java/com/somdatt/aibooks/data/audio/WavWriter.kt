package com.somdatt.aibooks.data.audio

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Gemini TTS returns raw 16-bit PCM (mono, 24 kHz). Android players want a
 * container, so we wrap the PCM bytes in a minimal WAV header.
 */
object WavWriter {

    fun pcmToWav(
        pcm: ByteArray,
        sampleRate: Int = 24_000,
        channels: Int = 1,
        bitsPerSample: Int = 16,
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val dataSize = pcm.size
        val out = ByteArrayOutputStream(44 + dataSize)

        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.write(intLE(36 + dataSize))
        out.write("WAVE".toByteArray(Charsets.US_ASCII))

        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        out.write(intLE(16))
        out.write(shortLE(1))                       // PCM
        out.write(shortLE(channels))
        out.write(intLE(sampleRate))
        out.write(intLE(byteRate))
        out.write(shortLE(blockAlign))
        out.write(shortLE(bitsPerSample))

        out.write("data".toByteArray(Charsets.US_ASCII))
        out.write(intLE(dataSize))
        out.write(pcm)
        return out.toByteArray()
    }

    fun writePcmAsWav(file: File, pcm: ByteArray, sampleRate: Int = 24_000) {
        file.parentFile?.mkdirs()
        file.writeBytes(pcmToWav(pcm, sampleRate))
    }

    /** Reads the sample rate out of a mime type such as audio/L16;codec=pcm;rate=24000. */
    fun sampleRateFromMime(mime: String?): Int {
        if (mime == null) return 24_000
        val match = Regex("rate=(\\d+)").find(mime)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24_000
    }

    private fun intLE(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    private fun shortLE(value: Int): ByteArray =
        ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()
}
