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
        ModelCapability.TEXT_AND_COMMITMENTS to "qwen2.5-1.5b-instruct",
        ModelCapability.MULTIMODAL_AUDIO_VISION to "gemma-4-e2b-it",
    )

    fun requiredEntryFor(capability: ModelCapability): ModelCatalogEntry? =
        capabilityModelMap[capability]?.let { ModelCatalog.find(it) }

    fun inspectStatus(installedFileNames: Set<String>): ProvisioningStatus {
        val required = ModelCatalog.entries
        val installedIds = required.filter { installedFileNames.contains(it.fileName) }.map { it.id }.toSet()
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

    fun inspectStatus(context: Context): ProvisioningStatus {
        val installedFiles = LocalModelCatalog.list(context).map { it.name }.toSet()
        return inspectStatus(installedFiles)
    }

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
}
