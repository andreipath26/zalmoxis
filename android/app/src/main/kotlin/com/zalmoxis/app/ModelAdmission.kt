package com.zalmoxis.app

import java.io.File

/** A deliberately conservative classification of a model/device fit. Estimates are not guarantees. */
enum class ModelFitLevel {
    IDEAL,
    WORKS,
    TIGHT,
    DOES_NOT_FIT,
    UNKNOWN,
}

enum class ModelFormat {
    LITERTLM,
    GGUF,
    TASK,
    UNKNOWN,
    ;

    companion object {
        fun fromFileName(name: String): ModelFormat = when (name.substringAfterLast('.', "").lowercase()) {
            "litertlm" -> LITERTLM
            "gguf" -> GGUF
            "task" -> TASK
            else -> UNKNOWN
        }
    }
}

enum class ModelPreflightRejection {
    ARTIFACT_MISSING,
    ARTIFACT_EMPTY,
    INVALID_GGUF_HEADER,
    UNSUPPORTED_FORMAT,
    MEMORY_UNAVAILABLE,
    INSUFFICIENT_TOTAL_RAM,
    CATALOG_RAM_REQUIREMENT,
    LOW_MEMORY_PRESSURE,
    THERMAL_CRITICAL,
    BATTERY_CONSERVATION,
    CIRCUIT_BREAKER,
    LOAD_POLICY_REJECTED,
}

data class ModelPreflightReason(
    val code: ModelPreflightRejection,
    val message: String,
)

data class ModelArtifactIdentity(
    val name: String,
    val path: String?,
    val sizeBytes: Long,
    val format: ModelFormat,
    val pinnedCatalogId: String?,
    val pinnedRevision: String?,
    val sha256: String?,
)

data class ModelCapabilities(
    val purpose: ModelPurpose?,
    val modalities: Set<String>,
    val supportsToolCalling: Boolean,
    val accelerators: List<String>,
)

data class ModelFit(
    val level: ModelFitLevel,
    val score: Int,
    val reasons: List<String>,
    val speedScore: Int,
    val qualityScore: Int,
    val useCaseScore: Int,
)

/** The single typed admission result consumed by both native model loaders. */
data class ModelPreflightReport(
    val artifact: ModelArtifactIdentity,
    val capabilities: ModelCapabilities,
    val minimumRamGb: Int?,
    val estimatedResidentMemoryBytes: Long?,
    val availableRamMb: Long,
    val totalRamGb: Double,
    val thermalState: ThermalTier,
    val batteryPercent: Int?,
    val isCharging: Boolean,
    val powerSaveMode: Boolean,
    val selectedBackend: String?,
    val candidateBackends: List<String>,
    val contextBudgetTokens: Int,
    val fit: ModelFit,
    val rejectionReasons: List<ModelPreflightReason>,
) {
    val admissible: Boolean
        get() = rejectionReasons.isEmpty() &&
            fit.level != ModelFitLevel.DOES_NOT_FIT &&
            fit.level != ModelFitLevel.UNKNOWN
}

data class ModelAdvisorCandidate(
    val entry: ModelCatalogEntry,
    val fit: ModelFit,
    val preflight: ModelPreflightReport,
)

internal object ModelMemoryAssessment {
    private const val MIB = 1024L * 1024L

    fun estimateResidentMemoryBytes(modelBytes: Long, format: ModelFormat, contextTokens: Int): Long {
        val fixedHeadroom = if (format == ModelFormat.GGUF) 640L * MIB else 768L * MIB
        val contextHeadroom = contextTokens.coerceAtLeast(0).toLong() * 1024L
        return modelBytes.coerceAtLeast(0L) + fixedHeadroom + contextHeadroom
    }
}

