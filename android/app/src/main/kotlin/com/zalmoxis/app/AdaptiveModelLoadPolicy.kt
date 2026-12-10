package com.zalmoxis.app

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Adaptive admission, fallback, circuit-breaker, and trim policy for local LLM execution.
 *
 * Admission is not a prediction of resident memory. File-backed weights and delegate
 * buffers have different lifetimes. Never override Android's low-memory signal.
 */
internal object AdaptiveModelLoadPolicy {
    private const val MIB = 1024L * 1024L
    private const val MAX_CONSECUTIVE_FAILURES = 2

    // Mirror Android ComponentCallbacks2 constants so pure JVM unit tests can assert trim behavior.
    const val TRIM_RUNNING_MODERATE = 5
    const val TRIM_RUNNING_LOW = 10
    const val TRIM_RUNNING_CRITICAL = 15
    const val TRIM_UI_HIDDEN = 20
    const val TRIM_BACKGROUND = 40
    const val TRIM_MODERATE = 60
    const val TRIM_COMPLETE = 80

    enum class TrimAction {
        NONE,
        RELEASE_AUXILIARY_CACHES,
        RELEASE_ALL_RUNTIMES,
    }

    data class Plan(
        val backends: List<String>,
        val contextTokens: Int,
        val threadCount: Int,
        val reducedMemory: Boolean,
        val modelFormat: String,
    )

    data class ModelLoadDiagnostics(
        val totalRamGb: Double,
        val availableRamMb: Long,
        val lowMemory: Boolean,
        val lowMemoryThresholdMb: Long,
        val thermalTier: ThermalTier,
        val batteryPercent: Int?,
        val modelBytes: Long,
        val modelFormat: String,
        val selectedBackends: List<String>,
        val contextTokens: Int,
        val threadCount: Int,
        val reducedMemory: Boolean,
        val priorResourcesReleased: Boolean,
        val blockedByCircuitBreaker: Boolean,
        val failureCount: Int,
        val recommendedFallbackId: String?,
        val rejectionReason: String?,
    )

    fun classifyTrimLevel(level: Int): TrimAction = when {
        level >= TRIM_MODERATE || level == TRIM_RUNNING_CRITICAL -> TrimAction.RELEASE_ALL_RUNTIMES
        level >= TRIM_RUNNING_LOW || level == TRIM_BACKGROUND -> TrimAction.RELEASE_AUXILIARY_CACHES
        else -> TrimAction.NONE
    }

    fun recommendSmallerModel(
        snapshot: DeviceSnapshot,
        failedModelBytes: Long,
        catalogEntries: List<ModelCatalogEntry> = ModelCatalog.chatModels,
    ): ModelCatalogEntry? {
        return catalogEntries
            .filter { it.sizeBytes < failedModelBytes && DeviceQualificationPolicy.isModelCompatible(it, snapshot) }
            .maxByOrNull { it.sizeBytes }
    }

    fun formatLoadFailureMessage(
        baseReason: String,
        snapshot: DeviceSnapshot,
        failedModelBytes: Long,
        catalogEntries: List<ModelCatalogEntry> = ModelCatalog.chatModels,
    ): String {
        val smaller = recommendSmallerModel(snapshot, failedModelBytes, catalogEntries)
        return if (smaller != null) {
            "$baseReason Recommended smaller compatible model: ${smaller.displayName} (~${smaller.sizeBytes / MIB} MB)."
        } else {
            "$baseReason Choose a smaller compatible model or use offline Instant Skills, Today, and Memory."
        }
    }

