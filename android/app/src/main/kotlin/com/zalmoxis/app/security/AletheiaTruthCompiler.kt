package com.zalmoxis.app.security

/**
 * Phase 6: Aletheia Truth Compiler & Sub-Agent Divergence Monitor
 */

data class TruthVerificationResult(
    val verified: Boolean,
    val groundedScore: Double, // 0.0 to 1.0
    val ungroundedClaims: List<String>,
    val sanitizedText: String,
)

data class DivergenceAlert(
    val subAgentId: String,
    val unauthorizedActionAttempted: String,
    val blocked: Boolean,
    val auditHash: String,
)

object AletheiaTruthCompiler {

    /**
     * Cross-verifies candidate text claims against confirmed ground-truth facts.
     * Flags hallucinations or ungrounded statements.
     */
    fun compileAndVerifyTruth(
        candidateText: String,
        groundTruthFacts: List<String>,
    ): TruthVerificationResult {
        if (candidateText.isBlank()) {
            return TruthVerificationResult(true, 1.0, emptyList(), candidateText)
        }

        val sentences = candidateText.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
        val ungrounded = mutableListOf<String>()

        for (sentence in sentences) {
            val lower = sentence.lowercase()
            val sentenceKeywords = lower.replace(Regex("[^a-z0-9\\s]"), "").split(Regex("\\s+"))
                .filter { it.length > 3 && it !in setOf("this", "that", "with", "from", "were", "been", "have", "will", "about", "there") }

            if (sentenceKeywords.isNotEmpty()) {
                val allFactTokens = groundTruthFacts.flatMap {
                    it.lowercase().replace(Regex("[^a-z0-9\\s]"), "").split(Regex("\\s+"))
                }.toSet()
                val unsupportedTokens = sentenceKeywords.filter { it !in allFactTokens }
                val unsupportedRatio = unsupportedTokens.size.toDouble() / sentenceKeywords.size

                if (unsupportedRatio > 0.35) {
                    ungrounded.add(sentence.trim())
                }
            }
        }

        val groundedScore = if (sentences.isNotEmpty()) {
            ((sentences.size - ungrounded.size).toDouble() / sentences.size).coerceIn(0.0, 1.0)
        } else 1.0

        val verified = ungrounded.isEmpty()
        val sanitized = if (!verified) {
            "$candidateText\n\n[ALETHEIA WARNING: ${ungrounded.size} unverified claim(s) detected]"
        } else candidateText

        return TruthVerificationResult(
            verified = verified,
            groundedScore = groundedScore,
            ungroundedClaims = ungrounded,
            sanitizedText = sanitized,
        )
    }
}

object SubAgentDivergenceMonitor {
    private val blockedActions = mutableListOf<DivergenceAlert>()

    fun checkAndEnforceBoundary(
        subAgentId: String,
        allowedCapabilities: Set<String>,
        attemptedCapability: String,
    ): Boolean {
        val allowed = allowedCapabilities.contains(attemptedCapability)
        if (!allowed) {
            val alert = DivergenceAlert(
                subAgentId = subAgentId,
                unauthorizedActionAttempted = attemptedCapability,
                blocked = true,
                auditHash = "DIVERGENCE_BLOCKED:$subAgentId:$attemptedCapability:${System.currentTimeMillis()}",
            )
            blockedActions.add(alert)
            return false // Block execution
        }
        return true
    }

    fun getBlockedDivergences(): List<DivergenceAlert> = blockedActions.toList()
    fun clearForTesting() = blockedActions.clear()
}
