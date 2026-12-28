package com.zalmoxis.app

import com.zalmoxis.app.gallery.GalleryParityCatalog
import com.zalmoxis.app.gallery.GalleryTaskKind

/**
 * Android LLM model entries mirrored from Google AI Edge Gallery 1.0.24
 * (f897c22cb4a09a5b1f6746407ce5bf6573872436), model_allowlists/1_0_24.json.
 *
 * Gallery pins repository revision and file size. SHA-256 is kept only where Zalmoxis already
 * has a verified digest; the local install receipt computes and checks a digest for the other
 * Gallery entries.
 */
enum class ModelPurpose {
    CHAT, EMBEDDING, MOBILE_ACTIONS, IMAGE_SEGMENTATION, SPEECH_RECOGNITION, SPEECH_SYNTHESIS
}

data class ModelCatalogEntry(
    val id: String,
    val displayName: String,
    val repoId: String,
    val revision: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val licenseName: String,
    val licenseUrl: String,
    val minimumMemoryGb: Int,
    val modalities: Set<String>,
    val summary: String,
    val maxTokens: Int? = null,
    val topK: Int = 64,
    val topP: Float = 0.95f,
    val temperature: Float = 1.0f,
    val accelerators: List<String> = listOf("gpu"),
    /** True only for catalog models verified to support LiteRT-LM native function calling. */
    val supportsToolCalling: Boolean = false,
    val purpose: ModelPurpose = ModelPurpose.CHAT,
    val galleryTaskIds: Set<String> = emptySet(),
    val supportedLanguages: Set<String> = emptySet(),
    val sourceUrlOverride: String? = null,
) {
    val downloadUrl: String
        get() = sourceUrlOverride ?: "https://huggingface.co/${repoId}/resolve/${revision}/${fileName}?download=true"
}

object ModelCatalog {
    private const val APACHE_2 = "https://www.apache.org/licenses/LICENSE-2.0"
    private const val GEMMA_TERMS = "https://ai.google.dev/gemma/terms"

    private val chatEntries: List<ModelCatalogEntry> = listOf(
        ModelCatalogEntry(
            id = "gemma-4-e2b-it",
            displayName = "Gemma 4 E2B IT",
            repoId = "litert-community/gemma-4-E2B-it-litert-lm",
            revision = "7fa1d78473894f7e736a21d920c3aa80f950c0db",
            fileName = "gemma-4-E2B-it.litertlm",
            sizeBytes = 2_583_085_056L,
            sha256 = "ab7838cdfc8f77e54d8ca45eadceb20452d9f01e4bfade03e5dce27911b27e42",
            licenseName = "Apache-2.0",
            licenseUrl = APACHE_2,
            minimumMemoryGb = 8,
            modalities = setOf("text", "image", "audio"),
            summary = "Gallery allowlist: Gemma 4 E2B MTP update; multimodal, 32K context.",
            maxTokens = 4000,
            topK = 64,
            topP = 0.95f,
            temperature = 1.0f,
            accelerators = listOf("gpu", "cpu"),
            supportsToolCalling = true,
        ),
        ModelCatalogEntry(
            id = "gemma-4-e4b-it",
            displayName = "Gemma 4 E4B IT",
            repoId = "litert-community/gemma-4-E4B-it-litert-lm",
            revision = "9695417f248178c63a9f318c6e0c56cb917cb837",
            fileName = "gemma-4-E4B-it.litertlm",
            sizeBytes = 3_654_467_584L,
            sha256 = "f335f2bfd1b758dc6476db16c0f41854bd6237e2658d604cbe566bcefd00a7bc",
            licenseName = "Apache-2.0",
            licenseUrl = APACHE_2,
            minimumMemoryGb = 12,
            modalities = setOf("text", "image", "audio"),
            summary = "Gallery allowlist: Gemma 4 E4B MTP update; multimodal, 32K context.",
            maxTokens = 4000,
            topK = 64,
            topP = 0.95f,
            temperature = 1.0f,
            accelerators = listOf("gpu", "cpu"),
            supportsToolCalling = true,
        ),
        ModelCatalogEntry(
            id = "gemma-3n-e2b-it",
            displayName = "Gemma 3n E2B IT",
            repoId = "google/gemma-3n-E2B-it-litert-lm",
            revision = "ba9ca88da013b537b6ed38108be609b8db1c3a16",
            fileName = "gemma-3n-E2B-it-int4.litertlm",
            sizeBytes = 3_655_827_456L,
            sha256 = "",
            licenseName = "Gemma license",
            licenseUrl = GEMMA_TERMS,
            minimumMemoryGb = 8,
            modalities = setOf("text", "image", "audio"),
            summary = "Gallery allowlist: Gemma 3n E2B; 4096-token context.",
            maxTokens = 4096,
            topK = 64,
            topP = 0.95f,
            temperature = 1.0f,
            accelerators = listOf("cpu", "gpu"),
        ),
        ModelCatalogEntry(
            id = "gemma-3n-e4b-it",
            displayName = "Gemma 3n E4B IT",
            repoId = "google/gemma-3n-E4B-it-litert-lm",
            revision = "297ed75955702dec3503e00c2c2ecbbf475300bc",
            fileName = "gemma-3n-E4B-it-int4.litertlm",
            sizeBytes = 4_919_541_760L,
            sha256 = "",
            licenseName = "Gemma license",
            licenseUrl = GEMMA_TERMS,
            minimumMemoryGb = 12,
            modalities = setOf("text", "image", "audio"),
            summary = "Gallery allowlist: Gemma 3n E4B; 4096-token context.",
            maxTokens = 4096,
            topK = 64,
            topP = 0.95f,
            temperature = 1.0f,
            accelerators = listOf("cpu", "gpu"),
        ),
        ModelCatalogEntry(
            id = "gemma3-1b-it",
            displayName = "Gemma 3 1B IT",
            repoId = "litert-community/Gemma3-1B-IT",
            revision = "42d538a932e8d5b12e6b3b455f5572560bd60b2c",
            fileName = "gemma3-1b-it-int4.litertlm",
            sizeBytes = 584_417_280L,
            sha256 = "",
            licenseName = "Gemma license",
            licenseUrl = GEMMA_TERMS,
            minimumMemoryGb = 6,
            modalities = setOf("text"),
            summary = "Gallery allowlist: Gemma 3 1B.",
            maxTokens = 1024,
            topK = 64,
            topP = 0.95f,
            temperature = 1.0f,
            accelerators = listOf("gpu", "cpu"),
        ),
    )

