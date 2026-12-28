package com.zalmoxis.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile

data class LocalModel(
    val name: String,
    val file: File,
    val sizeBytes: Long,
    val sha256: String,
    val sourceDescription: String,
    val licenseStatus: String,
    val importedAtEpochMs: Long,
    val provenanceValid: Boolean = true,
    val manifestValid: Boolean = true,
    val artifactId: String? = null,
    val catalogId: String? = null,
)

object LocalModelCatalog {
    private const val MODEL_EXTENSION = ".litertlm"
    private val prettyJson = Json { prettyPrint = true }
    internal fun supportedImportName(name: String): Boolean =
        name.endsWith(".gguf", true) || name.endsWith(MODEL_EXTENSION, true) || name.endsWith(".task", true)

    fun list(context: Context): List<LocalModel> {
        val directory = File(context.filesDir, "models")
        return directory.walkTopDown()
            .onEnter { it == directory || !it.name.startsWith(".") }
            .toList()
            .filter { it.isFile && supportedImportName(it.name) && isCatalogModelFile(it, directory) }
            .sortedBy { it.name.lowercase() }
            .map { file ->
                val metadata = receiptFile(file)
                val manifest = manifestFile(file)
                if (!metadata.exists() || !manifest.exists()) {
                    createLegacyReceipt(file).also {
                        writeManifest(file, legacyManifest(it))
                        writeReceipt(file, it)
                    }
                } else {
                    val artifactManifest = readManifest(file)
                    readReceipt(file)?.takeIf { artifactManifest != null }?.copy(
                        manifestValid = true,
                        artifactId = artifactManifest?.artifactId,
                        catalogId = artifactManifest?.catalogId,
                    ) ?: LocalModel(
                        name = file.name,
                        file = file,
                        sizeBytes = file.length(),
                        sha256 = "",
                        sourceDescription = "Invalid provenance record; reimport required",
                        licenseStatus = "Unknown; reimport the model to review its source and terms",
                        importedAtEpochMs = file.lastModified(),
                        provenanceValid = false,
                        manifestValid = false,
                    )
                }
            }
    }

    private fun isCatalogModelFile(file: File, modelsDirectory: File): Boolean {
        if (file.parentFile == modelsDirectory) return true
        val siblingManifest = file.parentFile?.listFiles()
            ?.firstOrNull { it.isFile && it.name.endsWith(".manifest.json", ignoreCase = true) }
            ?: return false
        val manifest = runCatching { ModelArtifactManifestCodec.decode(siblingManifest.readBytes()) }.getOrNull()
            ?: return false
        return ModelArtifactManifestCodec.primaryFile(manifest).path == file.name
    }