internal object ModelFitScorer {
    fun score(
        entry: ModelCatalogEntry?,
        snapshot: DeviceSnapshot,
        modelBytes: Long,
        estimatedResidentMemoryBytes: Long?,
        reducedMemory: Boolean,
        rejectionReasons: List<ModelPreflightReason>,
    ): ModelFit {
        if (rejectionReasons.any { it.code == ModelPreflightRejection.MEMORY_UNAVAILABLE }) {
            return ModelFit(ModelFitLevel.UNKNOWN, 0, listOf("Device memory could not be measured."), 0, 0, 0)
        }
        if (rejectionReasons.isNotEmpty()) {
            return ModelFit(
                level = ModelFitLevel.DOES_NOT_FIT,
                score = 0,
                reasons = rejectionReasons.map { it.message },
                speedScore = 0,
                qualityScore = qualityScore(entry, modelBytes),
                useCaseScore = useCaseScore(entry),
            )
        }

        val availableBytes = snapshot.availableRamMb.coerceAtLeast(0L) * 1024L * 1024L
        val fitLevel = when {
            estimatedResidentMemoryBytes == null -> ModelFitLevel.UNKNOWN
            availableBytes < estimatedResidentMemoryBytes -> ModelFitLevel.DOES_NOT_FIT
            reducedMemory -> ModelFitLevel.TIGHT
            availableBytes >= estimatedResidentMemoryBytes * 3 / 2 -> ModelFitLevel.IDEAL
            availableBytes >= estimatedResidentMemoryBytes -> ModelFitLevel.WORKS
            else -> ModelFitLevel.TIGHT
        }
        val speed = when {
            reducedMemory || snapshot.thermalTier != ThermalTier.NOMINAL || snapshot.powerSaveMode -> 45
            modelBytes < 1_000_000_000L -> 90
            modelBytes < 2_000_000_000L -> 75
            else -> 60
        }
        val quality = qualityScore(entry, modelBytes)
        val useCase = useCaseScore(entry)
        val levelScore = when (fitLevel) {
            ModelFitLevel.IDEAL -> 100
            ModelFitLevel.WORKS -> 85
            ModelFitLevel.TIGHT -> 60
            else -> 0
        }
        return ModelFit(
            level = fitLevel,
            score = (levelScore * 5 + speed + quality + useCase) / 8,
            reasons = when (fitLevel) {
                ModelFitLevel.IDEAL -> listOf("Enough measured RAM headroom for the estimated resident footprint.")
                ModelFitLevel.WORKS -> listOf("The estimated resident footprint fits measured available RAM.")
                ModelFitLevel.TIGHT -> listOf("The model can be admitted, but memory or runtime conditions require a reduced plan.")
                ModelFitLevel.DOES_NOT_FIT -> listOf("The estimated resident footprint exceeds measured available RAM.")
                else -> emptyList()
            },
            speedScore = speed,
            qualityScore = quality,
            useCaseScore = useCase,
        )
    }

    private fun qualityScore(entry: ModelCatalogEntry?, modelBytes: Long): Int = when {
        entry?.purpose == ModelPurpose.CHAT && modelBytes >= 2_000_000_000L -> 95
        modelBytes >= 1_000_000_000L -> 80
        else -> 60
    }

    private fun useCaseScore(entry: ModelCatalogEntry?): Int = when (entry?.purpose) {
        ModelPurpose.CHAT -> 100
        ModelPurpose.MOBILE_ACTIONS -> 80
        null -> 50
        else -> 40
    }
}

/** Typed import/load inspection. It runs before native initialization and is also used by the advisor. */
internal object ModelImportPreflight {
    fun inspect(
        file: File,
        snapshot: DeviceSnapshot,
        catalogEntry: ModelCatalogEntry? = null,
        modelKey: String = "${file.absolutePath}:${file.length()}",
        nowMs: Long = System.currentTimeMillis(),
    ): ModelPreflightReport = inspectDescriptor(
        name = file.name,
        path = file.absolutePath,
        sizeBytes = file.length(),
        format = ModelFormat.fromFileName(file.name),
        snapshot = snapshot,
        catalogEntry = catalogEntry,
        exists = file.isFile,
        modelKey = modelKey,
        nowMs = nowMs,
    )

    fun inspect(
        entry: ModelCatalogEntry,
        snapshot: DeviceSnapshot,
        nowMs: Long = System.currentTimeMillis(),
    ): ModelPreflightReport = inspectDescriptor(
        name = entry.fileName,
        path = null,
        sizeBytes = entry.sizeBytes,
        format = ModelFormat.fromFileName(entry.fileName),
        snapshot = snapshot,
        catalogEntry = entry,
        exists = true,
        modelKey = "catalog:${entry.id}:${entry.revision}",
        nowMs = nowMs,
    )

