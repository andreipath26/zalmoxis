package com.zalmoxis.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

data class LocalModel(
    val name: String,
    val file: File,
    val sizeBytes: Long,
    val sha256: String,
    val sourceDescription: String,
    val licenseStatus: String,
    val importedAtEpochMs: Long,
    val provenanceValid: Boolean = true,
)

object LocalModelCatalog {
    private const val MODEL_EXTENSION = ".litertlm"
    private val prettyJson = Json { prettyPrint = true }
    internal fun supportedImportName(name: String): Boolean =
        name.endsWith(".gguf", true) || name.endsWith(MODEL_EXTENSION, true) || name.endsWith(".task", true)

    fun list(context: Context): List<LocalModel> {
        val directory = File(context.filesDir, "models")
        return directory.listFiles()
            .orEmpty()
            .filter { it.isFile && supportedImportName(it.name) }
            .sortedBy { it.name.lowercase() }
            .map { file ->
                val metadata = receiptFile(file)
                if (!metadata.exists()) {
                    createLegacyReceipt(file).also { writeReceipt(file, it) }
                } else {
                    readReceipt(file) ?: LocalModel(
                        name = file.name,
                        file = file,
                        sizeBytes = file.length(),
                        sha256 = "",
                        sourceDescription = "Invalid provenance record; reimport required",
                        licenseStatus = "Unknown; reimport the model to review its source and terms",
                        importedAtEpochMs = file.lastModified(),
                        provenanceValid = false,
                    )
                }
            }
    }

    fun importFile(context: Context, uri: Uri): File {
        val directory = File(context.filesDir, "models").apply { mkdirs() }
        val sourceName = queryDisplayName(context, uri) ?: "local-model.litertlm"
        require(supportedImportName(sourceName)) {
            "Choose a .litertlm or .gguf model file."
        }
        val safeName = sourceName.substringAfterLast('/').substringAfterLast('\\').trim()
        require(safeName.isNotEmpty() && safeName != "." && safeName != "..") {
            "The selected model has an invalid file name."
        }

        val destination = File(directory, safeName)
        verificationCache.remove(destination.absolutePath)
        val temporary = File(directory, ".import-${UUID.randomUUID()}.partial")
        val backup = File(directory, ".backup-${UUID.randomUUID()}.partial")
        val receipt = receiptFile(destination)
        val receiptTemporary = File(directory, ".receipt-${UUID.randomUUID()}.partial")
        val receiptBackup = File(directory, ".receipt-backup-${UUID.randomUUID()}.partial")
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Could not open the selected model file." }
                FileOutputStream(temporary).use { output -> input.copyTo(output) }
            }
            require(temporary.length() > 0L) { "The selected file is empty." }
            val digest = sha256(temporary)
            val receiptContent = receiptJson(
                name = safeName,
                file = temporary,
                digest = digest,
                sourceDescription = "Selected through Android document picker",
                importedAtEpochMs = System.currentTimeMillis(),
            )

            val hadDestination = destination.exists()
            if (hadDestination) {
                check(destination.renameTo(backup)) { "Could not safely replace the existing model." }
            }
            val hadReceipt = receipt.exists()
            if (hadReceipt && !receipt.renameTo(receiptBackup)) {
                if (hadDestination) backup.renameTo(destination)
                error("Could not safely replace the model provenance record.")
            }
            if (!temporary.renameTo(destination)) {
                if (hadDestination) backup.renameTo(destination)
                if (hadReceipt) receiptBackup.renameTo(receipt)
                error("Could not finish importing the model.")
            }

