/*
 * Copyright 2026 Google LLC
 *
 * Licensed under the Apache License, Version 2.0.
 * Adapted from Google AI Edge Gallery Android 1.0.24 SpeechProcessorAsrService and
 * PcmAudioRecorder. The MediaPipe AudioTranscriber API and 16 kHz PCM flow match Gallery.
 */
package com.zalmoxis.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import com.google.mediapipe.tasks.audio.audiotranscriber.AudioTranscriber
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import androidx.core.content.ContextCompat
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Gallery's local Parakeet v3 path: 16 kHz mono PCM -> MediaPipe AudioTranscriber. */
internal class ParakeetAsrEngine(
    private val context: Context,
    private val modelFile: File,
    private val onPartial: (String) -> Unit,
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onActivity: (Boolean) -> Unit,
) : AutoCloseable {
    private val main = Handler(Looper.getMainLooper())
    private val closed = AtomicBoolean(false)
    private val engineDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ZalmoxisParakeetASR").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: kotlinx.coroutines.Job? = null
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var transcriber: AudioTranscriber? = null

    fun start() {
        check(job == null) { "Parakeet recognition has already started." }
        job = scope.launch {
            var localRecorder: AudioRecord? = null
            var localTranscriber: AudioTranscriber? = null
            try {
                check(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED) { "Microphone access is required for Parakeet dictation." }
                check(modelFile.isFile && modelFile.length() > 0L) { "The Gallery Parakeet model is not installed." }
                LocalModelCatalog.verify(context, modelFile)
                val cache = File(context.cacheDir, "mediapipe_asr_cache").apply { mkdirs() }
                val options = AudioTranscriber.AudioTranscriberOptions.builder()
                    .setBaseOptions(
                        BaseOptions.builder().setModelAssetPath(modelFile.absolutePath)
                            .setDelegate(Delegate.CPU).build(),
                    )
                    .setSampleRateHz(SAMPLE_RATE_HZ)
                    .setEnableInterimResults(true)
                    .setModelArchitecture(AudioTranscriber.ModelArchitecture.AUTO)
                    .setCacheDir(cache.absolutePath)
                    .build()
                localTranscriber = withContext(engineDispatcher) {
                    AudioTranscriber.createFromOptions(context, options)
                }
                transcriber = localTranscriber

                val minBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE_HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                )
                check(minBuffer > 0) { "Android could not initialize 16 kHz microphone capture." }
                localRecorder = AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(
                        AudioFormat.Builder().setSampleRate(SAMPLE_RATE_HZ)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
                    )
                    .setBufferSizeInBytes(maxOf(minBuffer, CHUNK_SAMPLES * 2 * 4))
                    .build()
                check(localRecorder.state == AudioRecord.STATE_INITIALIZED) {
                    "Android could not initialize the microphone for Parakeet."
                }
                recorder = localRecorder
                localRecorder.startRecording()
                post { onActivity(true) }
                val pcm = ShortArray(CHUNK_SAMPLES)
                var heardSpeech = false
                var quietSamples = 0L
                var emitted = ""
                val maxSamples = SAMPLE_RATE_HZ * MAX_SECONDS
                var totalSamples = 0L
                while (!closed.get() && totalSamples < maxSamples) {
                    currentCoroutineContext().ensureActive()
                    val count = localRecorder.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                    check(count > 0) { "Microphone capture failed (Android code $count)." }
                    totalSamples += count
                    var energy = 0L
                    val floats = FloatArray(count)
                    for (i in 0 until count) {
                        val sample = pcm[i].toInt()
                        energy += sample.toLong() * sample
                        floats[i] = sample / 32768f
                    }
                    val rms = kotlin.math.sqrt(energy.toDouble() / count).toInt()
                    if (rms >= SPEECH_RMS_THRESHOLD) {
                        heardSpeech = true
                        quietSamples = 0
                    } else if (heardSpeech) {
                        quietSamples += count
                    }
                    val result = withContext(engineDispatcher) {
                        localTranscriber.transcribe(floats, false)
                    }
                    val transcript = result.segments().orEmpty().joinToString(" ") {
                        it.transcript().trim()
                    }.trim()
                    if (transcript.isNotBlank() && transcript != emitted) {
                        emitted = transcript
                        post { if (!closed.get()) onPartial(transcript) }
                    }
                    if (heardSpeech && quietSamples >= SAMPLE_RATE_HZ * SILENCE_SECONDS) break
                }
                localRecorder.stop()
                post { onActivity(false) }
                val finalResult = withContext(engineDispatcher) { localTranscriber.finishStream() }
                val finalText = finalResult.segments().orEmpty()
                    .filter { it.isFinal }
                    .joinToString(" ") { it.transcript().trim() }
                    .ifBlank { finalResult.segments().orEmpty().joinToString(" ") { it.transcript().trim() } }
                    .ifBlank { emitted }
                    .trim()
                if (!closed.get()) {
                    if (finalText.isBlank()) post { onError("No speech detected. Speak clearly and try again.") }
                    else post { onResult(finalText) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (!closed.get()) post {
                    onError(error.message ?: "Parakeet offline recognition failed.")
                }
            } finally {
                post { onActivity(false) }
                recorder = null
                transcriber = null
                runCatching { localRecorder?.stop() }
                localRecorder?.release()
                withContext(kotlinx.coroutines.NonCancellable + engineDispatcher) {
                    runCatching { localTranscriber?.close() }
                }
                engineDispatcher.close()
            }
        }
    }

    private fun post(block: () -> Unit) = main.post(block)

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        recorder?.let { runCatching { it.stop() } }
        job?.cancel()
        job = null
        scope.cancel()
    }

    companion object {
        const val MODEL_FILE = "parakeet_tdt_0.6b_v3_5s_i8_stateful.litertlm"
        private const val SAMPLE_RATE_HZ = 16_000
        private const val CHUNK_SAMPLES = 1_600
        private const val SILENCE_SECONDS = 1.25
        private const val MAX_SECONDS = 90
        private const val SPEECH_RMS_THRESHOLD = 320

        fun installedModel(context: Context, languageTag: String): File? {
            val languages = com.zalmoxis.app.gallery.GalleryParityCatalog
                .find("parakeet-tdt-0-6b-v3")?.languages.orEmpty()
            if (languageTag !in languages) return null
            val file = File(File(context.filesDir, "models"), MODEL_FILE)
            return file.takeIf { it.isFile && it.length() > 0L }
        }
    }
}
