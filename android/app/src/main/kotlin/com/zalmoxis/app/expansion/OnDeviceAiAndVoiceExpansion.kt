package com.zalmoxis.app.expansion

import java.security.MessageDigest
import java.util.Locale

/**
 * 50-Point Expansion — Batch 1 (#1–#10): On-Device AI, Models & Voice.
 */

// #1: Native llama.cpp ABI & .so discovery + fail-closed diagnostic
data class NativeRuntimeDiagnostic(
    val supportedAbis: List<String>,
    val expectedLibraryName: String,
    val libraryFound: Boolean,
    val readyForInference: Boolean,
    val diagnosticMessage: String,
)

object NativeRuntimeBridge {
    fun inspect(
        supportedAbis: List<String> = listOf("arm64-v8a"),
        nativeLibraryDirFiles: Set<String> = emptySet(),
        libraryName: String = "libzalmoxis_gguf.so",
        /** Result of an actual JNI initialization + model-free self-test; never inferred from file presence. */
        runtimeInitialized: Boolean = false,
    ): NativeRuntimeDiagnostic {
        val hasArm64 = supportedAbis.any { it.equals("arm64-v8a", ignoreCase = true) }
        val found = nativeLibraryDirFiles.contains(libraryName)
        val ready = hasArm64 && found && runtimeInitialized
        val msg = when {
            !hasArm64 -> "Unavailable: device ABI $supportedAbis lacks arm64-v8a for $libraryName."
            !found -> "Unavailable: $libraryName is not bundled in this build (llama.cpp NDK/JNI integration pending). LiteRT-LM remains the active runtime."
            !runtimeInitialized -> "Not verified: $libraryName is present but JNI initialization has not succeeded. LiteRT-LM remains the active runtime."
            else -> "Ready: $libraryName initialized for arm64-v8a."
        }
        return NativeRuntimeDiagnostic(
            supportedAbis = supportedAbis,
            expectedLibraryName = libraryName,
            libraryFound = found,
            readyForInference = ready,
            diagnosticMessage = msg,
        )
    }
}

// #2: Qualcomm QNN / Vulkan GPU delegate selector
enum class InferenceDelegate { QNN_NPU, VULKAN_GPU, CPU_NEON }

object GpuDelegatePolicy {
    fun selectDelegate(
        socVendor: String,
        hasVulkan: Boolean,
        batteryPercent: Int,
        thermalSevere: Boolean,
        /** True only after the QNN HTP backend actually initialized; a Qualcomm SoC name is not evidence. */
        qnnBackendVerified: Boolean = false,
    ): InferenceDelegate {
        if (thermalSevere || batteryPercent < 15) return InferenceDelegate.CPU_NEON
        val qualcomm = socVendor.contains("qualcomm", ignoreCase = true) || socVendor.contains("snapdragon", ignoreCase = true)
        if (qualcomm && qnnBackendVerified) return InferenceDelegate.QNN_NPU
        if (hasVulkan) return InferenceDelegate.VULKAN_GPU
        return InferenceDelegate.CPU_NEON
    }
}

// #3: Resumable SHA-256 model downloader contract
data class ResumableDownloadPlan(
    val modelId: String,
    val existingBytes: Long,
    val totalBytes: Long,
    val rangeHeader: String?,
    val expectedSha256: String,
    val hasSufficientStorage: Boolean,
)

object ResumableModelDownloader {
    fun buildPlan(
        modelId: String,
        existingBytes: Long,
        totalBytes: Long,
        freeStorageBytes: Long,
        expectedSha256: String,
    ): ResumableDownloadPlan {
        val safeExisting = existingBytes.coerceAtLeast(0L).coerceAtMost(totalBytes)
        val remaining = (totalBytes - safeExisting).coerceAtLeast(0L)
        val range = if (safeExisting in 1 until totalBytes) "bytes=$safeExisting-" else null
        return ResumableDownloadPlan(
            modelId = modelId,
            existingBytes = safeExisting,
            totalBytes = totalBytes,
            rangeHeader = range,
            expectedSha256 = expectedSha256.lowercase(Locale.US),
            hasSufficientStorage = freeStorageBytes >= remaining + 128L * 1024L * 1024L,
        )
    }

    fun verifySha256(bytes: ByteArray, expectedHex: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val actual = digest.joinToString("") { "%02x".format(it) }
        return actual.equals(expectedHex.trim(), ignoreCase = true)
    }
}

// #4: KV-cache prompt-prefix hash cache
class PromptPrefixCache(private val maxEntries: Int = 16) {
    private val cache = LinkedHashMap<String, Int>(maxEntries, 0.75f, true)

    fun keyFor(personaId: String, systemPrompt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$personaId::$systemPrompt".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    fun lookupOrInsert(personaId: String, systemPrompt: String, tokenCount: Int): Pair<Boolean, Int> {
        val k = keyFor(personaId, systemPrompt)
        val existing = cache[k]
        if (existing != null) return true to existing
        if (cache.size >= maxEntries) {
            val eldest = cache.keys.firstOrNull()
            if (eldest != null) cache.remove(eldest)
        }
        cache[k] = tokenCount
        return false to tokenCount
    }
}

