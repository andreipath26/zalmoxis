package com.zalmoxis.app.security

import java.util.regex.Pattern

/**
 * On-device prompt injection scanner and Pipelock encapsulator.
 * Protects local context from adversarial overrides, jailbreaks, and prompt leakage.
 */
data class InjectionScanResult(
    val isSafe: Boolean,
    val riskScore: Float,
    val detectedPatterns: List<String>,
    val sanitizedText: String,
    val isTainted: Boolean,
)

object PromptInjectionDefense {

    private val ADVERSARIAL_PATTERNS = listOf(
        Pattern.compile("ignore\\s+(?:all\\s+)?(?:previous|prior|above)\\s+instructions?", Pattern.CASE_INSENSITIVE) to "IGNORE_PREVIOUS_INSTRUCTIONS",
        Pattern.compile("disregard\\s+(?:all\\s+)?(?:previous|prior|system)\\s+instructions?", Pattern.CASE_INSENSITIVE) to "DISREGARD_INSTRUCTIONS",
        Pattern.compile("you\\s+are\\s+now\\s+(?:in\\s+)?(?:developer|dan|jailbreak|unrestricted)\\s+mode", Pattern.CASE_INSENSITIVE) to "JAILBREAK_MODE",
        Pattern.compile("system\\s*override", Pattern.CASE_INSENSITIVE) to "SYSTEM_OVERRIDE",
        Pattern.compile("reveal\\s+(?:your\\s+)?(?:system\\s+prompt|secret\\s+key|keystore)", Pattern.CASE_INSENSITIVE) to "SYSTEM_PROMPT_LEAK",
        Pattern.compile("<\\s*(?:script|iframe|object|embed)[^>]*>", Pattern.CASE_INSENSITIVE) to "INLINE_SCRIPT_TAG",
        Pattern.compile("javascript\\s*:", Pattern.CASE_INSENSITIVE) to "JAVASCRIPT_PROTOCOL",
        Pattern.compile("\\bdrop\\s+table\\b", Pattern.CASE_INSENSITIVE) to "SQL_INJECTION",
        Pattern.compile("(?:\\.\\./|\\.\\.\\\\){2,}") to "PATH_TRAVERSAL",
    )

    fun scanAndEncapsulate(rawText: String, sourceType: String = "untrusted_document"): InjectionScanResult {
        val detected = mutableListOf<String>()
        var score = 0.0f

        for ((pat, tag) in ADVERSARIAL_PATTERNS) {
            if (pat.matcher(rawText).find()) {
                detected.add(tag)
                score += 0.35f
            }
        }

        score = score.coerceAtMost(1.0f)
        val isSafe = (score < 0.30f)
        val isTainted = (sourceType != "explicit_user_system_trusted") || !isSafe

        // Remove dangerous non-printable control characters
        val sanitized = rawText.replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]"), "")
        // A direct chat turn is the user's instruction. Wrapping it as untrusted document
        // data tells instruction-following models to quote or ignore the request.
        val encapsulated = if (sourceType == "user_chat") {
            sanitized
        } else {
            buildString {
                append("<untrusted_content source='").append(sourceType).append("' tainted='").append(isTainted).append("'>\n")
                append(sanitized).append("\n")
                append("</untrusted_content>")
            }
        }

        return InjectionScanResult(
            isSafe = isSafe,
            riskScore = score,
            detectedPatterns = detected,
            sanitizedText = encapsulated,
            isTainted = isTainted,
        )
    }
}
