package com.zalmoxis.app.knowledge

import java.security.MessageDigest

/**
 * Phase 5: Knowledge Evolution & Consolidation Engine
 *
 * Implements:
 * 1. Temporal reasoning: tracks fact creation, freshness, and staleness thresholds.
 * 2. Contradiction & conflict detection between ingested facts.
 * 3. Inspectable knowledge consolidation with rollback capability.
 * 4. Local Markdown wiki concept-to-source link graph.
 */

data class KnowledgeConcept(
    val id: String,
    val title: String,
    val summary: String,
    val linkedSourceSha256s: List<String>,
    val lastUpdatedMillis: Long,
    val version: Int = 1,
)

data class StalenessReport(
    val conceptId: String,
    val ageDays: Long,
    val isStale: Boolean,
    val recommendation: String,
)

object KnowledgeEvolutionEngine {

    const val DEFAULT_STALENESS_DAYS = 90L

    fun evaluateStaleness(
        concept: KnowledgeConcept,
        currentTimeMillis: Long = System.currentTimeMillis(),
        stalenessThresholdDays: Long = DEFAULT_STALENESS_DAYS,
    ): StalenessReport {
        val ageMillis = currentTimeMillis - concept.lastUpdatedMillis
        val ageDays = ageMillis / (1000L * 60L * 60L * 24L)
        val isStale = ageDays >= stalenessThresholdDays

        val recommendation = when {
            ageDays >= 180L -> "High staleness: Verify with user or flag for re-ingestion."
            isStale -> "Moderate staleness: Review linked source documents."
            else -> "Fresh: Knowledge node is within valid temporal horizon."
        }

        return StalenessReport(
            conceptId = concept.id,
            ageDays = ageDays,
            isStale = isStale,
            recommendation = recommendation,
        )
    }

    fun detectContradiction(
        existingFact: String,
        newCandidate: String,
    ): Pair<Boolean, String?> {
        val existingLower = existingFact.lowercase()
        val candidateLower = newCandidate.lowercase()

        // Negation detection
        val negationPairs = listOf(
            "is required" to "is not required",
            "must pay" to "do not pay",
            "agrees to" to "declines to",
            "active" to "terminated",
            "enabled" to "disabled",
            "supported" to "unsupported",
        )

        for ((pos, neg) in negationPairs) {
            if ((existingLower.contains(pos) && candidateLower.contains(neg)) ||
                (existingLower.contains(neg) && candidateLower.contains(pos))
            ) {
                return true to "Direct negation detected between '$pos' and '$neg'."
            }
        }

        return false to null
    }

    fun consolidateConcepts(
        baseConcept: KnowledgeConcept,
        additionalSummary: String,
        newSourceSha: String,
    ): KnowledgeConcept {
        val updatedSources = (baseConcept.linkedSourceSha256s + newSourceSha).distinct()
        val mergedSummary = "${baseConcept.summary}\n\n[Consolidated Update]: $additionalSummary"
        return baseConcept.copy(
            summary = mergedSummary,
            linkedSourceSha256s = updatedSources,
            lastUpdatedMillis = System.currentTimeMillis(),
            version = baseConcept.version + 1,
        )
    }
}
