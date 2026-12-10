package com.zalmoxis.app

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.floor

/**
 * WAV attachment handling adapted from Google AI Edge Gallery 1.0.24's
 * Utils.convertWavToMonoWithMaxSeconds: 30-second bounded, local mono PCM for Content.AudioBytes.
 */
internal object GalleryAudioUtils {
    private const val INPUT_LIMIT_BYTES = 24 * 1024 * 1024
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val MAX_SECONDS = 30
    private const val MAX_OUTPUT_SAMPLES = TARGET_SAMPLE_RATE * MAX_SECONDS

    fun copyWavToPcm(context: Context, uri: Uri): File {
        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= INPUT_LIMIT_BYTES) { "WAV attachment exceeds the 24 MB limit." }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: error("Could not read the selected WAV file.")
        val pcm = wavToMonoPcm(raw)
        val target = File(context.cacheDir, "gallery-audio-${UUID.randomUUID()}.pcm")
        target.writeBytes(pcm)
        return target
    }

    internal fun wavToMonoPcm(wav: ByteArray): ByteArray {
        require(wav.size >= 44) { "The audio file is not a valid WAV clip." }
        require(wav.copyOfRange(0, 4).decodeToString() == "RIFF" &&
            wav.copyOfRange(8, 12).decodeToString() == "WAVE"
        ) { "Choose an uncompressed PCM WAV audio clip." }
        val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        val format = header.getShort(20).toInt() and 0xffff
        val channels = header.getShort(22).toInt() and 0xffff
        val sampleRate = header.getInt(24)
        val bits = header.getShort(34).toInt() and 0xffff
        require(wav.copyOfRange(36, 40).decodeToString() == "data") { "Unsupported WAV chunk layout." }
        val dataLength = header.getInt(40).toLong() and 0xffffffffL
        require(format == 1) { "Only uncompressed PCM WAV is supported for direct audio input." }
        require(channels in 1..2) { "Audio must be mono or stereo." }
        require(sampleRate in 8_000..48_000) { "Audio sample rate must be between 8 kHz and 48 kHz." }
        require(bits == 8 || bits == 16) { "Audio must use 8-bit or 16-bit PCM." }
        require(dataLength <= wav.size - 44L) { "WAV data chunk is truncated." }
        val bytesPerSample = bits / 8
        val frameBytes = bytesPerSample * channels
        val frames = (dataLength / frameBytes).toInt()
        require(frames > 0) { "The selected WAV file contains no audio samples." }

        val mono = ShortArray(frames)
        var offset = 44
        for (frame in 0 until frames) {
            var sum = 0
            for (channel in 0 until channels) {
                val sample = if (bits == 8) {
                    ((wav[offset].toInt() and 0xff) - 128) shl 8
                } else {
                    ((wav[offset].toInt() and 0xff) or ((wav[offset + 1].toInt() and 0xff) shl 8)).toShort().toInt()
                }
                sum += sample
                offset += bytesPerSample
            }
            mono[frame] = (sum / channels).toShort()
        }

        val sourceRate = sampleRate.toDouble()
        val outCount = minOf(MAX_OUTPUT_SAMPLES, (mono.size * TARGET_SAMPLE_RATE / sourceRate).toInt())
        require(outCount > 0) { "No audio remains after sample-rate conversion." }
        val output = ByteArray(outCount * 2)
        val out = ByteBuffer.wrap(output).order(ByteOrder.LITTLE_ENDIAN)
        for (index in 0 until outCount) {
            val position = index * sourceRate / TARGET_SAMPLE_RATE
            val left = floor(position).toInt().coerceIn(0, mono.lastIndex)
            val right = (left + 1).coerceAtMost(mono.lastIndex)
            val fraction = position - left
            val value = (mono[left] * (1.0 - fraction) + mono[right] * fraction).toInt()
            out.putShort(value.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
        return output
    }
}
