package com.zalmoxis.app

import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object NativeGguf {
    val available: Boolean by lazy { runCatching { System.loadLibrary("zalmoxis_gguf") }.isSuccess }
    external fun probe(): String?
    external fun cancel(handle: Long)
    external fun open(path: ByteArray, threads: Int, context: Int): Long
    external fun begin(handle: Long, prompt: ByteArray, limit: Int)
    external fun next(handle: Long): ByteArray?
    external fun release(handle: Long)

    fun probeBackend(): String? = if (!available) null else runCatching { probe() }.getOrNull()?.takeIf { it.isNotBlank() }

    fun tryCancel(handle: Long) {
        if (available && handle != 0L) {
            runCatching { cancel(handle) }
        }
    }
}

internal class GgufUtf8Stream {
    private val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE)
    private var tail = byteArrayOf()
    fun append(bytes: ByteArray, end: Boolean = false): String {
        val input = ByteBuffer.wrap(tail + bytes)
        val output = CharBuffer.allocate(input.remaining() + 4)
        decoder.decode(input, output, end).throwIfErrorOnly()
        tail = ByteArray(input.remaining()).also { input.get(it) }
        if (end) decoder.flush(output).throwIfErrorOnly()
        output.flip()
        return output.toString()
    }
    private fun java.nio.charset.CoderResult.throwIfErrorOnly() {
        if (isError) throwException()
        check(!isOverflow)
    }
}

internal class KilnLlamaCppRuntime : OnDeviceInferenceRuntime {
    override val runtimeName = "llama.cpp GGUF"
    override val backendName = "CPU"
    override var promptByteBudget: Int = 512
        private set
    override var contextWindowTokens: Int = 4096
        private set
    private val turns = Mutex()
    private val nativeLock = Any()
    private var handle = 0L
    private var maxTokens = 256

    @Volatile private var closed = false

    override suspend fun load(context: Context, modelFile: File) = withContext(Dispatchers.IO) {
        require(modelFile.isFile && modelFile.extension.equals("gguf", true))
        check(NativeGguf.available) { "Native GGUF backend is unavailable on this ABI." }
        check(NativeGguf.probeBackend() != null) { "Native GGUF backend probe failed on this device." }
        turns.withLock {
            AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.releaseAllBeforeModelLoad()
            synchronized(nativeLock) {
                check(!closed)
                if (handle != 0L) {
                    NativeGguf.tryCancel(handle)
                    NativeGguf.release(handle)
                }
                handle = 0L
                val modelKey = "${modelFile.absolutePath}:${modelFile.length()}"
                val snapshot = DeviceQualificationInspector.capture(context)
                AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.checkAllowed(modelKey, snapshot, modelFile.length())
                val plan = AdaptiveModelLoadPolicy.plan(
                    snapshot = snapshot,
                    modelBytes = modelFile.length(),
                    catalogMinimumGb = null,
                    gpuEligible = false,
                    modelFormat = "gguf",
                    availableProcessors = Runtime.getRuntime().availableProcessors(),
                )
                contextWindowTokens = plan.contextTokens
                val budget = DeviceQualificationPolicy.evaluateBudget(snapshot)
                maxTokens = budget.recommendedMaxTokens.coerceIn(1, if (plan.reducedMemory) 256 else 512)
                promptByteBudget = (plan.contextTokens - maxTokens - 128).coerceAtLeast(256)
                try {
                    handle = NativeGguf.open(
                        modelFile.absolutePath.toByteArray(Charsets.UTF_8),
                        plan.threadCount,
                        plan.contextTokens,
                    )
                    check(handle != 0L) { "Native GGUF backend rejected model allocation." }
                    AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.recordSuccess(modelKey)
                } catch (oom: OutOfMemoryError) {
                    handle = 0L
                    AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.recordFailure(modelKey, snapshot.availableRamMb)
                    throw IllegalStateException(
                        AdaptiveModelLoadPolicy.formatLoadFailureMessage(
                            "GGUF native load ran out of memory.",
                            snapshot,
                            modelFile.length(),
                        ),
                        oom,
                    )
                } catch (error: Exception) {
                    handle = 0L
                    AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.recordFailure(modelKey, snapshot.availableRamMb)
                    throw IllegalStateException(
                        AdaptiveModelLoadPolicy.formatLoadFailureMessage(
                            error.message ?: "GGUF model initialization failed.",
                            snapshot,
                            modelFile.length(),
                        ),
                        error,
                    )
                }
            }
        }
    }

    override fun stream(
        prompt: String,
        imageFile: File?,
        conversationId: String?,
        initialHistory: List<StoredConversationMessage>,
        audioFile: File?,
    ): Flow<String> = flow {
        require(prompt.isNotBlank())
        require(imageFile == null && audioFile == null) { "This GGUF backend supports text only." }
        turns.withLock {
            val current = synchronized(nativeLock) {
                check(!closed && handle != 0L) { "Load a GGUF model first." }
                NativeGguf.begin(handle, prompt.toByteArray(Charsets.UTF_8), maxTokens)
                handle
            }
            val decoder = GgufUtf8Stream()
            try {
                while (true) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val piece = synchronized(nativeLock) {
                        check(!closed && handle == current) { "GGUF model was closed." }
                        NativeGguf.next(current)
                    } ?: break
                    val text = decoder.append(piece)
                    if (text.isNotEmpty()) emit(text)
                }
                val final = decoder.append(byteArrayOf(), true)
                if (final.isNotEmpty()) emit(final)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                synchronized(nativeLock) {
                    if (!closed && handle == current) NativeGguf.tryCancel(current)
                }
                throw cancelled
            }
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun runWarmBenchmark(prompt: String, measuredRuns: Int): List<InferenceSample> {
        require(measuredRuns in 1..10)
        suspend fun run(index: Int): InferenceSample {
            val start = System.nanoTime()
            var first: Long? = null
            var events = 0
            stream(prompt).collect {
                if (first == null) first = (System.nanoTime() - start) / 1_000_000L
                events++
            }
            return InferenceSample(index, first, (System.nanoTime() - start) / 1_000_000L, events)
        }
        run(0)
        return (1..measuredRuns).map { run(it) }
    }

    override fun close() {
        closed = true
        synchronized(nativeLock) {
            if (handle != 0L) {
                NativeGguf.tryCancel(handle)
                NativeGguf.release(handle)
            }
            handle = 0L
        }
    }
}
