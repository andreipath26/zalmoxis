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
     * A catalog entry counts as installed only when the pinned filename and size match and the
     * local provenance receipt verifies its SHA-256. Gallery does not publish a SHA-256 for every
     * allowlisted file, so a catalog SHA is checked only when one is present. The local receipt is
     * re-verified against the bytes immediately before the model is loaded.
     */
    fun isVerifiedInstall(entry: ModelCatalogEntry, model: LocalModel): Boolean =
        model.provenanceValid &&
            model.name == entry.fileName &&
            model.sizeBytes == entry.sizeBytes &&
            if (entry.sha256.isNotBlank()) {
                model.sha256.equals(entry.sha256, ignoreCase = true)
            } else {
                model.sourceDescription == (entry.sourceUrlOverride?.let { "Gallery 1.0.24: $it" }
                    ?: "Hugging Face: ${entry.repoId} @ ${entry.revision}")
            }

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
        catalogEntries: List<ModelCatalogEntry> = ModelCatalog.chatModels,
    ): ModelCatalogEntry? {
        val compatible = catalogEntries.filter { DeviceQualificationPolicy.isModelCompatible(it, snapshot) }
        if (compatible.isEmpty()) return null
        val budget = DeviceQualificationPolicy.evaluateBudget(snapshot, compatible)
        budget.recommendedCatalogEntryId?.let { recId ->
            compatible.firstOrNull { it.id == recId }?.let { return it }
        }
        return compatible.firstOrNull()
    }
}
