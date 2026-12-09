package com.zalmoxis.app

import android.media.AudioTrack
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class VoiceChatRuntimeAcceptanceTest {
    @Test
    fun neuralVoicePcmCanBeQueuedAndPlayedByAndroidAudioTrack() {
        val track = NeuralTtsAudioPlayback.createTrack()
        try {
            val frames = NeuralTtsAudioPlayback.SAMPLE_RATE_HZ / 5
            val samples = ByteArray(frames * 2)
            for (frame in 0 until frames) {
                val value = (sin(2.0 * PI * 440.0 * frame / NeuralTtsAudioPlayback.SAMPLE_RATE_HZ) * 5000)
                    .toInt().toShort().toInt()
                samples[frame * 2] = (value and 0xff).toByte()
                samples[frame * 2 + 1] = (value shr 8).toByte()
            }

            val written = track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            assertEquals(samples.size, written)
            val deadline = SystemClock.elapsedRealtime() + 4_000
            while (track.playbackHeadPosition < frames && SystemClock.elapsedRealtime() < deadline) {
                SystemClock.sleep(10)
            }
            assertTrue("Android did not advance the playback head.", track.playbackHeadPosition >= frames)
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    @Test
    fun boundedChatPromptPreservesUserRequestAndFitsUtf8Budget() {
        val prompt = ConversationPromptBudget.compose(
            currentRequest = "Summarize this for café staff",
            additionalContext = "A".repeat(900),
            historyContext = "B".repeat(400),
            maxUtf8Bytes = 512,
        )

        assertTrue(prompt.contains("Summarize this for café staff"))
        assertTrue(ConversationPromptBudget.utf8Size(prompt) <= 512)
    }
}
