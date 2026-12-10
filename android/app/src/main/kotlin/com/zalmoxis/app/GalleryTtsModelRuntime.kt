package com.zalmoxis.app

import android.content.Context
import java.io.File
import java.util.Locale

/** Gallery 1.0.24 MediaPipe TTS profiles, resolved only for verified installed model files. */
internal data class GalleryTtsModel(
    val catalogId: String,
    val file: File,
    val voiceId: String,
    val displayName: String,
)

internal object GalleryTtsModelRuntime {
    private val preferredOrder = listOf("kokoro-82m", "pockettts-100m", "phonon-31m")

    fun installedFor(context: Context, locale: Locale): List<GalleryTtsModel> {
        val requested = Locale.forLanguageTag(locale.toLanguageTag()).toLanguageTag()
        val installed = runCatching { LocalModelCatalog.list(context) }.getOrDefault(emptyList())
        return preferredOrder.mapNotNull { id ->
            val entry = ModelCatalog.find(id) ?: return@mapNotNull null
            val exactLocale = entry.supportedLanguages.firstOrNull { it.equals(requested, ignoreCase = true) }
            val languageOnly = entry.supportedLanguages.firstOrNull {
                it.substringBefore('-').equals(locale.language, ignoreCase = true)
            }
            if (exactLocale == null && languageOnly == null) return@mapNotNull null
            val model = installed.firstOrNull { ModelProvisioningManager.isVerifiedInstall(entry, it) }
                ?: return@mapNotNull null
            val voiceId = voiceFor(id, exactLocale ?: languageOnly ?: requested)
            GalleryTtsModel(id, model.file, voiceId, entry.displayName)
        }
    }

    private fun voiceFor(modelId: String, localeTag: String): String = when (modelId) {
        "kokoro-82m" -> KokoroVoices.resolve(Locale.forLanguageTag(localeTag), null)
        "pockettts-100m" -> when (localeTag.substringBefore('-').lowercase(Locale.ROOT)) {
            "fr" -> "estelle"
            "de" -> "juergen"
            "es" -> "lola"
            "it" -> "giovanni"
            "pt" -> "rafael"
            "nl" -> "daan"
            else -> "alba"
        }
        "phonon-31m" -> "freya"
        else -> error("Unknown Gallery speech model: $modelId")
    }
}
