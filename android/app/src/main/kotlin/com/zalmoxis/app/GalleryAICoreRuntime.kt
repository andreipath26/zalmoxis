package com.zalmoxis.app

import android.content.Context
import android.os.Build
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ModelPreference
import com.google.mlkit.genai.prompt.ModelReleaseStage
import com.google.mlkit.genai.prompt.content
import com.google.mlkit.genai.prompt.generationConfig
import com.google.mlkit.genai.prompt.modelConfig
import kotlinx.coroutines.flow.firstOrNull

/**
 * Optional Gallery-style Gemini Nano/AICore prompt runtime.
 * Availability is reported by ML Kit/AICore at run time; API level alone does not imply access.
 */
internal class GalleryAICoreRuntime private constructor(
    private val model: GenerativeModel,
) : AutoCloseable {
    suspend fun prepare(onProgress: (String) -> Unit = {}) {
        when (val current = model.checkStatus()) {
            FeatureStatus.AVAILABLE -> Unit
            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> {
                val finalStatus = model.download().firstOrNull { event ->
                    when (event) {
                        is DownloadStatus.DownloadStarted -> onProgress("AICore download started.")
                        is DownloadStatus.DownloadProgress ->
                            onProgress("Preparing on-device model (${event.totalBytesDownloaded} bytes).")
                        else -> Unit
                    }
                    event is DownloadStatus.DownloadFailed || event is DownloadStatus.DownloadCompleted
                }
                when (finalStatus) {
                    is DownloadStatus.DownloadCompleted -> Unit
                    is DownloadStatus.DownloadFailed -> error(finalStatus.e.message ?: "AICore model download failed.")
                    else -> error("AICore model preparation ended before completion.")
                }
            }
            FeatureStatus.UNAVAILABLE -> error(
                "Gemini Nano through AICore is unavailable to this app on this device/build.",
            )
            else -> error("AICore returned unsupported feature state: $current")
        }
        model.warmup()
    }

    suspend fun generate(prompt: String): String {
        val bounded = prompt.trim().take(MAX_PROMPT_CHARS)
        require(bounded.isNotEmpty()) { "Enter a prompt first." }
        val request = GenerateContentRequest.builder(content { text(bounded) }).build()
        return model.generateContent(request).candidates.firstOrNull()?.text.orEmpty()
            .take(MAX_RESPONSE_CHARS)
    }

    override fun close() = model.close()

    companion object {
        const val MAX_PROMPT_CHARS = 8_000
        const val MAX_RESPONSE_CHARS = 32_000

        fun open(context: Context): GalleryAICoreRuntime {
            require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                "Gemini Nano through AICore requires Android 13 or newer."
            }
            val model = Generation.getClient(generationConfig {
                modelConfig = modelConfig {
                    releaseStage = ModelReleaseStage.STABLE
                    preference = ModelPreference.FAST
                }
            })
            return GalleryAICoreRuntime(model)
        }
    }
}
