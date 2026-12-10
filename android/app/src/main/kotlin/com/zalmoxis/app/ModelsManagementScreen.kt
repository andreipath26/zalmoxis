package com.zalmoxis.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Observer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The UI label deliberately distinguishes a downloaded file from a loaded runtime. */
internal fun modelCatalogStatusLabel(
    installed: Boolean,
    provenanceValid: Boolean,
    compatible: Boolean,
    recommended: Boolean,
): String = when {
    installed && !provenanceValid -> "Needs review"
    installed -> "Installed"
    !compatible -> "Not recommended for this device"
    recommended -> "Recommended"
    else -> "Available to download"
}

/**
 * Model manager that receives real catalog, device and transfer state from the application shell.
 * It has no private copy of model preferences and does not infer that a downloaded model is usable.
 */
@Composable
internal fun ModelsManagementScreen(
    models: List<LocalModel>,
    activeModelName: String?,
    deviceSnapshot: DeviceSnapshot,
    onImportModel: () -> Unit,
    onLoadModel: (LocalModel) -> Unit,
    onDeleteModel: (LocalModel) -> Unit,
    onDownloadModel: (ModelCatalogEntry) -> Unit,
    onCancelDownload: (ModelCatalogEntry) -> Unit,
    onRetryDownload: (ModelCatalogEntry) -> Unit,
    onDownloadCompleted: (ModelCatalogEntry) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var expandedModel by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val observedDownloads = androidx.compose.runtime.remember { mutableStateMapOf<String, ModelDownloadState>() }
    ModelCatalog.entries.forEach { entry ->
        DisposableEffect(context, entry.id) {
            val source = ModelDownloadCoordinator.observe(context, entry.id)
            val observer = Observer<ModelDownloadState> { state -> observedDownloads[entry.id] = state }
            source.observeForever(observer)
            onDispose { source.removeObserver(observer) }
        }
    }
    val recommended = ModelProvisioningManager.recommendedEntryFor(deviceSnapshot)
    val status = ModelProvisioningManager.inspectStatus(models)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Models", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Local calculations and commitment tools work without a model. A local model adds general conversation and other model-based features.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Automatic recommendation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val installedRecommended = recommended?.let { entry ->
                    models.firstOrNull { ModelProvisioningManager.isVerifiedInstall(entry, it) }
                }
                Text(
                    when {
                        recommended == null -> "No catalog model currently meets this device's qualification rules."
                        installedRecommended != null -> "${recommended.displayName} is installed and matches the current device recommendation."
                        else -> "${recommended.displayName} is the current device-qualified recommendation. You choose whether to download it."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Compatibility is based on device qualification; it does not guarantee a successful load or a particular speed.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Installed catalog models: ${status.installedIds.size}/${status.requiredEntries.size}", style = MaterialTheme.typography.labelMedium)
                    activeModelName?.let { Text("Loaded: $it", style = MaterialTheme.typography.labelMedium) }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onImportModel) { Text("Import model") }
        }

        if (models.isNotEmpty()) {
            Text("On this device", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            models.forEach { model ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(model.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${formatModelBytes(model.sizeBytes)} · " + when {
                                !model.provenanceValid -> "Source record needs review"
                                model.name == activeModelName -> "Loaded in this session"
                                else -> "Installed; not currently loaded"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (model.provenanceValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = {
                            expandedModel = if (expandedModel == model.name) null else model.name
                        }) { Text(if (expandedModel == model.name) "Hide source details" else "View source details") }
                        if (expandedModel == model.name) {
                            Text(
                                "Source: ${model.sourceDescription}\nLicense: ${model.licenseStatus}\nSHA-256: ${model.sha256.ifBlank { "Unavailable" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (ModelCatalog.isChatModelFile(model.name)) {
                                Button(
                                    onClick = { onLoadModel(model) },
                                    enabled = model.provenanceValid && model.name != activeModelName,
                                ) { Text(if (ModelCatalog.entries.firstOrNull { it.fileName.equals(model.name, ignoreCase = true) }?.purpose == ModelPurpose.CHAT) "Load for chat" else "Load task") }
                            } else {
                                Text(
                                    "Task-specific model · choose its matching Zalmoxis task to run it",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(onClick = { onDeleteModel(model) }) { Text("Delete") }
                        }
                    }
                }
            }
        }

        Text("Catalog", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "Catalog files download from Hugging Face over the internet. Check the license and file size before downloading. Downloading does not load the model.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ModelCatalog.entries.forEach { entry ->
            val installed = models.firstOrNull { ModelProvisioningManager.isVerifiedInstall(entry, it) }
            val compatible = DeviceQualificationPolicy.isModelCompatible(entry, deviceSnapshot)
            val isRecommended = entry.id == recommended?.id
            val transfer = observedDownloads[entry.id]
            androidx.compose.runtime.LaunchedEffect(entry.id, transfer?.status, installed) {
                if (transfer?.status == ModelDownloadStatus.SUCCEEDED && installed == null) {
                    onDownloadCompleted(entry)
                }
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(entry.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            modelCatalogStatusLabel(installed != null, installed?.provenanceValid ?: true, compatible, isRecommended),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (!compatible && installed == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(entry.summary, style = MaterialTheme.typography.bodySmall)
                    if (entry.purpose != ModelPurpose.CHAT) {
                        Text(
                            "Task runtime · ${entry.purpose.name.lowercase().replace('_', ' ')}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        "${formatModelBytes(entry.sizeBytes)} · ${entry.modalities.joinToString()} · ${entry.licenseName} · minimum ${entry.minimumMemoryGb} GB RAM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (transfer != null && transfer.status in setOf(ModelDownloadStatus.ENQUEUED, ModelDownloadStatus.RUNNING)) {
                        Text(
                            if (transfer.totalBytes > 0) "Downloading · ${formatModelBytes(transfer.bytesDownloaded)} of ${formatModelBytes(transfer.totalBytes)}"
                            else "Download in progress",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onCancelDownload(entry) }) { Text("Cancel download") }
                        }
                    } else if (transfer?.status == ModelDownloadStatus.FAILED) {
                        Text(transfer.error ?: "Download failed. You can try again.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { onRetryDownload(entry) }) { Text("Retry download") }
                    } else if (transfer?.status == ModelDownloadStatus.CANCELLED) {
                        Text("Download cancelled.", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { onRetryDownload(entry) }) { Text("Download again") }
                    } else if (installed == null) {
                        Button(
                            onClick = { onDownloadModel(entry) },
                            enabled = compatible,
                        ) { Text(if (compatible) "Download model" else "Not recommended") }
                    } else {
                        Text(
                            if (entry.purpose == ModelPurpose.CHAT) {
                                if (installed.name == activeModelName) "Loaded in this session" else "Installed; load when you need it"
                            } else "Installed; ready for its task-specific runtime",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun formatModelBytes(bytes: Long): String {
    if (bytes <= 0L) return "Size unavailable"
    val gib = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    return if (gib >= 1.0) String.format("%.1f GB", gib) else String.format("%.0f MB", bytes.toDouble() / (1024.0 * 1024.0))
}