    private fun GalleryTaskKind.toModelPurpose(): ModelPurpose = when (this) {
        GalleryTaskKind.CHAT -> ModelPurpose.CHAT
        GalleryTaskKind.EMBEDDING -> ModelPurpose.EMBEDDING
        GalleryTaskKind.MOBILE_ACTIONS -> ModelPurpose.MOBILE_ACTIONS
        GalleryTaskKind.IMAGE_SEGMENTATION -> ModelPurpose.IMAGE_SEGMENTATION
        GalleryTaskKind.SPEECH_RECOGNITION -> ModelPurpose.SPEECH_RECOGNITION
        GalleryTaskKind.SPEECH_SYNTHESIS -> ModelPurpose.SPEECH_SYNTHESIS
    }

    private val galleryTaskEntries: List<ModelCatalogEntry> =
        GalleryParityCatalog.downloadableModels()
            .filter { it.kind != GalleryTaskKind.CHAT }
            .map { task ->
                val repository = requireNotNull(task.repoId) { "Downloadable task model must have a repository." }
                val revision = requireNotNull(task.revision) { "Downloadable task model must have a pinned revision." }
                ModelCatalogEntry(
                    id = task.id,
                    displayName = task.name,
                    repoId = repository,
                    revision = revision,
                    fileName = task.fileName,
                    sizeBytes = task.sizeBytes,
                    sha256 = "",
                    licenseName = task.license ?: "Review upstream model license",
                    licenseUrl = if (task.license == "Gemma license") GEMMA_TERMS else APACHE_2,
                    minimumMemoryGb = task.minimumMemoryGb ?: 4,
                    modalities = task.inputModalities,
                    summary = "Gallery 1.0.24 task: ${task.taskIds.joinToString().ifBlank { task.kind.name.lowercase() }}. " +
                        if (task.languages.isEmpty()) "Use its dedicated task runtime." else "Languages: ${task.languages.joinToString()}.",
                    maxTokens = if (task.kind == GalleryTaskKind.MOBILE_ACTIONS) 1024 else 0,
                    accelerators = listOf("cpu", "gpu"),
                    purpose = task.kind.toModelPurpose(),
                    supportsToolCalling = false,
                    galleryTaskIds = task.taskIds,
                    supportedLanguages = task.languages,
                    sourceUrlOverride = task.downloadUrl,
                )
            }

    val entries: List<ModelCatalogEntry> = chatEntries + galleryTaskEntries
    val chatModels: List<ModelCatalogEntry> get() = entries.filter { it.purpose == ModelPurpose.CHAT }
    fun isChatModelFile(fileName: String): Boolean {
        val purpose = entries.firstOrNull { it.fileName.equals(fileName, ignoreCase = true) }?.purpose
        return purpose == null || purpose == ModelPurpose.CHAT ||
            purpose == ModelPurpose.MOBILE_ACTIONS
    }

    fun find(id: String): ModelCatalogEntry? = entries.firstOrNull { it.id == id }

    fun artifactManifest(entry: ModelCatalogEntry, digest: String = entry.sha256): ModelArtifactManifest {
        val normalizedDigest = digest.lowercase()
        require(normalizedDigest.matches(Regex("[a-f0-9]{64}"))) {
            "A model artifact manifest requires a SHA-256 digest."
        }
        return ModelArtifactManifest(
            artifactId = entry.id,
            format = entry.fileName.substringAfterLast('.').lowercase(),
            files = listOf(ModelArtifactFile(
                path = entry.fileName,
                role = ModelArtifactManifestCodec.PRIMARY_ROLE,
                sizeBytes = entry.sizeBytes,
                sha256 = normalizedDigest,
            )),
            capabilities = entry.modalities,
            catalogId = entry.id,
            sourceRepository = entry.repoId,
            sourceRevision = entry.revision,
            minimumMemoryGb = entry.minimumMemoryGb,
        )
    }
}