            try {
                writeJsonAtomically(receipt, receiptTemporary, receiptContent)
            } catch (error: Exception) {
                destination.delete()
                if (hadDestination) backup.renameTo(destination)
                if (hadReceipt) receiptBackup.renameTo(receipt)
                throw error
            }
            backup.delete()
            receiptBackup.delete()
            verificationCache.remove(destination.absolutePath)
            return destination
        } finally {
            temporary.delete()
            receiptTemporary.delete()
            if (backup.exists() && !destination.exists()) backup.renameTo(destination)
            if (receiptBackup.exists() && !receipt.exists()) receiptBackup.renameTo(receipt)
            // Preserve any recovery copies that could not be restored.
        }
    }

    private data class CachedVerification(
        val length: Long,
        val lastModified: Long,
        val sha256: String,
    )

    private val verificationCache = java.util.concurrent.ConcurrentHashMap<String, CachedVerification>()

    internal fun clearVerificationCache() {
        verificationCache.clear()
    }

    internal fun verificationCacheSize(): Int = verificationCache.size

    @Suppress("UNUSED_PARAMETER")
    fun verify(context: Context, file: File): String = verifyFile(file)

    /**
     * Detects local changes since import. A local SHA-256 receipt does not authenticate a publisher.
     * Caches verified SHA-256 digests keyed by (absolutePath, length, lastModified) so repeated
     * calls skip multi-gigabyte re-hashing while any mutation invalidates the cache immediately.
     */
    internal fun verifyFile(file: File): String {
        val metadata = receiptFile(file)
        val receipt = if (metadata.exists()) {
            readReceipt(file) ?: run {
                verificationCache.remove(file.absolutePath)
                throw IllegalArgumentException("The model provenance record is invalid. Reimport the model to review it.")
            }
        } else {
            createLegacyReceipt(file).also { writeReceipt(file, it) }
        }
        val length = file.length()
        val modified = file.lastModified()
        val cached = verificationCache[file.absolutePath]
        if (cached != null &&
            cached.length == length &&
            cached.lastModified == modified &&
            cached.sha256.equals(receipt.sha256, ignoreCase = true)
        ) {
            return cached.sha256
        }
        val actual = sha256(file)
        if (!actual.equals(receipt.sha256, ignoreCase = true)) {
            verificationCache.remove(file.absolutePath)
            error("Model file changed since its provenance record was created. Reimport the file to review it.")
        }
        verificationCache[file.absolutePath] = CachedVerification(length, modified, actual)
        return actual
    }

    fun delete(model: LocalModel): Boolean {
        verificationCache.remove(model.file.absolutePath)
        if (!model.file.delete() && model.file.exists()) return false
        val receipt = receiptFile(model.file)
        if (!receipt.delete() && receipt.exists()) return false
        return true
    }


    /**
     * Installs an allowlisted download after rechecking its pinned size and any published digest.
     * If Gallery supplies no digest, records a local SHA-256 receipt after the size check. The
     * partial file is created under filesDir, so the final rename stays on one filesystem.
     */
    fun installDownloaded(context: Context, entry: ModelCatalogEntry, partial: File): File =
        synchronized(this) {
            require(entry.fileName.endsWith(MODEL_EXTENSION, ignoreCase = true) ||
                (entry.purpose == ModelPurpose.IMAGE_SEGMENTATION && entry.fileName.endsWith(".task", ignoreCase = true)))
            require('/' !in entry.fileName && '\\' !in entry.fileName)
            require(partial.isFile && matchesPinnedDigest(partial, entry.sizeBytes, entry.sha256)) {
                "The downloaded model failed its pinned size or SHA-256 check."
            }
            // Gallery pins model revision and size. When the allowlist has no SHA-256, record
            // the computed digest locally so later changes to the installed file are still caught.
            val installedDigest = entry.sha256.takeIf { it.matches(Regex("[a-fA-F0-9]{64}")) }
                ?: sha256(partial)

            val directory = File(context.filesDir, "models").apply { mkdirs() }
            val destination = File(directory, entry.fileName)
            verificationCache.remove(destination.absolutePath)
            val receipt = receiptFile(destination)
            val backup = File(directory, ".download-backup-${UUID.randomUUID()}.partial")
            val receiptBackup = File(directory, ".download-receipt-backup-${UUID.randomUUID()}.partial")
            val receiptTemporary = File(directory, ".download-receipt-${UUID.randomUUID()}.partial")
            val receiptContent = buildJsonObject {
                put("schema_version", 1)
                put("file_name", entry.fileName)
                put("file_size_bytes", entry.sizeBytes)
                put("sha256", installedDigest.lowercase())
                put("source_description", entry.sourceUrlOverride?.let { "Gallery 1.0.24: $it" }
                    ?: "Hugging Face: ${entry.repoId} @ ${entry.revision}")
                put("license_status", "${entry.licenseName} (${entry.licenseUrl})")
                put("license_name", entry.licenseName)
                put("license_url", entry.licenseUrl)
                put("source_repository", entry.repoId)
                put("source_revision", entry.revision)
                entry.sourceUrlOverride?.let { put("source_url", it) }
                put("imported_at_epoch_ms", System.currentTimeMillis())
                put("publisher_authenticity_verified", false)
            }

            var hadDestination = false
            var hadReceipt = false
            var installedNewModel = false
            var installedNewReceipt = false
            try {
                if (destination.exists()) {
                    check(destination.renameTo(backup)) { "Could not safely replace the existing model." }
                    hadDestination = true
                }
                if (receipt.exists()) {
                    check(receipt.renameTo(receiptBackup)) {
                        "Could not safely replace the model provenance record."
                    }
                    hadReceipt = true
                }
                check(partial.renameTo(destination)) { "Could not finish installing the model." }
                installedNewModel = true
                writeJsonAtomically(receipt, receiptTemporary, receiptContent)
                installedNewReceipt = true
                backup.delete()
                receiptBackup.delete()
                destination
            } catch (error: Exception) {
                if (installedNewModel) destination.delete()
                if (installedNewReceipt) receipt.delete()
                if (hadDestination && backup.exists()) backup.renameTo(destination)
                if (hadReceipt && receiptBackup.exists()) receiptBackup.renameTo(receipt)
                throw error
            } finally {
                receiptTemporary.delete()
                if (backup.exists() && !destination.exists()) backup.renameTo(destination)
                if (receiptBackup.exists() && !receipt.exists()) receiptBackup.renameTo(receipt)
                // Preserve recovery copies if restoring either original failed.
            }
        }

    fun matchesPinnedDigest(file: File, expectedBytes: Long, expectedSha256: String): Boolean {
        if (!file.isFile || file.length() != expectedBytes) return false
        if (expectedSha256.isBlank()) return true
        if (!expectedSha256.matches(Regex("[a-fA-F0-9]{64}"))) return false
        return runCatching { sha256(file).equals(expectedSha256, ignoreCase = true) }.getOrDefault(false)
    }

    private fun createLegacyReceipt(file: File): LocalModel =
        LocalModel(
            name = file.name,
            file = file,
            sizeBytes = file.length(),
            sha256 = sha256(file),
            sourceDescription = "Existing local model; original source not recorded",
            licenseStatus = "Unknown; check the publisher's terms",
            importedAtEpochMs = file.lastModified(),
        )

    internal fun readReceipt(file: File): LocalModel? = runCatching {
        val json = Json.parseToJsonElement(receiptFile(file).readText()) as? JsonObject ?: return@runCatching null
        val digest = json["sha256"]?.jsonPrimitive?.contentOrNull.orEmpty()
        require(digest.matches(Regex("[a-fA-F0-9]{64}")))
        // A receipt for a different-length file (truncated, appended or swapped) is invalid.
        require((json["file_size_bytes"]?.jsonPrimitive?.longOrNull ?: -1L) == file.length())
        require(json["file_name"]?.jsonPrimitive?.contentOrNull == file.name)
        LocalModel(
            name = file.name,
            file = file,
            sizeBytes = file.length(),
            sha256 = digest.lowercase(),
            sourceDescription = json["source_description"]?.jsonPrimitive?.contentOrNull ?: "Source not recorded",
            licenseStatus = json["license_status"]?.jsonPrimitive?.contentOrNull
                ?: "Unknown; check the publisher's terms",
            importedAtEpochMs = json["imported_at_epoch_ms"]?.jsonPrimitive?.longOrNull ?: 0L,
        )
    }.getOrNull()

    private fun writeReceipt(file: File, model: LocalModel) {
        val temporary = File(file.parentFile, ".receipt-${UUID.randomUUID()}.partial")
        writeJsonAtomically(
            receiptFile(file),
            temporary,
            receiptJson(
                name = model.name,
                file = file,
                digest = model.sha256,
                sourceDescription = model.sourceDescription,
                importedAtEpochMs = model.importedAtEpochMs,
                licenseStatus = model.licenseStatus,
            ),
        )
    }

    private fun receiptJson(
        name: String,
        file: File,
        digest: String,
        sourceDescription: String,
        importedAtEpochMs: Long,
        licenseStatus: String = "Unknown; check the publisher's terms",
    ): JsonObject = buildJsonObject {
        put("schema_version", 1)
        put("file_name", name)
        put("file_size_bytes", file.length())
        put("sha256", digest.lowercase())
        put("source_description", sourceDescription)
        put("license_status", licenseStatus)
        put("imported_at_epoch_ms", importedAtEpochMs)
        put("publisher_authenticity_verified", false)
    }

    private fun writeJsonAtomically(destination: File, temporary: File, json: JsonObject) {
        val encoded = prettyJson.encodeToString(JsonObject.serializer(), json)
        FileOutputStream(temporary).use { output ->
            output.write(encoded.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        check(temporary.renameTo(destination)) { "Could not save model provenance." }
    }

    internal fun receiptFile(file: File): File =
        File(file.parentFile, ".${file.name}.provenance.json")

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).buffered(128 * 1024).use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        return null
    }
}