    fun importFile(context: Context, uri: Uri): File = synchronized(this) {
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
        invalidateVerificationCache(destination)
        val temporary = File(directory, ".import-${UUID.randomUUID()}.partial")
        val backup = File(directory, ".backup-${UUID.randomUUID()}.partial")
        val receipt = receiptFile(destination)
        val receiptTemporary = File(directory, ".receipt-${UUID.randomUUID()}.partial")
        val receiptBackup = File(directory, ".receipt-backup-${UUID.randomUUID()}.partial")
        val manifest = manifestFile(destination)
        val manifestTemporary = File(directory, ".manifest-${UUID.randomUUID()}.partial")
        val manifestBackup = File(directory, ".manifest-backup-${UUID.randomUUID()}.partial")
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Could not open the selected model file." }
                FileOutputStream(temporary).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            require(temporary.length() > 0L) { "The selected file is empty." }
            val digest = sha256(temporary)
            val artifactManifest = ModelArtifactManifest(
                artifactId = "local-${digest.take(24)}",
                format = safeName.substringAfterLast('.').lowercase(),
                files = listOf(ModelArtifactFile(
                    path = safeName,
                    role = ModelArtifactManifestCodec.PRIMARY_ROLE,
                    sizeBytes = temporary.length(),
                    sha256 = digest,
                )),
            )
            val receiptContent = receiptJson(
                name = safeName,
                file = temporary,
                digest = digest,
                sourceDescription = "Selected through Android document picker",
                importedAtEpochMs = System.currentTimeMillis(),
                manifestSha256 = ModelArtifactManifestCodec.sha256(ModelArtifactManifestCodec.encode(artifactManifest)),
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
            val hadManifest = manifest.exists()
            if (hadManifest && !manifest.renameTo(manifestBackup)) {
                if (hadDestination) backup.renameTo(destination)
                if (hadReceipt) receiptBackup.renameTo(receipt)
                error("Could not safely replace the model artifact manifest.")
            }
            if (!temporary.renameTo(destination)) {
                if (hadDestination) backup.renameTo(destination)
                if (hadReceipt) receiptBackup.renameTo(receipt)
                if (hadManifest) manifestBackup.renameTo(manifest)
                error("Could not finish importing the model.")
            }

            try {
                writeJsonAtomically(manifest, manifestTemporary, ModelArtifactManifestCodec.toJson(artifactManifest))
                writeJsonAtomically(receipt, receiptTemporary, receiptContent)
                verifyFile(destination)
            } catch (error: Exception) {
                destination.delete()
                receipt.delete()
                manifest.delete()
                if (hadDestination) backup.renameTo(destination)
                if (hadReceipt) receiptBackup.renameTo(receipt)
                if (hadManifest) manifestBackup.renameTo(manifest)
                throw error
            }
            backup.delete()
            receiptBackup.delete()
            manifestBackup.delete()
            invalidateVerificationCache(destination)
            return destination
        } finally {
            temporary.delete()
            receiptTemporary.delete()
            manifestTemporary.delete()
            if (backup.exists() && !destination.exists()) backup.renameTo(destination)
            if (receiptBackup.exists() && !receipt.exists()) receiptBackup.renameTo(receipt)
            if (manifestBackup.exists() && !manifest.exists()) manifestBackup.renameTo(manifest)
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

    private fun invalidateVerificationCache(file: File) {
        val prefix = "${file.absolutePath}|"
        verificationCache.keys.removeIf { it == file.absolutePath || it.startsWith(prefix) }
    }

    internal fun verificationCacheSize(): Int = verificationCache.size

    @Suppress("UNUSED_PARAMETER")
    fun verify(context: Context, file: File): String = verifyFile(file)

    internal fun isVerifiedArtifact(context: Context, entry: ModelCatalogEntry, file: File): Boolean =
        runCatching {
            val cacheIdentity = listOf(entry.id, entry.revision, entry.sha256.orEmpty()).joinToString("|")
            val actualDigest = verifyFile(file, cacheIdentity)
            list(context).any {
                ModelProvisioningManager.isVerifiedInstall(entry, it) &&
                    it.sha256.equals(actualDigest, ignoreCase = true)
            }
        }.getOrDefault(false)

    /**
     * Detects local changes since import. A local SHA-256 receipt does not authenticate a publisher.
     * Caches verified SHA-256 digests keyed by (absolutePath, catalog identity, length,
     * lastModified) so repeated calls skip multi-gigabyte re-hashing while any mutation or
     * pinned revision/digest change invalidates the relevant cache entry.
     */
    internal fun verifyFile(file: File, cacheIdentity: String = ""): String {
        require(file.isFile) { "The model file is missing." }
        val cacheKey = "${file.absolutePath}|$cacheIdentity"
        val metadata = receiptFile(file)
        val receipt = if (metadata.exists()) {
            readReceipt(file) ?: run {
                invalidateVerificationCache(file)
                throw IllegalArgumentException("The model provenance record is invalid. Reimport the model to review it.")
            }
        } else {
            createLegacyReceipt(file).also {
                writeManifest(file, legacyManifest(it))
                writeReceipt(file, it)
            }
        }
        val manifest = readManifest(file)
            ?: error("The model artifact manifest is invalid. Reimport the file to review it.")
        val recordedManifestDigest = Json.parseToJsonElement(metadata.readText())
            .jsonObject["manifest_sha256"]?.jsonPrimitive?.contentOrNull
        require(recordedManifestDigest.equals(
            ModelArtifactManifestCodec.sha256(ModelArtifactManifestCodec.encode(manifest)),
            ignoreCase = true,
        )) { "The model artifact manifest is not bound to its provenance record." }
        val primary = ModelArtifactManifestCodec.primaryFile(manifest)
        require(primary.path == file.name) {
            "The model artifact manifest does not identify this model file as its primary artifact."
        }
        val root = requireNotNull(file.parentFile).canonicalFile
        manifest.files.forEach { artifactFile ->
            val candidate = File(root, artifactFile.path).canonicalFile
            require(candidate.path.startsWith(root.path + File.separator) || candidate == root) {
                "The model artifact manifest contains an unsafe path."
            }
            require(candidate.isFile && candidate.length() == artifactFile.sizeBytes) {
                "A model artifact file is missing or has the wrong size."
            }
            val actual = sha256(candidate)
            require(actual.equals(artifactFile.sha256, ignoreCase = true)) {
                "A model artifact file failed its SHA-256 verification."
            }
        }
        val length = file.length()
        val modified = file.lastModified()
        val cached = verificationCache[cacheKey]
        if (cached != null &&
            cached.length == length &&
            cached.lastModified == modified &&
            cached.sha256.equals(receipt.sha256, ignoreCase = true)
        ) {
            return cached.sha256
        }
        val actual = sha256(file)
        if (!actual.equals(receipt.sha256, ignoreCase = true)) {
            invalidateVerificationCache(file)
            error("Model file changed since its provenance record was created. Reimport the file to review it.")
        }
        verificationCache[cacheKey] = CachedVerification(length, modified, actual)
        return actual
    }

    fun delete(model: LocalModel): Boolean {
        invalidateVerificationCache(model.file)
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
            invalidateVerificationCache(destination)
            val receipt = receiptFile(destination)
            val manifest = manifestFile(destination)
            val backup = File(directory, ".download-backup-${UUID.randomUUID()}.partial")
            val receiptBackup = File(directory, ".download-receipt-backup-${UUID.randomUUID()}.partial")
            val receiptTemporary = File(directory, ".download-receipt-${UUID.randomUUID()}.partial")
            val manifestTemporary = File(directory, ".download-manifest-${UUID.randomUUID()}.partial")
            val manifestBackup = File(directory, ".download-manifest-backup-${UUID.randomUUID()}.partial")
            val artifactManifest = ModelCatalog.artifactManifest(entry, installedDigest)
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
                put("manifest_sha256", ModelArtifactManifestCodec.sha256(ModelArtifactManifestCodec.encode(artifactManifest)))
            }

            var hadDestination = false
            var hadReceipt = false
            var hadManifest = false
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
                if (manifest.exists()) {
                    check(manifest.renameTo(manifestBackup)) {
                        "Could not safely replace the existing model artifact manifest."
                    }
                    hadManifest = true
                }
                check(partial.renameTo(destination)) { "Could not finish installing the model." }
                installedNewModel = true
                writeJsonAtomically(manifest, manifestTemporary, ModelArtifactManifestCodec.toJson(artifactManifest))
                writeJsonAtomically(receipt, receiptTemporary, receiptContent)
                installedNewReceipt = true
                verifyFile(destination)
                backup.delete()
                receiptBackup.delete()
                manifestBackup.delete()
                destination
            } catch (error: Exception) {
                if (installedNewModel) destination.delete()
                if (installedNewReceipt) receipt.delete()
                if (installedNewModel || hadManifest) manifest.delete()
                if (hadDestination && backup.exists()) backup.renameTo(destination)
                if (hadReceipt && receiptBackup.exists()) receiptBackup.renameTo(receipt)
                if (hadManifest && manifestBackup.exists()) manifestBackup.renameTo(manifest)
                throw error
            } finally {
                receiptTemporary.delete()
                manifestTemporary.delete()
                if (backup.exists() && !destination.exists()) backup.renameTo(destination)
                if (receiptBackup.exists() && !receipt.exists()) receiptBackup.renameTo(receipt)
                if (manifestBackup.exists() && !manifest.exists()) manifestBackup.renameTo(manifest)
                // Preserve recovery copies if restoring either original failed.
            }
        }

