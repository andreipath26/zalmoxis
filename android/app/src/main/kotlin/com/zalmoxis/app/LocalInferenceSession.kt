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
    fun candidateBackendLabels(isPixel10Flagship: Boolean): List<String> =
        if (isPixel10Flagship) listOf("CPU") else listOf("GPU", "CPU")

    fun candidateBackends(isPixel10Flagship: Boolean): List<Pair<Backend, String>> =
        candidateBackendLabels(isPixel10Flagship).map { label ->
            (if (label == "GPU") Backend.GPU() else Backend.CPU()) to label
        }
}

internal object LiteRtContextBudget {
    private const val MAX_HISTORY_MESSAGES = 16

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
        for (turn in completed.asReversed().take(MAX_HISTORY_MESSAGES / 2)) {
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
    override var promptByteBudget: Int = 512
        private set
    private data class ConversationState(val native: Conversation)
    private val conversations = LinkedHashMap<String, ConversationState>()
    private var activeModel: ModelCatalogEntry? = null
    private var contextTokenLimit = DEFAULT_MAX_TOKENS
    private var outputTokenLimit = 512
    companion object {
        private const val MAX_ACTIVE_CONVERSATIONS = 2
        private const val DEFAULT_MAX_TOKENS = 1024

    }
    private var engine: Engine? = null
    private val inferenceMutex = Mutex()

    override suspend fun load(context: Context, modelFile: File) = inferenceMutex.withLock {
        withContext(Dispatchers.IO) {
            require(modelFile.isFile && modelFile.extension.equals("litertlm", ignoreCase = true)) {
                "Choose a .litertlm model file."
            }
            closeResources()
            AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.releaseAllBeforeModelLoad()

            val verifiedDigest = LocalModelCatalog.verify(context, modelFile)
            val model = ModelCatalog.entries.firstOrNull {
                it.fileName == modelFile.name &&
                    it.sizeBytes == modelFile.length() &&
                    it.sha256.equals(verifiedDigest, ignoreCase = true)
            }
            val snapshot = DeviceQualificationInspector.capture(context)
            check(snapshot.totalRamGb > 0 && snapshot.availableRamMb > 0) {
                "Could not read device memory. Retry model loading."
            }
            val inferenceBudget = DeviceQualificationPolicy.evaluateBudget(snapshot)
            check(inferenceBudget.allowHeavyInference) {
                inferenceBudget.warningReason ?: "Device conditions currently block local inference."
            }
            if (model != null) {
                check(DeviceQualificationPolicy.isModelCompatible(model, snapshot)) {
                    "This model requires a device with at least ${model.minimumMemoryGb} GB RAM."
                }
            }
            val modelSizeMb = (modelFile.length() - 1) / (1024L * 1024L) + 1
            check(snapshot.availableRamMb > modelSizeMb + maxOf(768L, snapshot.lowMemoryThresholdMb)) {
                "Not enough available memory to load this model safely. Close other apps and retry."
            }
            val maxTokens = model?.maxTokens ?: DEFAULT_MAX_TOKENS
            contextTokenLimit = maxTokens
            outputTokenLimit = inferenceBudget.recommendedMaxTokens
                .coerceIn(1, (maxTokens - 192).coerceAtLeast(1))
            promptByteBudget = ((contextTokenLimit - outputTokenLimit - 192).coerceAtLeast(1) * 4)
            activeModel = model

            // Port Gallery's Pixel 10 LLM accelerator rule: it removes GPU from the
            // compatible accelerator set on Pixel 10 flagship devices. Other devices follow the
            // model's normal GPU-first order, with CPU retained as a fallback.
            val isPixel10Flagship = isPixel10Flagship(context)
            val backends = LiteRtBackendPolicy.candidateBackends(isPixel10Flagship)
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
                    AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.releaseAllBeforeModelLoad()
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
                    val visualReserve = if (imageFile == null) 0 else 1024
                    var occupiedTokens = if (state == null) 0 else runCatching {
                        state!!.native.getTokenCount().coerceAtLeast(0)
                    }.getOrElse {
                        conversationKey?.let(::removeConversation)
                        state = null
                        0
                    }
                    if (state != null && occupiedTokens + promptTokens + outputTokenLimit + 192 + visualReserve > contextTokenLimit) {
                        removeConversation(requireNotNull(conversationKey))
                        state = null
                        occupiedTokens = 0
                    }
                    val availableHistoryTokens = (contextTokenLimit - outputTokenLimit - 192 - promptTokens - visualReserve).coerceAtLeast(0)
                    val isNewConversation = state == null
                    val selectedHistory = if (isNewConversation && imageFile == null && !recoverWithoutHistory) {
                        LiteRtContextBudget.fitHistory(initialHistory, availableHistoryTokens)
                    } else emptyList()
                    val historyTokens = selectedHistory.sumOf { LiteRtContextBudget.estimateTokens(it.content) + 4 }
                    check(promptTokens + historyTokens + outputTokenLimit + 192 + visualReserve <= contextTokenLimit) {
                        "This turn is too long for the selected model context. Shorten it and try again."
                    }
                    val boundedPrompt = prompt
                    val turn = state ?: try {
                        ConversationState(createConversation(activeEngine, selectedHistory))
                    } catch (error: OutOfMemoryError) {
                        AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.releaseAuxiliaryCaches()
                        throw IllegalStateException("Local inference ran out of memory. Close other apps and retry.", error)
                    }
                    if (isNewConversation) {
                        val nativeHistoryTokens = runCatching { turn.native.getTokenCount().coerceAtLeast(0) }.getOrElse { error ->
                            runCatching { turn.native.close() }
                            throw error
                        }
                        if (nativeHistoryTokens + promptTokens + outputTokenLimit + 192 + visualReserve > contextTokenLimit) {
                            runCatching { turn.native.close() }
                            if (selectedHistory.isNotEmpty() && !recoverWithoutHistory) {
                                recoverWithoutHistory = true
                                continue
                            }
                            error("Saved conversation history exceeds the selected model context.")
                        }
                    }
                    if (conversationKey != null && isNewConversation) {
                        conversations[conversationKey] = turn
                        while (conversations.size > MAX_ACTIVE_CONVERSATIONS) {
                            val eldest = conversations.keys.firstOrNull() ?: break
                            if (eldest == conversationKey && conversations.size == 1) break
                            removeConversation(eldest)
                        }
                    }
                    val contents = buildList {
                        imageFile?.let { add(Content.ImageFile(it.absolutePath)) }
                        add(Content.Text(boundedPrompt))
                    }
                    try {
                        val generated = StringBuilder()
                        turn.native.sendMessageAsync(Contents.of(contents)).collect { message ->
                            val text = message.toString()
                            if (text.isNotEmpty()) {
                                generated.append(text)
                                // Mark before emit: a downstream collector can throw from emit itself. Such errors
                                // must propagate to the UI and must never trigger a second inference.
                                emittedOutput = true
                                emit(text)
                            }
                        }
                        occupiedTokens = runCatching { turn.native.getTokenCount().coerceAtLeast(0) }
                            .getOrDefault(occupiedTokens + promptTokens + LiteRtContextBudget.estimateTokens(generated.toString()))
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
                maxOutputToken = outputTokenLimit,
            )
        )


    private fun isPixel10Flagship(context: Context): Boolean {
        val packageManager = context.packageManager
        val hasPixelExperienceFlags = listOf(
            "com.google.android.feature.PIXEL_EXPERIENCE",
            "com.google.android.feature.PIXEL_2024_EXPERIENCE",
            "com.google.android.feature.PIXEL_2025_MIDYEAR_EXPERIENCE",
            "com.google.android.feature.PIXEL_2025_EXPERIENCE",
            "com.google.android.feature.PIXEL_2026_MIDYEAR_EXPERIENCE",
            "com.google.android.feature.PIXEL_2026_EXPERIENCE",
        ).any(packageManager::hasSystemFeature)
        if (hasPixelExperienceFlags) {
            return packageManager.hasSystemFeature("com.google.android.feature.PIXEL_2025_EXPERIENCE") &&
                !packageManager.hasSystemFeature("com.google.android.feature.PIXEL_2026_MIDYEAR_EXPERIENCE") &&
                !packageManager.hasSystemFeature("com.google.android.feature.PIXEL_2026_EXPERIENCE")
        }
        val model = Build.MODEL.orEmpty().lowercase()
        return "pixel 10" in model && "pixel 10a" !in model
    }

    private fun removeConversation(key: String) {
        conversations.remove(key)?.let { state -> runCatching { state.native.close() } }
    }

    private fun closeResources() {
        val oldEngine = engine
        engine = null
        conversations.values.forEach { state -> runCatching { state.native.close() } }
        conversations.clear()
        promptByteBudget = DEFAULT_MAX_TOKENS
        contextTokenLimit = DEFAULT_MAX_TOKENS
        outputTokenLimit = 512
        activeModel = null
        oldEngine?.close()
    }
}
