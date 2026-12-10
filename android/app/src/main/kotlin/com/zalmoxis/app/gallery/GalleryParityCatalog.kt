package com.zalmoxis.app.gallery

/**
 * Google AI Edge Gallery Android 1.0.24 model/task entries adopted by Zalmoxis.
 *
 * This registry deliberately separates a model file from the runtime that can consume it. A model
 * listed here must never be treated as a general chat model unless its task kind is CHAT.
 * Metadata is mirrored from Google AI Edge Gallery model_allowlists/1_0_24.json at
 * f897c22cb4a09a5b1f6746407ce5bf6573872436.
 */
enum class GalleryTaskKind {
    CHAT,
    EMBEDDING,
    MOBILE_ACTIONS,
    IMAGE_SEGMENTATION,
    SPEECH_RECOGNITION,
    SPEECH_SYNTHESIS,
}

enum class GalleryRuntime {
    LITERT_LM_CHAT,
    MEDIAPIPE_UNIVERSAL_EMBEDDER,
    LITERT_LM_FUNCTIONGEMMA,
    MEDIAPIPE_INTERACTIVE_SEGMENTER,
    ML_KIT_GENAI_ASR,
    MEDIAPIPE_AUDIO_TRANSCRIBER,
    ML_KIT_GENAI_TTS,
    MEDIAPIPE_TEXT_TO_SPEECH,
}

data class GalleryModelDefinition(
    val id: String,
    val name: String,
    val kind: GalleryTaskKind,
    val runtime: GalleryRuntime,
    val repoId: String? = null,
    val revision: String? = null,
    val fileName: String,
    val sourceUrlOverride: String? = null,
    val sizeBytes: Long = 0L,
    val minimumMemoryGb: Int? = null,
    val languages: Set<String> = emptySet(),
    val inputModalities: Set<String> = emptySet(),
    val taskIds: Set<String> = emptySet(),
    val license: String? = null,
    val systemManaged: Boolean = false,
) {
    val downloadUrl: String? get() = sourceUrlOverride ?: repoId?.let { repo ->
        revision?.let { rev -> "https://huggingface.co/$repo/resolve/$rev/$fileName?download=true" }
    }
    val downloadable: Boolean get() = !systemManaged && sizeBytes > 0L && downloadUrl != null
}

/** The selected Gallery 1.0.24 Android entries supported in Zalmoxis. */
object GalleryParityCatalog {
    private const val HF = "https://huggingface.co"
    private const val GEMMA_LICENSE = "https://ai.google.dev/gemma/terms"