    /** Imports a .zip/.zmodel bundle without exposing any file until every declared file verifies. */
    fun importPortableBundle(context: Context, uri: Uri): File = synchronized(this) {
        val directory = File(context.filesDir, "models").apply { mkdirs() }
        val zipTemporary = File(directory, ".bundle-${UUID.randomUUID()}.partial")
        val stage = File(directory, ".artifact-${UUID.randomUUID()}.partial")
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Could not open the model artifact bundle." }
                FileOutputStream(zipTemporary).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            stage.mkdirs()
            ZipFile(zipTemporary).use { zip ->
                val manifestEntry = zip.getEntry(ModelArtifactManifestCodec.MANIFEST_ENTRY_NAME)
                    ?: error("The model artifact bundle has no manifest.json.")
                require(!manifestEntry.isDirectory) { "The model artifact manifest is a directory." }
                val manifest = ModelArtifactManifestCodec.decode(zip.getInputStream(manifestEntry).use { it.readBytes() })
                require(manifest.files.all { '/' !in it.path }) {
                    "Portable model bundle files must be at the artifact root."
                }
                val declared = manifest.files.map { it.path }.toSet()
                val zipEntries = zip.entries().asSequence().toList()
                val actualEntries = zipEntries
                    .filterNot { it.isDirectory || it.name == ModelArtifactManifestCodec.MANIFEST_ENTRY_NAME }
                    .map { it.name }
                    .toSet()
                require(zipEntries.count { !it.isDirectory } == actualEntries.size + 1) {
                    "The model artifact bundle contains duplicate files."
                }
                require(actualEntries == declared) { "The model artifact bundle contains undeclared or missing files." }
                manifest.files.forEach { artifactFile ->
                    val entry = zip.getEntry(artifactFile.path)
                        ?: error("The model artifact is missing ${artifactFile.path}.")
                    val outputFile = File(stage, artifactFile.path)
                    FileOutputStream(outputFile).use { output ->
                        zip.getInputStream(entry).use { input -> input.copyTo(output) }
                        output.fd.sync()
                    }
                    require(outputFile.length() == artifactFile.sizeBytes) {
                        "The model artifact file ${artifactFile.path} has the wrong size."
                    }
                    require(sha256(outputFile).equals(artifactFile.sha256, ignoreCase = true)) {
                        "The model artifact file ${artifactFile.path} failed SHA-256 verification."
                    }
                }
                val primary = ModelArtifactManifestCodec.primaryFile(manifest)
                val primaryFile = File(stage, primary.path)
                val stagedManifest = manifestFile(primaryFile)
                writeJsonAtomically(
                    stagedManifest,
                    File(stage, ".manifest-${UUID.randomUUID()}.partial"),
                    ModelArtifactManifestCodec.toJson(manifest),
                )
                val stagedReceipt = receiptFile(primaryFile)
                writeJsonAtomically(
                    stagedReceipt,
                    File(stage, ".receipt-${UUID.randomUUID()}.partial"),
                    receiptJson(
                        name = primaryFile.name,
                        file = primaryFile,
                        digest = primary.sha256,
                        sourceDescription = "Portable model artifact ${manifest.artifactId}",
                        importedAtEpochMs = System.currentTimeMillis(),
                        manifestSha256 = ModelArtifactManifestCodec.sha256(ModelArtifactManifestCodec.encode(manifest)),
                    ),
                )
                val destinationRoot = File(directory, "artifact-${manifest.artifactId}")
                val backupRoot = File(directory, ".artifact-backup-${UUID.randomUUID()}.partial")
                if (destinationRoot.exists()) check(destinationRoot.renameTo(backupRoot)) {
                    "Could not safely replace the existing model artifact."
                }
                try {
                    check(stage.renameTo(destinationRoot)) { "Could not commit the model artifact." }
                } catch (error: Exception) {
                    if (backupRoot.exists()) backupRoot.renameTo(destinationRoot)
                    throw error
                }
                val committedPrimary = File(destinationRoot, primary.path)
                try {
                    verifyFile(committedPrimary)
                } catch (error: Exception) {
                    destinationRoot.deleteRecursively()
                    if (backupRoot.exists()) backupRoot.renameTo(destinationRoot)
                    throw error
                }
                backupRoot.deleteRecursively()
                return committedPrimary
            }
        } finally {
            zipTemporary.delete()
            if (stage.exists()) stage.deleteRecursively()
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

    private fun legacyManifest(model: LocalModel): ModelArtifactManifest = ModelArtifactManifest(
        artifactId = "local-${model.sha256.take(24)}",
        format = model.name.substringAfterLast('.').lowercase(),
        files = listOf(ModelArtifactFile(
            path = model.name,
            role = ModelArtifactManifestCodec.PRIMARY_ROLE,
            sizeBytes = model.sizeBytes,
            sha256 = model.sha256,
        )),
    )

    internal fun manifestFile(file: File): File =
        File(file.parentFile, ".${file.name}.manifest.json")

    internal fun readManifest(file: File): ModelArtifactManifest? = runCatching {
        ModelArtifactManifestCodec.decode(manifestFile(file).readBytes())
    }.getOrNull()

    private fun writeManifest(file: File, manifest: ModelArtifactManifest) {
        val temporary = File(file.parentFile, ".manifest-${UUID.randomUUID()}.partial")
        writeJsonAtomically(manifestFile(file), temporary, ModelArtifactManifestCodec.toJson(manifest))
    }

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
                manifestSha256 = readManifest(file)?.let {
                    ModelArtifactManifestCodec.sha256(ModelArtifactManifestCodec.encode(it))
                },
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
        manifestSha256: String? = null,
    ): JsonObject = buildJsonObject {
        put("schema_version", 1)
        put("file_name", name)
        put("file_size_bytes", file.length())
        put("sha256", digest.lowercase())
        put("source_description", sourceDescription)
        put("license_status", licenseStatus)
        put("imported_at_epoch_ms", importedAtEpochMs)
        put("publisher_authenticity_verified", false)
        manifestSha256?.let { put("manifest_sha256", it.lowercase()) }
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