    fun plan(
        snapshot: DeviceSnapshot,
        modelBytes: Long,
        catalogMinimumGb: Int?,
        gpuEligible: Boolean,
        modelFormat: String = "litertlm",
        availableProcessors: Int = 4,
    ): Plan {
        require(modelBytes > 0) { "Model file is empty." }
        check(snapshot.totalRamGb.isFinite() && snapshot.totalRamGb > 0 && snapshot.availableRamMb > 0) {
            "Cannot measure device memory. Retry model loading."
        }
        val budget = DeviceQualificationPolicy.evaluateBudget(snapshot)
        check(budget.allowHeavyInference) {
            formatLoadFailureMessage(
                budget.warningReason ?: "Local inference resource budget paused.",
                snapshot,
                modelBytes,
            )
        }
        if (catalogMinimumGb != null) {
            check(snapshot.totalRamGb + 0.5 >= catalogMinimumGb) {
                formatLoadFailureMessage(
                    "This model requires a device with at least ${catalogMinimumGb} GB RAM.",
                    snapshot,
                    modelBytes,
                )
            }
        }
        val modelMb = (modelBytes - 1) / MIB + 1
        val totalMb = (snapshot.totalRamGb * 1024).toLong()
        check(modelMb <= totalMb / 2) {
            formatLoadFailureMessage(
                "Model is too large (${modelMb} MB) for this device's total RAM.",
                snapshot,
                modelBytes,
            )
        }
        val floor = maxOf(768L, snapshot.lowMemoryThresholdMb)
        check(snapshot.availableRamMb > floor) {
            formatLoadFailureMessage(
                "Android memory pressure is too high (${snapshot.availableRamMb} MB available; safety floor $floor MB). Close unused apps.",
                snapshot,
                modelBytes,
            )
        }

        val normalizedFormat = modelFormat.lowercase()
        val formatHeadroomMb = if (normalizedFormat == "gguf") 640L else 768L
        val reduced = snapshot.availableRamMb < modelMb + formatHeadroomMb ||
            snapshot.thermalTier != ThermalTier.NOMINAL ||
            snapshot.powerSaveMode
        val contextTokens = if (reduced) 1024 else 2048
        val maxThreads = availableProcessors.coerceAtLeast(1)
        val threadCount = (if (reduced) minOf(2, maxThreads) else minOf(4, maxThreads)).coerceAtLeast(1)
        return Plan(
            backends = if (gpuEligible && !reduced) listOf("GPU", "CPU") else listOf("CPU"),
            contextTokens = contextTokens,
            threadCount = threadCount,
            reducedMemory = reduced,
            modelFormat = normalizedFormat,
        )
    }

    fun diagnose(
        snapshot: DeviceSnapshot,
        modelBytes: Long,
        catalogMinimumGb: Int?,
        gpuEligible: Boolean,
        modelKey: String,
        modelFormat: String = "litertlm",
        priorResourcesReleased: Boolean = false,
        catalogEntries: List<ModelCatalogEntry> = ModelCatalog.chatModels,
        nowMs: Long = System.currentTimeMillis(),
    ): ModelLoadDiagnostics {
        val failureCount = ModelLoadCircuitBreaker.failureCount(modelKey)
        val blocked = ModelLoadCircuitBreaker.isBlocked(modelKey, snapshot.availableRamMb, nowMs)
        val fallback = recommendSmallerModel(snapshot, modelBytes, catalogEntries)?.id
        if (blocked) {
            return ModelLoadDiagnostics(
                totalRamGb = snapshot.totalRamGb,
                availableRamMb = snapshot.availableRamMb,
                lowMemory = snapshot.lowMemory,
                lowMemoryThresholdMb = snapshot.lowMemoryThresholdMb,
                thermalTier = snapshot.thermalTier,
                batteryPercent = snapshot.batteryPercent,
                modelBytes = modelBytes,
                modelFormat = modelFormat,
                selectedBackends = emptyList(),
                contextTokens = 0,
                threadCount = 0,
                reducedMemory = true,
                priorResourcesReleased = priorResourcesReleased,
                blockedByCircuitBreaker = true,
                failureCount = failureCount,
                recommendedFallbackId = fallback,
                rejectionReason = formatLoadFailureMessage(
                    "Repeated memory/load failures blocked retry loop for this model.",
                    snapshot,
                    modelBytes,
                    catalogEntries,
                ),
            )
        }
        return try {
            val chosen = plan(snapshot, modelBytes, catalogMinimumGb, gpuEligible, modelFormat)
            ModelLoadDiagnostics(
                totalRamGb = snapshot.totalRamGb,
                availableRamMb = snapshot.availableRamMb,
                lowMemory = snapshot.lowMemory,
                lowMemoryThresholdMb = snapshot.lowMemoryThresholdMb,
                thermalTier = snapshot.thermalTier,
                batteryPercent = snapshot.batteryPercent,
                modelBytes = modelBytes,
                modelFormat = chosen.modelFormat,
                selectedBackends = chosen.backends,
                contextTokens = chosen.contextTokens,
                threadCount = chosen.threadCount,
                reducedMemory = chosen.reducedMemory,
                priorResourcesReleased = priorResourcesReleased,
                blockedByCircuitBreaker = false,
                failureCount = failureCount,
                recommendedFallbackId = fallback,
                rejectionReason = null,
            )
        } catch (error: Throwable) {
            ModelLoadDiagnostics(
                totalRamGb = snapshot.totalRamGb,
                availableRamMb = snapshot.availableRamMb,
                lowMemory = snapshot.lowMemory,
                lowMemoryThresholdMb = snapshot.lowMemoryThresholdMb,
                thermalTier = snapshot.thermalTier,
                batteryPercent = snapshot.batteryPercent,
                modelBytes = modelBytes,
                modelFormat = modelFormat,
                selectedBackends = emptyList(),
                contextTokens = 0,
                threadCount = 0,
                reducedMemory = true,
                priorResourcesReleased = priorResourcesReleased,
                blockedByCircuitBreaker = false,
                failureCount = failureCount,
                recommendedFallbackId = fallback,
                rejectionReason = error.message,
            )
        }
    }