    val models: List<GalleryModelDefinition> = listOf(
        GalleryModelDefinition(
            id = "gemma-4-e2b-it", name = "Gemma-4-E2B-it", kind = GalleryTaskKind.CHAT,
            runtime = GalleryRuntime.LITERT_LM_CHAT, repoId = "litert-community/gemma-4-E2B-it-litert-lm",
            revision = "7fa1d78473894f7e736a21d920c3aa80f950c0db",
            fileName = "gemma-4-E2B-it.litertlm", sizeBytes = 2_583_085_056L, minimumMemoryGb = 8,
            inputModalities = setOf("text", "image", "audio"),
            taskIds = setOf("llm_chat", "llm_prompt_lab", "llm_agent_chat", "llm_ask_image", "llm_ask_audio"),
            license = "Apache-2.0",
        ),
        GalleryModelDefinition(
            id = "gemma-4-e4b-it", name = "Gemma-4-E4B-it", kind = GalleryTaskKind.CHAT,
            runtime = GalleryRuntime.LITERT_LM_CHAT, repoId = "litert-community/gemma-4-E4B-it-litert-lm",
            revision = "9695417f248178c63a9f318c6e0c56cb917cb837",
            fileName = "gemma-4-E4B-it.litertlm", sizeBytes = 3_654_467_584L, minimumMemoryGb = 12,
            inputModalities = setOf("text", "image", "audio"),
            taskIds = setOf("llm_chat", "llm_prompt_lab", "llm_agent_chat", "llm_ask_image", "llm_ask_audio"),
            license = "Apache-2.0",
        ),
        GalleryModelDefinition(
            id = "gemma-3n-e2b-it", name = "Gemma-3n-E2B-it", kind = GalleryTaskKind.CHAT,
            runtime = GalleryRuntime.LITERT_LM_CHAT, repoId = "google/gemma-3n-E2B-it-litert-lm",
            revision = "ba9ca88da013b537b6ed38108be609b8db1c3a16",
            fileName = "gemma-3n-E2B-it-int4.litertlm", sizeBytes = 3_655_827_456L, minimumMemoryGb = 8,
            inputModalities = setOf("text", "image", "audio"),
            taskIds = setOf("llm_chat", "llm_prompt_lab", "llm_ask_image", "llm_ask_audio"),
            license = "Gemma license",
        ),
        GalleryModelDefinition(
            id = "gemma-3n-e4b-it", name = "Gemma-3n-E4B-it", kind = GalleryTaskKind.CHAT,
            runtime = GalleryRuntime.LITERT_LM_CHAT, repoId = "google/gemma-3n-E4B-it-litert-lm",
            revision = "297ed75955702dec3503e00c2c2ecbbf475300bc",
            fileName = "gemma-3n-E4B-it-int4.litertlm", sizeBytes = 4_919_541_760L, minimumMemoryGb = 12,
            inputModalities = setOf("text", "image", "audio"),
            taskIds = setOf("llm_chat", "llm_prompt_lab", "llm_ask_image", "llm_ask_audio"),
            license = "Gemma license",
        ),
        GalleryModelDefinition(
            id = "gemma3-1b-it", name = "Gemma3-1B-IT", kind = GalleryTaskKind.CHAT,
            runtime = GalleryRuntime.LITERT_LM_CHAT, repoId = "litert-community/Gemma3-1B-IT",
            revision = "42d538a932e8d5b12e6b3b455f5572560bd60b2c",
            fileName = "gemma3-1b-it-int4.litertlm", sizeBytes = 584_417_280L, minimumMemoryGb = 6,
            inputModalities = setOf("text"), taskIds = setOf("llm_chat", "llm_prompt_lab"),
            license = GEMMA_LICENSE,
        ),
        GalleryModelDefinition(
            id = "embeddinggemma-2-740m", name = "EmbeddingGemma-2 740M",
            kind = GalleryTaskKind.EMBEDDING, runtime = GalleryRuntime.MEDIAPIPE_UNIVERSAL_EMBEDDER,
            repoId = "litert-community/embeddinggemma-2-740m-litert-lm",
            revision = "86b903a293f96d042bb92e1b7af333d94114458f",
            fileName = "embeddinggemma-2-740m.litertlm", sizeBytes = 484_622_336L,
            inputModalities = setOf("text", "image", "audio", "video"),
            taskIds = setOf("smart_album", "video_moment_finder", "decision_lab"),
            license = "Apache-2.0",
        ),
        GalleryModelDefinition(
            id = "mobileactions-270m", name = "MobileActions-270M", kind = GalleryTaskKind.MOBILE_ACTIONS,
            runtime = GalleryRuntime.LITERT_LM_FUNCTIONGEMMA,
            repoId = "litert-community/functiongemma-270m-ft-mobile-actions",
            revision = "38942192c9b723af836d489074823ff33d4a3e7a",
            fileName = "mobile_actions_q8_ekv1024.litertlm", sizeBytes = 288_964_608L,
            minimumMemoryGb = 6, inputModalities = setOf("text"), taskIds = setOf("llm_mobile_actions"),
            license = "Gemma license",
        ),        GalleryModelDefinition(
            id = "magic-touch", name = "Magic touch", kind = GalleryTaskKind.IMAGE_SEGMENTATION,
            runtime = GalleryRuntime.MEDIAPIPE_INTERACTIVE_SEGMENTER, repoId = "google-storage",
            revision = "20260810", fileName = "interactive_segmentation.task",
            sourceUrlOverride = "https://storage.googleapis.com/mediapipe-models/interactive_segmenter_v2/magic_touch/int8/latest/interactive_segmentation.task",
            sizeBytes = 30_525_312L, inputModalities = setOf("image"), taskIds = setOf("mp_scrapbook"),
            license = "Apache-2.0",
        ),
        GalleryModelDefinition(
            id = "mlkit-asr-basic", name = "ML Kit ASR (Basic)", kind = GalleryTaskKind.SPEECH_RECOGNITION,
            runtime = GalleryRuntime.ML_KIT_GENAI_ASR, fileName = "system-managed", systemManaged = true,
            languages = setOf("en-US", "fr-FR", "it-IT", "de-DE", "es-ES", "hi-IN", "ja-JP", "pt-BR", "tr-TR", "pl-PL", "cmn-Hans-CN", "ko-KR", "cmn-Hant-TW", "ru-RU", "vi-VN"),
        ),
        GalleryModelDefinition(
            id = "mlkit-asr-advanced", name = "ML Kit ASR (Advanced)", kind = GalleryTaskKind.SPEECH_RECOGNITION,
            runtime = GalleryRuntime.ML_KIT_GENAI_ASR, fileName = "system-managed", systemManaged = true,
            languages = setOf("en-US", "ko-KR", "es-ES", "fr-FR", "de-DE", "it-IT", "pt-PT", "cmn-Hans-CN", "cmn-Hant-TW", "ja-JP", "th-TH", "ru-RU", "nl-NL", "da-DK", "sv-SE", "pl-PL", "hi-IN", "vi-VN", "id-ID", "ar-SA", "tr-TR"),
        ),
        GalleryModelDefinition(
            id = "parakeet-tdt-0-6b-v3", name = "Parakeet TDT 0.6B ASR v3",
            kind = GalleryTaskKind.SPEECH_RECOGNITION, runtime = GalleryRuntime.MEDIAPIPE_AUDIO_TRANSCRIBER,
            repoId = "litert-community/parakeet-tdt-0.6b-v3",
            revision = "3ce205aa928f443f423214195cfe83ebe4802826",
            fileName = "parakeet_tdt_0.6b_v3_5s_i8_stateful.litertlm", sizeBytes = 614_588_752L,
            minimumMemoryGb = 4, languages = setOf("bg-BG", "hr-HR", "cs-CZ", "da-DK", "nl-NL", "en-US", "et-EE", "fi-FI", "fr-FR", "de-DE", "el-GR", "hu-HU", "it-IT", "lv-LV", "lt-LT", "mt-MT", "pl-PL", "pt-PT", "ro-RO", "ru-RU", "sk-SK", "sl-SI", "es-ES", "sv-SE", "uk-UA"),
            inputModalities = setOf("audio"), license = "Apache-2.0",
        ),
        GalleryModelDefinition(
            id = "mlkit-tts", name = "ML Kit TTS", kind = GalleryTaskKind.SPEECH_SYNTHESIS,
            runtime = GalleryRuntime.ML_KIT_GENAI_TTS, fileName = "system-managed", systemManaged = true,
            languages = setOf("da-DK", "de-DE", "en-GB", "en-US", "es-ES", "es-US", "fr-CA", "fr-FR", "hi-IN", "id-ID", "it-IT", "ja-JP", "ko-KR", "nb-NO", "nl-NL", "pl-PL", "pt-BR", "ru-RU", "sv-SE", "tr-TR"),
        ),
        GalleryModelDefinition(
            id = "kokoro-82m", name = "Kokoro 82M", kind = GalleryTaskKind.SPEECH_SYNTHESIS,
            runtime = GalleryRuntime.MEDIAPIPE_TEXT_TO_SPEECH, repoId = "litert-community/Kokoro-82M",
            revision = "81e43a025bccabcbbd487f08bc3ebd65b5fc7295",
            fileName = "kokoro_int8_gpu_fp16.litertlm", sizeBytes = 294_750_530L, minimumMemoryGb = 4,
            languages = setOf("en-US", "en-GB", "es-ES", "fr-FR", "hi-IN", "it-IT", "pt-BR", "ja-JP", "zh-CN"),
            inputModalities = setOf("text"), license = "Apache-2.0",
        ),
        GalleryModelDefinition(
            id = "pockettts-100m", name = "PocketTTS 100M", kind = GalleryTaskKind.SPEECH_SYNTHESIS,
            runtime = GalleryRuntime.MEDIAPIPE_TEXT_TO_SPEECH, repoId = "litert-community/pocket-tts",
            revision = "bca93d6756489f9403f94d66826cfa65f80023a1",
            fileName = "pocket_tts_int8.litertlm", sizeBytes = 760_061_960L, minimumMemoryGb = 4,
            languages = setOf("en-US", "fr-FR", "de-DE", "es-ES", "it-IT", "pt-BR", "nl-NL"),
            inputModalities = setOf("text"), license = "Apache-2.0",
        ),
        GalleryModelDefinition(
            id = "phonon-31m", name = "Phonon 31M", kind = GalleryTaskKind.SPEECH_SYNTHESIS,
            runtime = GalleryRuntime.MEDIAPIPE_TEXT_TO_SPEECH, repoId = "litert-community/phonon-31m-en",
            revision = "5831f6fe488a37eae179c2a22bb297f9bc175a5c",
            fileName = "phonon_int8.litertlm", sizeBytes = 87_205_888L, minimumMemoryGb = 4,
            languages = setOf("en-US"), inputModalities = setOf("text"), license = "Apache-2.0",
        ),
    )

