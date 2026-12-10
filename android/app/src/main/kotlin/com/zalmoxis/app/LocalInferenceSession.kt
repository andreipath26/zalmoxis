package com.zalmoxis.app

import android.content.Context
import android.os.Build
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

// Adapted from Google AI Edge Gallery Utils.kt at f897c22 (Apache-2.0).
private val pixelExperienceFeatures = listOf(
    "com.google.android.feature.PIXEL_EXPERIENCE",
    "com.google.android.feature.PIXEL_2024_EXPERIENCE",
    "com.google.android.feature.PIXEL_2025_MIDYEAR_EXPERIENCE",
    "com.google.android.feature.PIXEL_2025_EXPERIENCE",
    "com.google.android.feature.PIXEL_2026_MIDYEAR_EXPERIENCE",
    "com.google.android.feature.PIXEL_2026_EXPERIENCE",
    "com.google.android.feature.PIXEL_2027_MIDYEAR_EXPERIENCE",
    "com.google.android.feature.PIXEL_2027_EXPERIENCE",
)

private fun matchesPixelGeneration(
    context: Context?,
    requiredFeature: String,
    excludedFeatures: List<String>,
    modelPredicate: (String) -> Boolean,
): Boolean {
    if (context != null && pixelExperienceFeatures.any(context.packageManager::hasSystemFeature)) {
        val packageManager = context.packageManager
        return packageManager.hasSystemFeature(requiredFeature) &&
            excludedFeatures.none(packageManager::hasSystemFeature)
    }
    val model = Build.MODEL?.lowercase(Locale.ROOT) ?: return false
    return modelPredicate(model)
}

data class InferenceSample(
    val run: Int,
    val firstTextMs: Long?,
    val totalMs: Long,
    val streamEvents: Int,
)

internal interface OnDeviceInferenceRuntime : AutoCloseable {
    val runtimeName: String
    val backendName: String
    val promptByteBudget: Int get() = 512

    suspend fun load(context: Context, modelFile: File)
    fun stream(
        prompt: String,
        imageFile: File? = null,
        conversationId: String? = null,
        initialHistory: List<StoredConversationMessage> = emptyList(),
    ): Flow<String>
    suspend fun runWarmBenchmark(
        prompt: String,
        measuredRuns: Int = 3,
    ): List<InferenceSample>
}

internal object LocalInferenceRuntimeFactory {
    fun createFor(modelFile: File): OnDeviceInferenceRuntime {
        val ext = modelFile.extension.lowercase()
        return when (ext) {
            "litertlm" -> LiteRtLmRuntime()
            "gguf" -> KilnLlamaCppRuntime()
            else -> error("No local runtime is registered for format '.$ext'. Supported: .litertlm, .gguf")
        }
    }
}

internal object LiteRtTaskRecoveryPolicy {
    // A native conversation is discarded after every failed turn. Retry once on a clean
    // conversation only when no text escaped to the UI, so callers never see duplicate output.
    fun shouldRetryWithFreshConversation(error: Throwable, attempt: Long): Boolean =
        attempt == 0L && error !is kotlinx.coroutines.CancellationException
}

internal object LiteRtBackendPolicy {
    fun candidateBackendLabels(
        configuredAccelerators: List<String>,
        isPixel10Flagship: Boolean,
    ): List<String> {
        val configured = configuredAccelerators.map { it.trim().uppercase(Locale.ROOT) }
            .filter { it == "GPU" || it == "CPU" }
        // Gallery removes GPU from Pixel 10 LLM model accelerator metadata, then uses
        // the first configured accelerator. If the list becomes empty, Gallery keeps its
        // default accelerator (GPU).
        val compatible = if (isPixel10Flagship) configured.filterNot { it == "GPU" } else configured
        return (compatible.ifEmpty { listOf("GPU") }).take(1)
    }

    fun candidateBackends(
        configuredAccelerators: List<String>,
        isPixel10Flagship: Boolean,
    ): List<Pair<Backend, String>> =
        candidateBackendLabels(configuredAccelerators, isPixel10Flagship).map { label ->
            (if (label == "GPU") Backend.GPU() else Backend.CPU()) to label
        }
}

