package com.zalmoxis.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Physical-device acceptance checks for the Gallery-aligned LiteRT chat and offline TTS paths.
 *
 * Run on the target Android device after installing Gemma 4 E2B from the in-app model catalog.
 * These checks intentionally exercise the real runtime and audio output, not a mock.
 */
@RunWith(AndroidJUnit4::class)
class GalleryRuntimeDeviceAcceptanceTest {
    @Test
    fun installedGemma4E2bLoadsAndStreamsAChatReply() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val model = ModelCatalog.find("gemma-4-e2b-it")
            ?: throw AssertionError("Gemma 4 E2B must remain in the Gallery model catalog.")
        val modelFile = File(File(context.filesDir, "models"), model.fileName)
        assumeTrue(
            "Install the pinned Gemma 4 E2B model before running device chat acceptance.",
            modelFile.isFile && modelFile.length() == model.sizeBytes,
        )

        val runtime = LiteRtLmRuntime()
        try {
            runtime.load(context, modelFile)
            val answer = runtime.stream(
                prompt = "Reply with exactly the word OK.",
                imageFile = null,
                conversationId = "device-acceptance-${UUID.randomUUID()}",
                initialHistory = emptyList(),
            ).toList().joinToString(separator = "")

            assertTrue("LiteRT inference returned no text.", answer.isNotBlank())
            assertTrue(
                "Runtime did not report a configured LiteRT backend: ${runtime.backendName}",
                runtime.backendName == "GPU" || runtime.backendName == "CPU",
            )
        } finally {
            runtime.close()
        }
    }

    @Test
    fun offlineSpeechSynthesizesAndCompletesPlayback() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val states = CopyOnWriteArrayList<Pair<Boolean, String>>()
        val speech = OfflineSpeechOutput(
            context = context,
            onState = { ready, message -> states += ready to message },
        )
        try {
            assertTrue(
                "No offline speech engine became ready: ${states.joinToString { it.second }}",
                speech.awaitReady(timeoutMillis = 120_000),
            )
            speech.speakAndAwait("Offline speech playback acceptance check.")
            assertTrue(
                "Speech output did not report a ready engine after playback.",
                states.any { it.first },
            )
        } finally {
            speech.close()
        }
    }
}
