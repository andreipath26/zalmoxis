package com.zalmoxis.app

import android.content.Context

enum class ModelCapability(val label: String) {
    TEXT_AND_COMMITMENTS("Chat, Commitments & Brain Dump"),
    MULTIMODAL_AUDIO_VISION("Multimodal Audio, Voice & Vision/OCR"),
}

data class ProvisioningStatus(
    val requiredEntries: List<ModelCatalogEntry>,
    val installedIds: Set<String>,
    val missingEntries: List<ModelCatalogEntry>,
    val capabilityReadiness: Map<ModelCapability, Boolean>,
) {
    val allRequiredInstalled: Boolean get() = missingEntries.isEmpty()
}

data class ProvisioningLaunchResult(
    val startedIds: List<String>,
    val skippedIncompatibleIds: List<String>,
)

/**
 * Resolves and downloads/installs all pinned LiteRT-LM models required across Zalmoxis capabilities.
 */
object ModelProvisioningManager {

    private val capabilityModelMap: Map<ModelCapability, String> = mapOf(
        ModelCapability.TEXT_AND_COMMITMENTS to "gemma-4-e2b-it",
        ModelCapability.MULTIMODAL_AUDIO_VISION to "gemma-4-e2b-it",
    )

    fun requiredEntryFor(capability: ModelCapability): ModelCatalogEntry? =
        capabilityModelMap[capability]?.let { ModelCatalog.find(it) }

    /**
     * A catalog entry counts as installed only when a local file with the pinned name has a valid
     * provenance receipt whose size and full SHA-256 match the pinned catalog values. A renamed,
     * truncated or substituted file never appears ready. The full digest is re-verified against the
     * bytes on disk by [LocalModelCatalog.verify] immediately before the model is loaded.
     */
    fun isVerifiedInstall(entry: ModelCatalogEntry, model: LocalModel): Boolean =
        model.provenanceValid &&
            model.name == entry.fileName &&
            model.sizeBytes == entry.sizeBytes &&
            (entry.sha256.isBlank() || model.sha256.equals(entry.sha256, ignoreCase = true))

    fun inspectStatus(installedModels: List<LocalModel>): ProvisioningStatus {
        val required = capabilityModelMap.values.distinct().mapNotNull(ModelCatalog::find)
        val installedIds = required.filter { entry ->
            installedModels.any { isVerifiedInstall(entry, it) }
        }.map { it.id }.toSet()
        val missing = required.filterNot { installedIds.contains(it.id) }
        val readiness = ModelCapability.values().associateWith { cap ->
            val neededId = capabilityModelMap[cap]
            neededId != null && installedIds.contains(neededId)
        }
        return ProvisioningStatus(
            requiredEntries = required,
            installedIds = installedIds,
            missingEntries = missing,
            capabilityReadiness = readiness,
        )
    }

    fun inspectStatus(context: Context): ProvisioningStatus =
        inspectStatus(LocalModelCatalog.list(context))

    fun installRequiredModels(
        context: Context,
        deviceSnapshot: DeviceSnapshot,
        includeIncompatible: Boolean = false,
    ): ProvisioningLaunchResult {
        val status = inspectStatus(context)
        val started = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        for (entry in status.missingEntries) {
            val compatible = DeviceQualificationPolicy.isModelCompatible(entry, deviceSnapshot)
            if (!compatible && !includeIncompatible) {
                skipped.add(entry.id)
                continue
            }
            if (ModelDownloadCoordinator.start(context, entry.id)) {
                started.add(entry.id)
            }
        }
        return ProvisioningLaunchResult(startedIds = started, skippedIncompatibleIds = skipped)
    }

    fun recommendedEntryFor(
        snapshot: DeviceSnapshot,
        catalogEntries: List<ModelCatalogEntry> = ModelCatalog.entries,
    ): ModelCatalogEntry? {
        val compatible = catalogEntries.filter { DeviceQualificationPolicy.isModelCompatible(it, snapshot) }
        if (compatible.isEmpty()) return null
        val budget = DeviceQualificationPolicy.evaluateBudget(snapshot, compatible)
        budget.recommendedCatalogEntryId?.let { recId ->
            compatible.firstOrNull { it.id == recId }?.let { return it }
        }
        return compatible.maxByOrNull { it.minimumMemoryGb }
    }
}
