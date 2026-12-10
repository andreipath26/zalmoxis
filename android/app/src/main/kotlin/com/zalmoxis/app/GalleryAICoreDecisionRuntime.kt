package com.zalmoxis.app

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.decision.DecisionMaking
import com.google.mlkit.genai.decision.choiceQuestion
import com.google.mlkit.genai.decision.decisionRequest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/** Optional system-managed Gemini Nano structured-choice runtime through Android AICore. */
internal object GalleryAICoreDecisionRuntime {
    suspend fun evaluate(state: String, question: String, labels: List<String>): String =
        withContext(Dispatchers.IO) {
            require(state.isNotBlank()) { "Add text to evaluate." }
            require(question.isNotBlank()) { "Enter a decision question." }
            require(labels.size in 2..8) { "Decision Lab requires 2 to 8 distinct choices." }
            val client = DecisionMaking.getClient()
            try {
                when (client.checkStatus()) {
                    FeatureStatus.AVAILABLE -> Unit
                    FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> {
                        val terminal = client.download().firstOrNull { event ->
                            event is DownloadStatus.DownloadCompleted || event is DownloadStatus.DownloadFailed
                        }
                        when (terminal) {
                            is DownloadStatus.DownloadCompleted -> Unit
                            is DownloadStatus.DownloadFailed -> throw terminal.e
                            else -> error("AICore decision model preparation did not complete.")
                        }
                    }
                    else -> error("Gemini Nano Decisions through AICore is unavailable on this device/build.")
                }
                client.warmup()
                val response = client.decide(
                    decisionRequest(state = state.take(MAX_STATE_CHARS)) {
                        choiceQuestion("decision", question.take(MAX_QUESTION_CHARS)) {
                            labels.forEach { label -> option(label.take(MAX_LABEL_CHARS)) }
                        }
                    },
                )
                val result = response.choiceResult("decision")
                    ?: error("AICore returned no choice result.")
                buildString {
                    append("Selected: ").append(result.selectedLabel)
                    append("\\nConfidence: ").append("%.3f".format(java.util.Locale.ROOT, result.confidence))
                    append("\\nProbabilities:")
                    result.probabilities.toList().sortedByDescending { it.second }.forEach { (label, score) ->
                        append("\\n• ").append(label).append(": ")
                            .append("%.3f".format(java.util.Locale.ROOT, score))
                    }
                }
            } finally {
                client.close()
            }
        }

    private const val MAX_STATE_CHARS = 4_000
    private const val MAX_QUESTION_CHARS = 500
    private const val MAX_LABEL_CHARS = 120
}
