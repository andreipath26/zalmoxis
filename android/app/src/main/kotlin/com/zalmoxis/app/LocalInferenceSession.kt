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
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.ModelInfo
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

interface OnDeviceInferenceRuntime : AutoCloseable {
    val runtimeName: String
    val backendName: String
    val promptByteBudget: Int get() = 512

    suspend fun load(context: Context, modelFile: File)
    fun stream(
        prompt: String,
        imageFile: File? = null,
        conversationId: String? = null,
        initialContext: String? = null,
    ): Flow<String>
    suspend fun runWarmBenchmark(
        prompt: String,
        measuredRuns: Int = 3,
    ): List<InferenceSample>
}

object LocalInferenceRuntimeFactory {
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
    fun shouldRetryWithFreshConversation(error: Throwable, attempt: Long): Boolean =
        attempt == 0L && generateSequence(error) { it.cause }.any { cause ->
            cause.message.orEmpty().contains("Status Code: 13") &&
                cause.message.orEmpty().contains("Task failed with state: 7")
        }
}

/** LiteRT-LM adapter; model output cannot directly execute tools or change permissions. */
internal object LiteRtBackendPolicy {
    fun candidateBackendLabels(snapshot: DeviceSnapshot): List<String> {
        val tryGpu = snapshot.thermalTier == ThermalTier.NOMINAL &&
            !snapshot.powerSaveMode &&
            (snapshot.batteryPercent == null || snapshot.batteryPercent >= 25) &&
            !snapshot.lowMemory
        return if (tryGpu) listOf("GPU", "CPU") else listOf("CPU")
    }

    fun candidateBackends(snapshot: DeviceSnapshot): List<Pair<Backend, String>> =
        candidateBackendLabels(snapshot).map { label ->
            when (label) {
                "GPU" -> Backend.GPU() to "GPU"
                else -> Backend.CPU() to "CPU"
            }
        }
}

class LiteRtLmRuntime : OnDeviceInferenceRuntime {
    override val runtimeName: String = "LiteRT-LM"
    override var backendName: String = "CPU"
        private set
    override var promptByteBudget: Int = 512
        private set
    private var contextTokenLimit: Int = DEFAULT_MAX_TOKENS
    private data class ConversationState(val native: Conversation)
    private val conversations = LinkedHashMap<String, ConversationState>()
    private var activeModel: ModelCatalogEntry? = null
    companion object {
        private const val MAX_ACTIVE_CONVERSATIONS = 2
        private const val DEFAULT_MAX_TOKENS = 1024
        private const val DEFAULT_MAX_OUTPUT_TOKENS = 1024

    }
    private var engine: Engine? = null
    private val inferenceMutex = Mutex()

    @OptIn(ExperimentalApi::class)
    override suspend fun load(context: Context, modelFile: File) = inferenceMutex.withLock {
        withContext(Dispatchers.IO) {
            require(modelFile.isFile && modelFile.extension.equals("litertlm", ignoreCase = true)) {
                "Choose a .litertlm model file."
            }
            closeResources()

            val model = ModelCatalog.entries.firstOrNull {
                it.fileName == modelFile.name && it.sizeBytes == modelFile.length()
            }
            val maxTokens = model?.maxTokens ?: DEFAULT_MAX_TOKENS
            activeModel = model
            val supportsSpeculativeDecoding = runCatching {
                ModelInfo.from(modelFile.absolutePath).use { info ->
                    info is ModelInfo.Llm && info.hasSpeculativeDecodingSupport()
                }
            }.getOrDefault(false)

            val speculativeDecodingEnabled = supportsSpeculativeDecoding && model?.speculativeDecodingEnabled == true

            // Port Gallery's Pixel 10 LLM accelerator rule: it removes GPU from the
            // compatible accelerator set on Pixel 10 flagship devices. Other devices follow the
            // model's normal GPU-first order, with CPU retained as a fallback.
            val isPixel10Flagship = isPixel10Flagship(context)
            val backends = if (isPixel10Flagship) {
                listOf(Backend.CPU() to "CPU")
            } else {
                listOf(Backend.GPU() to "GPU", Backend.CPU() to "CPU")
            }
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
                    ExperimentalFlags.enableSpeculativeDecoding = speculativeDecodingEnabled
                    candidate.initialize()
                    engine = candidate
                    backendName = label
                    contextTokenLimit = maxTokens
                    promptByteBudget = maxTokens
                    AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.recordSuccess(
                        "${modelFile.absolutePath}:${modelFile.length()}"
                    )
                    return@withContext
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    runCatching { candidate?.close() }
                    throw cancelled
                } catch (error: Exception) {
                    runCatching { candidate?.close() }
                    failures += "$label: ${error.message ?: error.javaClass.simpleName}"
                } finally {
                    ExperimentalFlags.enableSpeculativeDecoding = false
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
        initialContext: String?,
    ): Flow<String> {
        require(prompt.isNotBlank()) { "Enter a message first." }
        return flow {
            inferenceMutex.withLock {
                val activeEngine = checkNotNull(engine) { "Load a local model first." }
                val conversationKey = conversationId?.trim()?.takeIf { it.isNotEmpty() }
                var retryAttempt = 0L
                var emittedOutput = false
                while (true) {
                    var state = conversationKey?.let { conversations[it] }
                    // Gallery submits the user's current turn directly. LiteRT-LM keeps the
                    // conversation state itself; persisted UI history is not serialized back in.
                    val isNewConversation = state == null
                    val boundedPrompt = prompt
                    val turn = state ?: ConversationState(createConversation(activeEngine))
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
                        turn.native.sendMessageStream(
                            Contents.of(contents),
                            maxOutputToken = DEFAULT_MAX_OUTPUT_TOKENS,
                        ).collect { message ->
                            val text = message.toString()
                            if (text.isNotEmpty()) {
                                emit(text)
                                emittedOutput = true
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
                    } catch (error: Exception) {
                        if (conversationKey != null) removeConversation(conversationKey)
                        else runCatching { turn.native.close() }
                        if (!emittedOutput && LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(error, retryAttempt)) {
                            retryAttempt += 1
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

    private fun createConversation(activeEngine: Engine): Conversation =
        activeEngine.createConversation(
            ConversationConfig(
                samplerConfig = SamplerConfig(
                    topK = activeModel?.topK ?: 64,
                    topP = (activeModel?.topP ?: 0.95f).toDouble(),
                    temperature = (activeModel?.temperature ?: 1.0f).toDouble(),
                ),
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
        activeModel = null
        oldEngine?.close()
    }
}