    private fun inspectDescriptor(
        name: String,
        path: String?,
        sizeBytes: Long,
        format: ModelFormat,
        snapshot: DeviceSnapshot,
        catalogEntry: ModelCatalogEntry?,
        exists: Boolean,
        modelKey: String,
        nowMs: Long,
    ): ModelPreflightReport {
        val artifact = ModelArtifactIdentity(
            name = name,
            path = path,
            sizeBytes = sizeBytes,
            format = format,
            pinnedCatalogId = catalogEntry?.id,
            pinnedRevision = catalogEntry?.revision,
            sha256 = catalogEntry?.sha256?.takeIf { it.isNotBlank() },
        )
        val capabilities = ModelCapabilities(
            purpose = catalogEntry?.purpose,
            modalities = catalogEntry?.modalities.orEmpty(),
            supportsToolCalling = catalogEntry?.supportsToolCalling == true,
            accelerators = catalogEntry?.accelerators ?: listOf("cpu"),
        )
        val reasons = mutableListOf<ModelPreflightReason>()
        if (!exists) reasons += ModelPreflightReason(ModelPreflightRejection.ARTIFACT_MISSING, "The model artifact does not exist.")
        if (sizeBytes <= 0L) reasons += ModelPreflightReason(ModelPreflightRejection.ARTIFACT_EMPTY, "The model artifact is empty.")
        if (exists && format == ModelFormat.GGUF && path != null) {
            GgufHeaderProbe.inspect(File(path)).exceptionOrNull()?.let { error ->
                reasons += ModelPreflightReason(
                    ModelPreflightRejection.INVALID_GGUF_HEADER,
                    error.message ?: "The GGUF header is invalid.",
                )
            }
        }
        if (format == ModelFormat.UNKNOWN || format == ModelFormat.TASK) {
            reasons += ModelPreflightReason(ModelPreflightRejection.UNSUPPORTED_FORMAT, "No chat runtime is registered for ${format.name.lowercase()} artifacts.")
        }

        val plan = if (reasons.isEmpty()) {
            runCatching {
                AdaptiveModelLoadPolicy.ModelLoadCircuitBreaker.checkAllowed(modelKey, snapshot, sizeBytes, nowMs)
                AdaptiveModelLoadPolicy.plan(
                    snapshot = snapshot,
                    modelBytes = sizeBytes,
                    catalogMinimumGb = catalogEntry?.minimumMemoryGb,
                    gpuEligible = format == ModelFormat.LITERTLM && capabilities.accelerators.any { it.equals("gpu", true) },
                    modelFormat = format.name.lowercase(),
                    availableProcessors = Runtime.getRuntime().availableProcessors(),
                )
            }.onFailure { error -> reasons += classifyRejection(error, snapshot, catalogEntry) }.getOrNull()
        } else null

        val contextTokens = plan?.contextTokens ?: 0
        val estimate = if (sizeBytes > 0L && format != ModelFormat.UNKNOWN && format != ModelFormat.TASK) {
            ModelMemoryAssessment.estimateResidentMemoryBytes(sizeBytes, format, contextTokens)
        } else null
        val fit = ModelFitScorer.score(
            entry = catalogEntry,
            snapshot = snapshot,
            modelBytes = sizeBytes,
            estimatedResidentMemoryBytes = estimate,
            reducedMemory = plan?.reducedMemory == true,
            rejectionReasons = reasons,
        )
        return ModelPreflightReport(
            artifact = artifact,
            capabilities = capabilities,
            minimumRamGb = catalogEntry?.minimumMemoryGb,
            estimatedResidentMemoryBytes = estimate,
            availableRamMb = snapshot.availableRamMb,
            totalRamGb = snapshot.totalRamGb,
            thermalState = snapshot.thermalTier,
            batteryPercent = snapshot.batteryPercent,
            isCharging = snapshot.isCharging,
            powerSaveMode = snapshot.powerSaveMode,
            selectedBackend = plan?.backends?.firstOrNull(),
            candidateBackends = plan?.backends.orEmpty(),
            contextBudgetTokens = contextTokens,
            fit = fit,
            rejectionReasons = reasons.toList(),
        )
    }

    private fun classifyRejection(
        error: Throwable,
        snapshot: DeviceSnapshot,
        entry: ModelCatalogEntry?,
    ): ModelPreflightReason {
        val message = error.message.orEmpty()
        val code = when {
            snapshot.totalRamGb <= 0.0 || snapshot.availableRamMb <= 0L -> ModelPreflightRejection.MEMORY_UNAVAILABLE
            message.contains("repeated load attempts", true) -> ModelPreflightRejection.CIRCUIT_BREAKER
            message.contains("at least") && entry != null -> ModelPreflightRejection.CATALOG_RAM_REQUIREMENT
            message.contains("total RAM", true) -> ModelPreflightRejection.INSUFFICIENT_TOTAL_RAM
            message.contains("memory pressure", true) || snapshot.lowMemory || snapshot.availableRamMb <= 650L -> ModelPreflightRejection.LOW_MEMORY_PRESSURE
            snapshot.thermalTier == ThermalTier.CRITICAL -> ModelPreflightRejection.THERMAL_CRITICAL
            snapshot.batteryPercent != null && snapshot.batteryPercent <= 10 && !snapshot.isCharging -> ModelPreflightRejection.BATTERY_CONSERVATION
            else -> ModelPreflightRejection.LOAD_POLICY_REJECTED
        }
        return ModelPreflightReason(code, message.ifBlank { "Model admission policy rejected this artifact." })
    }
}

/** Catalog advisor used by the model manager and automatic setup recommendation. */
internal object ModelFitAdvisor {
    fun rank(
        snapshot: DeviceSnapshot,
        entries: List<ModelCatalogEntry> = ModelCatalog.chatModels,
    ): List<ModelAdvisorCandidate> = entries.map { entry ->
        val report = ModelImportPreflight.inspect(entry, snapshot)
        ModelAdvisorCandidate(entry, report.fit, report)
    }.sortedWith(
        compareByDescending<ModelAdvisorCandidate> { it.preflight.admissible }
            .thenByDescending { fitLevelRank(it.fit.level) }
            .thenByDescending { it.fit.score }
            .thenByDescending { it.entry.sizeBytes },
    )

    fun recommend(
        snapshot: DeviceSnapshot,
        entries: List<ModelCatalogEntry> = ModelCatalog.chatModels,
    ): ModelCatalogEntry? = rank(snapshot, entries).firstOrNull { it.preflight.admissible }?.entry

    private fun fitLevelRank(level: ModelFitLevel): Int = when (level) {
        ModelFitLevel.IDEAL -> 4
        ModelFitLevel.WORKS -> 3
        ModelFitLevel.TIGHT -> 2
        ModelFitLevel.UNKNOWN -> 1
        ModelFitLevel.DOES_NOT_FIT -> 0
    }
}