    val systemAndDemoCapabilities: Map<String, Set<String>> = mapOf(
        "android_speech_recognizer" to setOf("on-device recognition", "device-provided language inventory"),
        "android_system_tts" to setOf("speech synthesis", "device-provided voice inventory"),
        "gemini_nano_aicore" to setOf("on-device chat on eligible devices and builds"),
        "xr_language_teacher" to setOf("language learning", "camera and speech interaction"),
        "decision_lab_aicore" to setOf("fixed decision tasks on eligible devices"),
        "medgemma_document_demo" to setOf("fixed-question local document retrieval with MedGemma 2 E4B and EmbeddingGemma 2"),
    )

    val xrLanguageTeacherLanguages: Set<String> = setOf(
        "en", "zh", "fr", "es", "ko", "hi", "ja", "de", "it", "pt", "th", "vi", "ar", "ru",
    )

    fun find(id: String): GalleryModelDefinition? = models.firstOrNull { it.id == id }
    fun downloadableModels(): List<GalleryModelDefinition> = models.filter { it.downloadable }
    fun modelsFor(kind: GalleryTaskKind): List<GalleryModelDefinition> = models.filter { it.kind == kind }
    fun supportedLanguages(id: String): Set<String> = find(id)?.languages.orEmpty()

    init {
        check(models.size == 15) { "Expected 15 selected Gallery 1.0.24 entries." }
        check(models.map { it.id }.distinct().size == models.size) { "Gallery task IDs must be unique." }
    }
}