    internal object ModelLoadCircuitBreaker {
        private data class FailureRecord(
            val count: Int,
            val lastAvailableRamMb: Long,
            val lastFailedAtMs: Long,
        )

        private val failures = ConcurrentHashMap<String, FailureRecord>()
        private const val COOLDOWN_MS = 120_000L
        private const val RECOVERY_HEADROOM_DELTA_MB = 640L

        fun checkAllowed(
            modelKey: String,
            snapshot: DeviceSnapshot,
            modelBytes: Long,
            nowMs: Long = System.currentTimeMillis(),
        ) {
            if (isBlocked(modelKey, snapshot.availableRamMb, nowMs)) {
                throw IllegalStateException(
                    formatLoadFailureMessage(
                        "Paused repeated load attempts after $MAX_CONSECUTIVE_FAILURES consecutive memory/initialization failures.",
                        snapshot,
                        modelBytes,
                    )
                )
            }
        }

        fun isBlocked(
            modelKey: String,
            currentAvailableRamMb: Long,
            nowMs: Long = System.currentTimeMillis(),
        ): Boolean {
            val rec = failures[modelKey] ?: return false
            if (rec.count < MAX_CONSECUTIVE_FAILURES) return false
            // Unblock automatically if free RAM increased substantially or cooldown expired.
            if (currentAvailableRamMb >= rec.lastAvailableRamMb + RECOVERY_HEADROOM_DELTA_MB) {
                failures.remove(modelKey)
                return false
            }
            if (nowMs - rec.lastFailedAtMs >= COOLDOWN_MS) {
                failures.remove(modelKey)
                return false
            }
            return true
        }

        fun recordFailure(modelKey: String, availableRamMb: Long, nowMs: Long = System.currentTimeMillis()) {
            failures.compute(modelKey) { _, prev ->
                FailureRecord(
                    count = (prev?.count ?: 0) + 1,
                    lastAvailableRamMb = availableRamMb,
                    lastFailedAtMs = nowMs,
                )
            }
        }

        fun recordSuccess(modelKey: String) {
            failures.remove(modelKey)
        }

        fun failureCount(modelKey: String): Int = failures[modelKey]?.count ?: 0

        fun reset() {
            failures.clear()
        }
    }

    /** Coordinates cleanup of competing voice/embedding caches and active runtimes before load or trim. */
    internal object CompetingMemoryCoordinator {
        private val auxiliaryReleasers = CopyOnWriteArrayList<() -> Unit>()
        private val runtimeReleasers = CopyOnWriteArrayList<() -> Unit>()

        fun registerAuxiliaryReleaser(releaser: () -> Unit): () -> Unit {
            auxiliaryReleasers.add(releaser)
            return { auxiliaryReleasers.remove(releaser) }
        }

        fun registerRuntimeReleaser(releaser: () -> Unit): () -> Unit {
            runtimeReleasers.add(releaser)
            return { runtimeReleasers.remove(releaser) }
        }

        fun releaseAuxiliaryCaches() {
            runCatching { LocalModelCatalog.clearVerificationCache() }
            auxiliaryReleasers.forEach { releaser -> runCatching { releaser() } }
        }

        fun releaseAllBeforeModelLoad() {
            runtimeReleasers.forEach { releaser -> runCatching { releaser() } }
            releaseAuxiliaryCaches()
        }

        fun handleTrimMemory(level: Int): TrimAction {
            val action = classifyTrimLevel(level)
            when (action) {
                TrimAction.NONE -> Unit
                TrimAction.RELEASE_AUXILIARY_CACHES -> releaseAuxiliaryCaches()
                TrimAction.RELEASE_ALL_RUNTIMES -> releaseAllBeforeModelLoad()
            }
            return action
        }

        fun clearHooksForTesting() {
            auxiliaryReleasers.clear()
            runtimeReleasers.clear()
        }
    }
}