internal object LiteRtContextBudget {
    // LiteRT-LM exposes native conversation token counts but not a tokenizer for arbitrary
    // text. Use this estimate to prune stored history; native counts and maxNumTokens enforce
    // the active conversation's actual context budget.
    fun estimateTokens(text: String): Int {
        var tokens = 0
        var asciiRun = 0
        fun flushAscii() {
            if (asciiRun > 0) tokens += (asciiRun + 3) / 4
            asciiRun = 0
        }
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            index += Character.charCount(codePoint)
            when {
                codePoint in 0x30..0x39 || codePoint in 0x41..0x5A || codePoint in 0x61..0x7A -> asciiRun++
                Character.isWhitespace(codePoint) -> flushAscii()
                else -> {
                    flushAscii()
                    if (!Character.isISOControl(codePoint)) tokens++
                }
            }
        }
        flushAscii()
        return tokens
    }

    fun dropOldestTurn(messages: List<StoredConversationMessage>): List<StoredConversationMessage> =
        if (messages.size >= 2) messages.drop(2) else emptyList()

    fun fitHistory(messages: List<StoredConversationMessage>, availableTokens: Int): List<StoredConversationMessage> {
        val completed = mutableListOf<List<StoredConversationMessage>>()
        var pendingUser: StoredConversationMessage? = null
        for (message in messages) {
            when (message.role.lowercase()) {
                "user" -> pendingUser = message
                "assistant" -> {
                    val user = pendingUser
                    if (user != null) completed += listOf(user, message)
                    pendingUser = null
                }
            }
        }

        var remaining = availableTokens.coerceAtLeast(0)
        val selected = ArrayDeque<List<StoredConversationMessage>>()
        for (turn in completed.asReversed()) {
            val cost = turn.sumOf { estimateTokens(it.content) + 4 }
            if (cost > remaining) break
            selected.addFirst(turn)
            remaining -= cost
        }
        return selected.flatMap { it }
    }
}

/** LiteRT-LM adapter; model output cannot directly execute tools or change permissions. */
internal class LiteRtLmRuntime : OnDeviceInferenceRuntime {
    override val runtimeName: String = "LiteRT-LM"
    override var backendName: String = "CPU"
        private set
    private data class ConversationState(val native: Conversation)
    private val conversations = LinkedHashMap<String, ConversationState>()
    private var activeModel: ModelCatalogEntry? = null
    private var contextTokenLimit = DEFAULT_MAX_TOKENS
    companion object {
        private const val MAX_ACTIVE_CONVERSATIONS = 2
        private const val DEFAULT_MAX_TOKENS = 1024
        private const val CONTEXT_GENERATION_RESERVE = 192

    }
    private var engine: Engine? = null
    private val inferenceMutex = Mutex()