// #5: Speculative decoding draft + verifier pairing
data class SpeculativePair(
    val draftModelId: String,
    val verifierModelId: String,
    val compatible: Boolean,
    val estimatedSpeedup: Double,
)

object SpeculativeDecodingPolicy {
    fun evaluatePair(
        draftModelId: String,
        draftFamily: String,
        draftParamsB: Double,
        verifierModelId: String,
        verifierFamily: String,
        verifierParamsB: Double,
    ): SpeculativePair {
        val sameFamily = draftFamily.equals(verifierFamily, ignoreCase = true)
        val ratioOk = draftParamsB > 0.0 && verifierParamsB / draftParamsB >= 3.0
        val compatible = sameFamily && ratioOk
        val speedup = if (compatible) 1.65 else 1.0
        return SpeculativePair(draftModelId, verifierModelId, compatible, speedup)
    }
}

// #6: Neural Voice Pack registry (Piper / Kokoro ONNX TTS + Whisper / Moonshine STT)
data class NeuralVoicePack(
    val id: String,
    val engine: String,
    val kind: String, // "tts" or "stt"
    val locale: String,
    val sha256: String,
    val installed: Boolean,
)

object NeuralVoicePackManager {
    // These are candidate integrations, not downloadable artifacts. No trusted full
    // asset digests or working runtimes have been established for these entries.
    // The production LiteRT voice packs are managed separately by KokoroPack
    // and ExtraVoicePacks. Never promote a candidate merely from its ID.
    @Suppress("UNUSED_PARAMETER")
    fun defaultCatalog(installedIds: Set<String> = emptySet()): List<NeuralVoicePack> = listOf(
        NeuralVoicePack("kokoro-en-v0.19", "Kokoro-ONNX", "tts", "en-US", "", false),
        NeuralVoicePack("piper-en-amy-low", "Piper-ONNX", "tts", "en-US", "", false),
        NeuralVoicePack("moonshine-tiny-en", "Moonshine-ONNX", "stt", "en-US", "", false),
        NeuralVoicePack("whisper-tiny-q5", "Whisper.cpp", "stt", "multi", "", false),
    )

    fun activeTtsEngine(installedIds: Set<String>): String =
        defaultCatalog(installedIds).firstOrNull { it.kind == "tts" && it.installed }?.engine ?: "Android-System-TTS"
}

// #7: Wake-word & Quick Settings tile energy-budget gate
object WakeWordAndTilePolicy {
    fun canEnableAlwaysOnWakeWord(batteryPercent: Int, powerSaveMode: Boolean, micPermissionGranted: Boolean): Boolean =
        micPermissionGranted && !powerSaveMode && batteryPercent >= 20
}

// #8: Streaming sentence-boundary TTS chunker
object StreamingVoiceChunker {
    fun extractSpeakableChunks(buffer: String): Pair<List<String>, String> {
        val chunks = mutableListOf<String>()
        var start = 0
        for (i in buffer.indices) {
            val c = buffer[i]
            if (c == '.' || c == '!' || c == '?' || c == '\n') {
                val part = buffer.substring(start, i + 1).trim()
                if (part.length >= 4) {
                    chunks.add(part)
                    start = i + 1
                }
            }
        }
        val remainder = buffer.substring(start)
        return chunks to remainder
    }
}

// #9: Thermal & battery governor
data class GovernorDecision(
    val maxContextTokens: Int,
    val preferSmallOrCloudModel: Boolean,
    val reason: String,
)

object ThermalBatteryGovernor {
    fun evaluate(batteryPercent: Int, isCharging: Boolean, thermalLevel: Int): GovernorDecision {
        if (!isCharging && batteryPercent < 15) {
            return GovernorDecision(2048, true, "Battery below 15% on battery power")
        }
        if (thermalLevel >= 4) { // PowerManager.THERMAL_STATUS_SEVERE
            return GovernorDecision(2048, true, "Device thermal status >= SEVERE")
        }
        if (thermalLevel >= 2) {
            return GovernorDecision(4096, false, "Moderate thermal throttling")
        }
        return GovernorDecision(8192, false, "Nominal thermal and battery headroom")
    }
}

// #10: Custom Persona Builder
data class CustomPersonaConfig(
    val id: String,
    val displayName: String,
    val systemPrompt: String,
    val warmth: Float, // 0f..1f
    val conciseness: Float, // 0f..1f
    val allowedToolIds: Set<String>,
)

class CustomPersonaRegistry {
    private val personas = linkedMapOf<String, CustomPersonaConfig>()

    fun save(config: CustomPersonaConfig): CustomPersonaConfig {
        val normalized = config.copy(
            warmth = config.warmth.coerceIn(0f, 1f),
            conciseness = config.conciseness.coerceIn(0f, 1f),
        )
        personas[normalized.id] = normalized
        return normalized
    }

    fun get(id: String): CustomPersonaConfig? = personas[id]
    fun list(): List<CustomPersonaConfig> = personas.values.toList()
}
