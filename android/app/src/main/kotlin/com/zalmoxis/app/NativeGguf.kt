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

class KilnLlamaCppRuntime : OnDeviceInferenceRuntime {
    override val runtimeName = "llama.cpp GGUF"
    override val backendName = "CPU"
    private val turns = Mutex()
    private val nativeLock = Any()
    private var handle = 0L
    private var maxTokens = 256
    @Volatile private var closed = false

    override suspend fun load(context: Context, modelFile: File) = withContext(Dispatchers.IO) {
        require(modelFile.isFile && modelFile.extension.equals("gguf", true))
        check(NativeGguf.available) { "Native GGUF backend is unavailable on this ABI." }
        check(NativeGguf.probeBackend() != null) { "Native GGUF backend probe failed on this device." }
        val snapshot = DeviceQualificationInspector.capture(context)
        val budget = DeviceQualificationPolicy.evaluateBudget(snapshot)
        check(budget.allowHeavyInference) { budget.warningReason ?: "Insufficient device resources." }
        check(modelFile.length() + 768L * 1024 * 1024 <= snapshot.availableRamMb * 1024 * 1024) {
            "Insufficient available RAM for this GGUF model."
        }
        turns.withLock {
            synchronized(nativeLock) {
                check(!closed)
                if (handle != 0L) {
                    NativeGguf.tryCancel(handle)
                    NativeGguf.release(handle)
                }
                handle = 0L
                maxTokens = budget.recommendedMaxTokens.coerceIn(1, 512)
                handle = NativeGguf.open(modelFile.absolutePath.toByteArray(Charsets.UTF_8),
                    Runtime.getRuntime().availableProcessors().coerceIn(1, 4), 2048)
                check(handle != 0L)
            }
        }
    }

    override fun stream(prompt: String, imageFile: File?): Flow<String> = flow {
        require(prompt.isNotBlank())
        require(imageFile == null) { "This GGUF backend supports text only." }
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
