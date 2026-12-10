package com.zalmoxis.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale
import kotlinx.coroutines.*
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.texttospeech.*
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

internal object NeuralTtsAudioPlayback {
    const val SAMPLE_RATE_HZ = 24_000
    private const val CHANNEL_MASK = AudioFormat.CHANNEL_OUT_MONO
    private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    const val PCM_WRITE_CHUNK_BYTES = 4_800

    fun createTrack(): AudioTrack {
        val minimumBuffer = AudioTrack.getMinBufferSize(SAMPLE_RATE_HZ, CHANNEL_MASK, ENCODING)
        check(minimumBuffer > 0) { "Android cannot initialize neural voice audio output." }
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE_HZ)
            .setChannelMask(CHANNEL_MASK)
            .setEncoding(ENCODING)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minimumBuffer, PCM_WRITE_CHUNK_BYTES))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            error("Android could not initialize neural voice playback.")
        }
        try {
            track.play()
            return track
        } catch (error: Exception) {
            runCatching { track.release() }
            throw error
        }
    }
}

/** User-initiated speech with installed, non-network voices only. */
internal class OfflineSpeechOutput(
    private val context: Context,
    private var locale: Locale = Locale.getDefault(),
    private val preferKokoro: Boolean = false,
    private val kokoroVoiceId: String? = null,
    private val mode: VoiceMode = VoiceMode.AUTO,
    private val preferredPack: String? = null,
    private val onState: (ready: Boolean, message: String) -> Unit,
) : AutoCloseable {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var offlineVoice: Voice? = null
    private var closed = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var neural: SpeechSynthesizer? = null
    private var neuralVoice: VoiceInfo? = null
    private var playback: Job? = null
    private var kokoro: EmbeddedKokoro? = null
    private var localLabel = "Local neural voice"
    private val failedPacks = mutableSetOf<String>()
    private var completion: CompletableDeferred<Unit>? = null
    private var neuralAudioTrack: AudioTrack? = null
    private var lastUtterance: String? = null
    private var platformReady = CompletableDeferred<Boolean>()

    private var initialized = CompletableDeferred<Unit>()
    @Volatile private var readyState = false

    suspend fun awaitReady(timeoutMillis: Long = 120_000): Boolean = withTimeout(timeoutMillis) {
        initialized.await()
        readyState
    }
    init { initialize() }
    private fun initialize() {
        scope.launch {
            var resolvedReady = false
            val ready = if ((preferKokoro || preferredPack != null || mode == VoiceMode.QUALITY || mode == VoiceMode.FAST) && prepareKokoro()) true else try {
                val client = SpeechSynthesis.getClient(speechSynthesizerOptions(locale))
                neural = client
                val voices = client.getSupportedVoices(locale)
                val voice = voices.firstOrNull { client.checkStatus(it) == FeatureStatus.AVAILABLE }
                    ?: if (mode == VoiceMode.QUALITY) voices.firstOrNull { client.checkStatus(it) == FeatureStatus.DOWNLOADABLE } else null
                if (voice != null && client.checkStatus(voice) == FeatureStatus.DOWNLOADABLE) {
                    onState(false, "Preparing Google on-device neural voice…")
                    client.download(voice).collect { }
                }
                if (voice != null && client.checkStatus(voice) == FeatureStatus.AVAILABLE) {
                    neuralVoice = voice
                    true
                } else false
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { false }
            if (!closed && ready) {
                resolvedReady = true
                onState(true, if (kokoro != null) "$localLabel ready." else "Google on-device neural voice ready.")
            } else if (!closed) {
                neural?.close()
                neural = null
                if (prepareKokoro()) {
                    resolvedReady = true
                    onState(true, "$localLabel ready.")
                } else {
                    initPlatform()
                    resolvedReady = withTimeoutOrNull(15_000) { platformReady.await() } == true
                    if (!resolvedReady && !platformReady.isCompleted) {
                        onState(false, "Offline speech initialization timed out.")
                    }
                }
            }
            readyState = resolvedReady
            initialized.complete(Unit)
        }
    }

    suspend fun changeLanguage(next: Locale) {
        if(next.language==locale.language && next.country==locale.country) return
        stop()
        kokoro?.close(); kokoro=null
        neural?.close(); neural=null; neuralVoice=null
        engine?.shutdown(); engine=null; offlineVoice=null
        failedPacks.clear()
        locale=next
        initialized=CompletableDeferred()
        readyState=false
        initialize()
        withTimeout(120000){ initialized.await() }
    }

    private suspend fun prepareKokoro(): Boolean {
        if (preferredPack == null) {
            for (model in GalleryTtsModelRuntime.installedFor(context, locale)) {
                val failureKey = "gallery:${model.catalogId}"
                if (failureKey in failedPacks) continue
                try {
                    val local = withContext(Dispatchers.IO) {
                        check(LocalModelCatalog.verify(context, model.file).isNotBlank()) {
                            "Gallery speech model failed its local integrity receipt."
                        }
                        EmbeddedKokoro(
                            context = context,
                            locale = locale,
                            selectedVoice = model.voiceId,
                            modelFileOverride = model.file,
                            voiceOverride = model.voiceId,
                        )
                    }
                    if (closed) { local.close(); return false }
                    kokoro = local
                    localLabel = model.displayName
                    failedPacks.add(failureKey)
                    return true
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { failedPacks.add(failureKey) }
            }
        }
        val extra = ExtraVoicePacks.ordered(mode,preferredPack,ExtraVoicePacks.available(locale).filter { ExtraVoicePacks.installed(context,it) })
        val candidates = mutableListOf<VoicePack?>()
        val hasKokoro = KokoroPack.installed(context) && KokoroVoices.forLocale(locale).isNotEmpty()
        if(hasKokoro && (preferKokoro || mode==VoiceMode.QUALITY) && preferredPack==null) candidates.add(null)
        candidates.addAll(extra)
        if(hasKokoro && !candidates.contains(null)) candidates.add(null)
        for(pack in candidates) {
            val id=pack?.id ?: "kokoro"
            if(id in failedPacks) continue
            try {
                val local = withContext(Dispatchers.IO) {
                    val verified = if (pack == null) KokoroPack.verifyForPlayback(context)
                        else ExtraVoicePacks.verifyForPlayback(context, pack)
                    check(verified) { "Voice model failed integrity verification; reinstall the voice pack." }
                    EmbeddedKokoro(context, locale, kokoroVoiceId, pack)
                }
                if(closed) { local.close(); return false }
                kokoro=local
                localLabel=pack?.title ?: "Kokoro"
                failedPacks.add(id)
                return true
            } catch(e:CancellationException) { throw e }
            catch(_:OutOfMemoryError) {
                failedPacks.add(id)
                return false
            }
            catch(_:Exception) { failedPacks.add(id) }
            catch(_:LinkageError) { failedPacks.add(id) }
        }
        return false
    }

    private fun initPlatform() {
        platformReady = CompletableDeferred()
        val created = TextToSpeech(context.applicationContext) { result ->
            // Some TTS implementations deliver initialization synchronously.
            // Post until the constructor-assigned engine is available.
            mainHandler.post {
                if (!closed) finishInitialization(result)
            }
        }
        engine = created
    }

    private fun finishInitialization(result: Int) {
        val tts = engine ?: return
        if (result != TextToSpeech.SUCCESS) {
            platformReady.complete(false)
            onState(false, "Android speech synthesis failed to initialize. Check the installed text-to-speech engine in Settings.")
            return
        }
        val installed = try {
            tts.voices.orEmpty().filter { voice ->
                !voice.isNetworkConnectionRequired && voice.locale.language == locale.language &&
                    tts.isLanguageAvailable(voice.locale) >= TextToSpeech.LANG_AVAILABLE
            }
        } catch (error: Exception) {
            platformReady.complete(false)
            onState(false, "Cannot inspect installed offline voices: ${error.message}")
            return
        }
        val selected = installed.sortedWith(
            compareByDescending<Voice> { it.locale == locale }
                .thenByDescending { it.quality }
        ).firstOrNull()
        if (selected == null) {
            platformReady.complete(false)
            onState(false, "No offline voice is installed. Download an offline voice in Android Text-to-speech settings.")
            return
        }
        if (tts.setVoice(selected) != TextToSpeech.SUCCESS) {
            platformReady.complete(false)
            onState(false, "Android could not activate its installed offline voice.")
            return
        }
        offlineVoice = selected
        attachListener(tts)
        platformReady.complete(true)
        onState(true, "Offline voice ready (${selected.locale.toLanguageTag()}).")
    }

    private fun attachListener(tts: TextToSpeech) {
        tts.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                mainHandler.post { if (!closed && utteranceId == lastUtterance) { completion?.complete(Unit); onState(true, "Speech finished.") } }
            }
            @Deprecated("Deprecated by Android")
            override fun onError(utteranceId: String?) {
                mainHandler.post { if (!closed && utteranceId == lastUtterance) { completion?.completeExceptionally(IllegalStateException("Speech playback failed.")); onState(true, "Android speech playback failed. Check device audio output.") } }
            }
        })
    }

    suspend fun speakTurn(input: kotlinx.coroutines.channels.ReceiveChannel<String>) {
        val local = kokoro
        if (local == null) {
            val segmenter = VoicePhraseBuffer()
            for (delta in input) for (phrase in segmenter.append(delta)) speakAndAwait(VoiceInteractionPolicy.cleanForSpeech(phrase))
            segmenter.finish()?.let { speakAndAwait(VoiceInteractionPolicy.cleanForSpeech(it)) }
            return
        }
        try { local.speakIncrementally(input) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            local.close(); kokoro = null
            onState(true, "Voice stream failed; recovering with another engine.")
            val segmenter = VoicePhraseBuffer()
            for (delta in input) for (phrase in segmenter.append(delta)) speakAndAwait(VoiceInteractionPolicy.cleanForSpeech(phrase))
            segmenter.finish()?.let { speakAndAwait(VoiceInteractionPolicy.cleanForSpeech(it)) }
        }
    }

    suspend fun speakAndAwait(text: String) {
        if (text.isBlank()) return
        speak(text)
        val pending = completion ?: return
        withTimeout(180_000) { pending.await() }
    }

    fun speak(text: String) {
        if (closed || text.isBlank()) return
        stop()
        completion = CompletableDeferred()
        val pending = completion
        playback = scope.launch {
            var activeNeuralAudioTrack: AudioTrack? = null
            var neuralAudioBytesQueued = 0L
            try {
                val client = neural
                val voice = neuralVoice
                if (client != null && voice != null) {
                    try {
                        var receivedAudio = false
                        client.synthesize(SpeechSynthesizerRequest(
                            input = SpeechSynthesizerRequest.Input.Text(text, voice),
                            audioAttributes = AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                        )).collect { event ->
                            when (event) {
                                is SpeechSynthesizerResponse.AudioAvailable -> {
                                    val bytes = event.audio
                                    if (bytes.isNotEmpty()) {
                                        receivedAudio = true
                                        val track = activeNeuralAudioTrack ?: NeuralTtsAudioPlayback.createTrack().also {
                                            activeNeuralAudioTrack = it
                                            neuralAudioTrack = it
                                        }
                                        withContext(Dispatchers.IO) {
                                            var offset = 0
                                            while (offset < bytes.size) {
                                                ensureActive()
                                                val written = track.write(
                                                    bytes,
                                                    offset,
                                                    minOf(NeuralTtsAudioPlayback.PCM_WRITE_CHUNK_BYTES, bytes.size - offset),
                                                    AudioTrack.WRITE_BLOCKING,
                                                )
                                                check(written > 0) { "Neural voice audio playback stopped." }
                                                offset += written
                                            }
                                        }
                                        neuralAudioBytesQueued += bytes.size
                                    }
                                }
                                is SpeechSynthesizerResponse.Error -> error("Neural synthesis failed.")
                                else -> Unit
                            }
                        }
                        check(receivedAudio) { "Neural voice returned no playable audio." }
                        activeNeuralAudioTrack?.let {
                            awaitNeuralAudioDrain(it, neuralAudioBytesQueued / 2L)
                        }
                        pending?.complete(Unit)
                        return@launch
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {
                        activeNeuralAudioTrack?.let { track ->
                            runCatching { track.stop() }
                            runCatching { track.release() }
                            if (neuralAudioTrack === track) neuralAudioTrack = null
                            activeNeuralAudioTrack = null
                        }
                        client.stop()
                        client.close()
                        neural = null
                        neuralVoice = null
                        onState(true, "Google voice failed; switching to local fallback.")
                    }
                }
                ensureActive()
                while (kokoro != null || prepareKokoro()) {
                    val local = checkNotNull(kokoro)
                    if (!closed) {
                        try {
                            local.speak(text)
                            pending?.complete(Unit)
                            return@launch
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) {
                            local.close()
                            kokoro = null
                            onState(true, "Local neural voice failed; trying another engine.")
                        }
                    }
                }
                ensureActive()
                if (offlineVoice == null) {
                    engine?.shutdown()
                    engine = null
                    initPlatform()
                    check(withTimeout(15000) { platformReady.await() }) { "No compatible offline voice is installed." }
                }
                ensureActive()
                speakPlatform(text)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                pending?.completeExceptionally(e)
                if (!closed) onState(false, e.message ?: "Speech failed.")
            } finally {
                activeNeuralAudioTrack?.let { track ->
                    runCatching { track.stop() }
                    runCatching { track.release() }
                    if (neuralAudioTrack === track) neuralAudioTrack = null
                }
            }
        }
    }

    private suspend fun awaitNeuralAudioDrain(track: AudioTrack, expectedFrames: Long) {
        withContext(Dispatchers.IO) {
            val deadline = android.os.SystemClock.elapsedRealtime() +
                ((expectedFrames * 1000L) / NeuralTtsAudioPlayback.SAMPLE_RATE_HZ) + 250L
            while (
                currentCoroutineContext().isActive &&
                    track.playbackHeadPosition.toLong() in 0L until expectedFrames &&
                    android.os.SystemClock.elapsedRealtime() < deadline
            ) {
                delay(15L)
            }
            ensureActive()
            check(track.playbackHeadPosition.toLong() >= expectedFrames) {
                "Neural voice playback did not drain before its deadline."
            }
        }
    }


    private fun speakPlatform(text: String) {
        val tts = engine
        if (closed || tts == null || offlineVoice == null) {
            completion?.completeExceptionally(IllegalStateException("Offline speech is not ready."))
            onState(false, "Offline speech is not ready. Configure an installed offline voice.")
            return
        }
        tts.setSpeechRate(VoiceInteractionPolicy.speechRate(text))
        val spokenText = text.trim()
        if (spokenText.isEmpty()) return
        val maxLength = TextToSpeech.getMaxSpeechInputLength()
        val chunks = spokenText.chunked(maxLength.coerceAtLeast(1))
        val prefix = "zalmoxis-${System.nanoTime()}"
        lastUtterance = "$prefix-${chunks.lastIndex}"
        chunks.forEachIndexed { index, chunk ->
            val result = tts.speak(
                chunk,
                if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                null,
                "$prefix-$index",
            )
            if (result != TextToSpeech.SUCCESS) {
                completion?.completeExceptionally(IllegalStateException("Could not queue speech."))
                onState(true, "Android could not queue offline speech output.")
                return
            }
        }
    }

    fun stop() {
        completion?.complete(Unit)
        lastUtterance = null
        playback?.cancel()
        playback = null
        neural?.stop()
        neuralAudioTrack?.let { track ->
            runCatching { track.pause() }
            runCatching { track.flush() }
        }
        kokoro?.stop()
        engine?.stop()
    }

    override fun close() {
        if (closed) return
        closed = true
        stop()
        scope.cancel()
        kokoro?.close()
        kokoro = null
        neural?.stop()
        neural?.close()
        neural = null
        neuralVoice = null
        neuralAudioTrack?.let { track -> runCatching { track.release() } }
        neuralAudioTrack = null
        engine?.stop()
        engine?.shutdown()
        engine = null
        offlineVoice = null
    }
}