    override suspend fun load(context: Context, modelFile: File) = inferenceMutex.withLock {
        withContext(Dispatchers.IO) {
            require(modelFile.isFile && modelFile.extension.equals("litertlm", ignoreCase = true)) {
                "Choose a .litertlm model file."
            }
            closeResources()
            // MainActivity verifies the catalog hash before invoking this runtime.
            val model = ModelCatalog.entries.firstOrNull {
                it.fileName == modelFile.name && it.sizeBytes == modelFile.length()
            }
            // Gallery's allowlist minimum RAM is model compatibility metadata. Do not add a
            // separate free-memory, battery, thermal, or power-save admission heuristic here.
            val snapshot = DeviceQualificationInspector.capture(context)
            if (model != null) {
                check(DeviceQualificationPolicy.isModelCompatible(model, snapshot)) {
                    "This model requires a device with at least ${model.minimumMemoryGb} GB RAM."
                }
            }
            val maxTokens = model?.maxTokens ?: DEFAULT_MAX_TOKENS
            contextTokenLimit = maxTokens
            activeModel = model

            // Port Gallery's Pixel 10 LLM accelerator rule: it removes GPU from the
            // compatible accelerator set on Pixel 10 flagship devices. Other devices follow the
            // model's normal GPU-first order, with CPU retained as a fallback.
            val isPixel10Flagship = isPixel10Flagship(context)
            val backends = LiteRtBackendPolicy.candidateBackends(
                configuredAccelerators = model?.accelerators ?: listOf("gpu"),
                isPixel10Flagship = isPixel10Flagship,
            )
            val failures = mutableListOf<String>()
            for ((backend, label) in backends) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                var candidate: Engine? = null
                try {
                    val config = EngineConfig(
                        modelPath = modelFile.absolutePath,
                        backend = backend,
                        visionBackend = if ("image" in model?.modalities.orEmpty()) Backend.GPU() else null,
                        audioBackend = if ("audio" in model?.modalities.orEmpty()) Backend.CPU() else null,
                        maxNumTokens = maxTokens,
                        cacheDir = null,
                    )
                    candidate = Engine(config)
                    candidate.initialize()
                    engine = candidate
                    backendName = label
                    return@withContext
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    runCatching { candidate?.close() }
                    throw cancelled
                } catch (error: OutOfMemoryError) {
                    runCatching { candidate?.close() }
                    throw IllegalStateException(
                        "Local $label initialization ran out of memory. Close other apps and retry.",
                        error,
                    )
                } catch (error: Exception) {
                    runCatching { candidate?.close() }
                    failures += "$label: ${error.message ?: error.javaClass.simpleName}"
                }
            }
            throw IllegalStateException(
                "LiteRT-LM initialization failed (${failures.joinToString("; ")})."
            )
        }
    }

    override fun stream(
        prompt: String,
        imageFile: File?,
        conversationId: String?,
        initialHistory: List<StoredConversationMessage>,
    ): Flow<String> {
        require(prompt.isNotBlank()) { "Enter a message first." }
        return flow {
            inferenceMutex.withLock {
                val activeEngine = checkNotNull(engine) { "Load a local model first." }
                val conversationKey = conversationId?.trim()?.takeIf { it.isNotEmpty() }
                var retryAttempt = 0L
                var emittedOutput = false
                var recoverWithoutHistory = false
                while (true) {
                    var state = conversationKey?.let { conversations[it] }
                    val promptTokens = LiteRtContextBudget.estimateTokens(prompt)
                    var occupiedTokens = if (state == null) 0 else runCatching {
                        state!!.native.getTokenCount().coerceAtLeast(0)
                    }.getOrElse {
                        conversationKey?.let(::removeConversation)
                        state = null
                        0
                    }
                    if (state != null && occupiedTokens + promptTokens + CONTEXT_GENERATION_RESERVE > contextTokenLimit) {
                        removeConversation(requireNotNull(conversationKey))
                        state = null
                        occupiedTokens = 0
                    }
                    val availableHistoryTokens = (contextTokenLimit - CONTEXT_GENERATION_RESERVE - promptTokens).coerceAtLeast(0)
                    val isNewConversation = state == null
                    val selectedHistory = if (isNewConversation && !recoverWithoutHistory) {
                        LiteRtContextBudget.fitHistory(initialHistory, availableHistoryTokens)
                    } else emptyList()
                    check(promptTokens + CONTEXT_GENERATION_RESERVE <= contextTokenLimit) {
                        "This turn is too long for the selected model context. Shorten it and try again."
                    }
                    var historyToRestore = selectedHistory
                    var turn = state
                    if (turn == null) {
                        while (true) {
                            val createdTurn = try {
                                ConversationState(createConversation(activeEngine, historyToRestore))
                            } catch (error: OutOfMemoryError) {
                                AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.releaseAuxiliaryCaches()
                                throw IllegalStateException(
                                    "Local inference ran out of memory. Close other apps and retry.",
                                    error,
                                )
                            }
                            turn = createdTurn
                            val nativeHistoryTokens = try {
                                createdTurn.native.getTokenCount().coerceAtLeast(0)
                            } catch (error: Exception) {
                                runCatching { createdTurn.native.close() }
                                throw error
                            }
                            if (nativeHistoryTokens + promptTokens + CONTEXT_GENERATION_RESERVE <= contextTokenLimit) {
                                break
                            }
                            runCatching { createdTurn.native.close() }
                            if (historyToRestore.isEmpty()) {
                                error("This turn is too long for the selected model context. Shorten it and try again.")
                            }
                            // The estimate only chooses a starting point. LiteRT's token count is
                            // authoritative; remove oldest complete turns until it fits.
                            historyToRestore = LiteRtContextBudget.dropOldestTurn(historyToRestore)
                        }
                    }
                    val activeTurn = checkNotNull(turn)
                    if (conversationKey != null && isNewConversation) {
                        conversations[conversationKey] = activeTurn
                        while (conversations.size > MAX_ACTIVE_CONVERSATIONS) {
                            val eldest = conversations.keys.firstOrNull() ?: break
                            if (eldest == conversationKey && conversations.size == 1) break
                            removeConversation(eldest)
                        }
                    }
                    val contents = buildList {
                        imageFile?.let { add(Content.ImageFile(it.absolutePath)) }
                        add(Content.Text(prompt))
                    }
                    try {
                        val generated = StringBuilder()
                        activeTurn.native.sendMessageAsync(Contents.of(contents)).collect { message ->
                            val text = message.toString()
                            if (text.isNotEmpty()) {
                                generated.append(text)
                                // Mark before emit: a downstream collector can throw from emit itself. Such errors
                                // must propagate to the UI and must never trigger a second inference.
                                emittedOutput = true
                                emit(text)
                            }
                        }
                        if (conversationKey == null) {
                            runCatching { turn.native.close() }
                        } else {
                            conversations.remove(conversationKey)
                            conversations[conversationKey] = turn
                        }
                        break
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        if (conversationKey != null) removeConversation(conversationKey)
                        else runCatching { turn.native.close() }
                        throw cancelled
                    } catch (error: OutOfMemoryError) {
                        if (conversationKey != null) removeConversation(conversationKey)
                        else runCatching { turn.native.close() }
                        AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.releaseAuxiliaryCaches()
                        throw IllegalStateException("Local inference ran out of memory. Close other apps and retry.", error)
                    } catch (error: Exception) {
                        if (conversationKey != null) removeConversation(conversationKey)
                        else runCatching { turn.native.close() }
                        if (!emittedOutput && LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(error, retryAttempt)) {
                            retryAttempt += 1
                            // A fresh native session also gets a smaller prompt state. If stale
                            // restored turns caused the failure, retry the current request alone.
                            recoverWithoutHistory = true
                            continue
                        }
                        throw error
                    }
                }
            }
        }
    }

    override suspend fun runWarmBenchmark(
        prompt: String,
        measuredRuns: Int,
    ): List<InferenceSample> =
        withContext(Dispatchers.IO) {
            require(prompt.isNotBlank()) { "Benchmark prompt cannot be blank." }
            require(measuredRuns > 0) { "At least one measured run is required." }
            inferenceMutex.withLock {
                val activeEngine = checkNotNull(engine) { "Load a local model first." }

                suspend fun runOnce(run: Int): InferenceSample {
                    val activeConversation = createConversation(activeEngine)
                    val startedAt = System.nanoTime()
                    var firstTextMs: Long? = null
                    var streamEvents = 0
                    try {
                        activeConversation.sendMessageAsync(prompt).collect { message ->
                            val text = message.toString()
                            if (firstTextMs == null && text.isNotEmpty()) {
                                firstTextMs = (System.nanoTime() - startedAt) / 1_000_000L
                            }
                            streamEvents += 1
                        }
                    } finally {
                        runCatching { activeConversation.close() }
                    }
                    val totalMs = (System.nanoTime() - startedAt) / 1_000_000L
                    return InferenceSample(run, firstTextMs, totalMs, streamEvents)
                }

                runOnce(0) // Warm-up is excluded from the reported measurements.
                val samples = mutableListOf<InferenceSample>()
                for (run in 1..measuredRuns) samples += runOnce(run)
                samples
            }
        }

    override fun close() = closeResources()

    private fun createConversation(
        activeEngine: Engine,
        initialHistory: List<StoredConversationMessage> = emptyList(),
    ): Conversation =
        activeEngine.createConversation(
            ConversationConfig(
                initialMessages = initialHistory.mapNotNull { message ->
                    when (message.role.lowercase()) {
                        "user" -> Message.user(message.content)
                        "assistant" -> Message.model(message.content)
                        else -> null
                    }
                },
                samplerConfig = SamplerConfig(
                    topK = activeModel?.topK ?: 64,
                    topP = (activeModel?.topP ?: 0.95f).toDouble(),
                    temperature = (activeModel?.temperature ?: 1.0f).toDouble(),
                ),
            )
        )


    private fun isPixel10Flagship(context: Context): Boolean =
        matchesPixelGeneration(
            context = context,
            requiredFeature = "com.google.android.feature.PIXEL_2025_EXPERIENCE",
            excludedFeatures = listOf(
                "com.google.android.feature.PIXEL_2026_MIDYEAR_EXPERIENCE",
                "com.google.android.feature.PIXEL_2026_EXPERIENCE",
            ),
            modelPredicate = { model -> "pixel 10" in model && "pixel 10a" !in model },
        )

    private fun removeConversation(key: String) {
        conversations.remove(key)?.let { state -> runCatching { state.native.close() } }
    }

    private fun closeResources() {
        val oldEngine = engine
        engine = null
        conversations.values.forEach { state -> runCatching { state.native.close() } }
        conversations.clear()
        contextTokenLimit = DEFAULT_MAX_TOKENS
        activeModel = null
        oldEngine?.close()
    }
}
