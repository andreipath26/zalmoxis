package com.zalmoxis.app

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.security.MessageDigest

/** A file in a portable model artifact. Paths are relative to the artifact root. */
data class ModelArtifactFile(
    val path: String,
    val role: String,
    val sizeBytes: Long,
    val sha256: String,
)

/**
 * Portable model metadata. The manifest is descriptive, not a publisher signature; every file
 * is nevertheless bound to its size and SHA-256 before the artifact is made visible to a runtime.
 */
data class ModelArtifactManifest(
    val artifactId: String,
    val format: String,
    val files: List<ModelArtifactFile>,
    val capabilities: Set<String> = emptySet(),
    val catalogId: String? = null,
    val sourceRepository: String? = null,
    val sourceRevision: String? = null,
    val minimumMemoryGb: Int? = null,
    val schemaVersion: Int = ModelArtifactManifestCodec.CURRENT_SCHEMA_VERSION,
)

object ModelArtifactManifestCodec {
    const val CURRENT_SCHEMA_VERSION = 1
    const val MANIFEST_ENTRY_NAME = "manifest.json"
    private val json = Json { prettyPrint = true }
    private val digestPattern = Regex("[a-fA-F0-9]{64}")
    private val idPattern = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")
    private val rolePattern = Regex("[a-z][a-z0-9._-]{0,31}")
    private val formatPattern = Regex("[a-z][a-z0-9._-]{0,15}")

    fun encode(manifest: ModelArtifactManifest): ByteArray {
        validate(manifest)
        return json.encodeToString(JsonObject.serializer(), toJson(manifest)).toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): ModelArtifactManifest =
        decode(bytes.toString(Charsets.UTF_8))

    fun decode(encoded: String): ModelArtifactManifest {
        val value = runCatching { Json.parseToJsonElement(encoded) }.getOrElse {
            throw IllegalArgumentException("The model artifact manifest is not valid JSON.")
        }
        val objectValue = value as? JsonObject
            ?: throw IllegalArgumentException("The model artifact manifest must be a JSON object.")
        val manifest = runCatching { fromJson(objectValue) }.getOrElse {
            throw IllegalArgumentException("The model artifact manifest is incomplete or malformed.")
        }
        validate(manifest)
        return manifest
    }

    fun validate(manifest: ModelArtifactManifest) {
        require(manifest.schemaVersion == CURRENT_SCHEMA_VERSION) {
            "Unsupported model artifact manifest version."
        }
        require(idPattern.matches(manifest.artifactId)) { "Invalid model artifact identity." }
        require(formatPattern.matches(manifest.format)) { "Invalid model artifact format." }
        require(manifest.files.isNotEmpty() && manifest.files.size <= MAX_FILES) {
            "A model artifact must contain between one and $MAX_FILES files."
        }
        require(manifest.files.count { it.role == PRIMARY_ROLE } == 1) {
            "A model artifact must contain exactly one primary file."
        }
        require(manifest.capabilities.size <= MAX_CAPABILITIES &&
            manifest.capabilities.all { it.isNotBlank() && it.length <= 64 }) {
            "The model artifact capabilities are invalid."
        }
        require(manifest.minimumMemoryGb == null || manifest.minimumMemoryGb in 1..1024) {
            "The model artifact memory requirement is invalid."
        }
        val paths = HashSet<String>()
        manifest.files.forEach { file ->
            require(isSafeRelativePath(file.path)) { "The model artifact contains an unsafe path." }
            require(paths.add(file.path)) { "The model artifact contains a duplicate path." }
            require(rolePattern.matches(file.role)) { "The model artifact contains an invalid file role." }
            require(file.sizeBytes > 0L) { "The model artifact contains an empty file entry." }
            require(digestPattern.matches(file.sha256)) { "The model artifact contains an invalid digest." }
        }
        val primary = manifest.files.single { it.role == PRIMARY_ROLE }
        require(primary.path.substringAfterLast('.').lowercase() in setOf("litertlm", "gguf", "task")) {
            "The model artifact primary file has an unsupported format."
        }
    }

    fun primaryFile(manifest: ModelArtifactManifest): ModelArtifactFile =
        manifest.files.single { it.role == PRIMARY_ROLE }

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

    internal fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith('/') || path.startsWith('\\') || path.contains('\\')) return false
        val parts = path.split('/')
        return parts.none { it.isBlank() || it == "." || it == ".." } &&
            parts.all { it.length <= 255 && !it.contains('\u0000') }
    }

    internal fun toJson(manifest: ModelArtifactManifest): JsonObject {
        validate(manifest)
        return buildJsonObject {
        put("schema_version", manifest.schemaVersion)
        put("artifact_id", manifest.artifactId)
        put("format", manifest.format)
        put("files", buildJsonArray {
            manifest.files.forEach { file ->
                add(buildJsonObject {
                    put("path", file.path)
                    put("role", file.role)
                    put("size_bytes", file.sizeBytes)
                    put("sha256", file.sha256.lowercase())
                })
            }
        })
        put("capabilities", buildJsonArray { manifest.capabilities.sorted().forEach(::add) })
        manifest.catalogId?.let { put("catalog_id", it) }
        manifest.sourceRepository?.let { put("source_repository", it) }
        manifest.sourceRevision?.let { put("source_revision", it) }
        manifest.minimumMemoryGb?.let { put("minimum_memory_gb", it) }
        }
    }

    private fun fromJson(json: JsonObject): ModelArtifactManifest {
        val files = json["files"]?.jsonArray?.map { item ->
            val file = item.jsonObject
            ModelArtifactFile(
                path = file.requiredString("path"),
                role = file.requiredString("role"),
                sizeBytes = file["size_bytes"]?.jsonPrimitive?.longOrNull
                    ?: error("missing size_bytes"),
                sha256 = file.requiredString("sha256"),
            )
        } ?: error("missing files")
        val capabilities = json["capabilities"]?.let { value ->
            value.jsonArray.map { it.jsonPrimitive.content }
        }.orEmpty().toSet()
        return ModelArtifactManifest(
            artifactId = json.requiredString("artifact_id"),
            format = json.requiredString("format"),
            files = files,
            capabilities = capabilities,
            catalogId = json.optionalString("catalog_id"),
            sourceRepository = json.optionalString("source_repository"),
            sourceRevision = json.optionalString("source_revision"),
            minimumMemoryGb = json["minimum_memory_gb"]?.jsonPrimitive?.longOrNull?.toInt(),
            schemaVersion = json["schema_version"]?.jsonPrimitive?.longOrNull?.toInt()
                ?: error("missing schema_version"),
        )
    }

    private fun JsonObject.requiredString(name: String): String =
        this[name]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: error("missing $name")

    private fun JsonObject.optionalString(name: String): String? =
        this[name]?.jsonPrimitive?.contentOrNull

    const val PRIMARY_ROLE = "primary"
    private const val MAX_FILES = 64
    private const val MAX_CAPABILITIES = 64
}
