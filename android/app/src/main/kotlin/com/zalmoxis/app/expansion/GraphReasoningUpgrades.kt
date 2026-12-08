package com.zalmoxis.app.expansion

import java.util.Locale
import kotlin.math.exp

/**
 * 60-Point Mega Expansion — Section 2 (#13–#24): Graph, Retrieval & Reasoning Upgrades.
 */

// #13: Read-only Natural-Language-to-SQLite guard
object SafeReadOnlySqlGuard {
    private val forbidden = listOf("INSERT", "UPDATE", "DELETE", "DROP", "ALTER", "ATTACH", "PRAGMA", "REPLACE", ";")

    fun isSafeSelectOnly(sql: String): Boolean {
        val trimmed = sql.trim()
        if (!trimmed.uppercase(Locale.US).startsWith("SELECT ")) return false
        val upper = trimmed.uppercase(Locale.US)
        return forbidden.none { upper.contains(it) }
    }
}

// #14: Entity centrality scorer (degree-based)
object EntityCentralityScorer {
    fun rankEntities(edges: List<Pair<String, String>>): List<Pair<String, Int>> {
        val counts = linkedMapOf<String, Int>()
        for ((a, b) in edges) {
            counts[a] = (counts[a] ?: 0) + 1
            counts[b] = (counts[b] ?: 0) + 1
        }
        return counts.entries.map { it.key to it.value }.sortedByDescending { it.second }
    }
}

// #15: Temporal "What Changed Since X?" diff
data class TemporalGraphDiff(val addedFacts: List<String>, val removedFacts: List<String>)

object TemporalGraphDiffEngine {
    fun diff(beforeFacts: Set<String>, afterFacts: Set<String>): TemporalGraphDiff =
        TemporalGraphDiff(
            addedFacts = afterFacts.filterNot { beforeFacts.contains(it) },
            removedFacts = beforeFacts.filterNot { afterFacts.contains(it) },
        )
}

// #16: Workspace acronym & glossary auto-builder
object WorkspaceAcronymBuilder {
    private val defRegex = Regex("""\b([A-Z]{2,6})\s*\(([^)]+)\)""")

    fun extractGlossary(text: String): Map<String, String> =
        defRegex.findAll(text).associate { it.groupValues[1] to it.groupValues[2].trim() }
}

// #17: Cross-lingual query normalizer tagger
object CrossLingualQueryHelper {
    fun detectScriptHint(text: String): String = when {
        text.any { it in 'ă'..'ț' || it in 'Ă'..'Ț' } -> "ro"
        text.any { it in 'ä'..'ü' || it == 'ß' } -> "de"
        else -> "en"
    }
}

// #18: Temporal decay relevance weighter
object TemporalDecayScorer {
    fun weight(baseScore: Double, ageDays: Double, halfLifeDays: Double = 30.0): Double =
        baseScore * exp(-0.693147 * ageDays.coerceAtLeast(0.0) / halfLifeDays.coerceAtLeast(1.0))
}

// #19: Active-learning "Ask Me 1 Question" clarifier
object ActiveLearningClarifier {
    fun needsClarification(confidence: Double, ambiguityReason: String?): String? =
        if (confidence < 0.65 && !ambiguityReason.isNullOrBlank()) "Quick check: $ambiguityReason" else null
}

// #20: Citation confidence heatmap
data class SentenceConfidence(val sentence: String, val grounded: Boolean, val score: Double)

object CitationConfidenceHeatmap {
    fun scoreSentences(answer: String, sourceCorpus: String): List<SentenceConfidence> =
        answer.split('.').map { it.trim() }.filter { it.isNotEmpty() }.map { s ->
            val words = s.lowercase(Locale.US).split(Regex("\\W+")).filter { it.length >= 4 }.toSet()
            val hits = words.count { sourceCorpus.contains(it, ignoreCase = true) }
            val score = if (words.isEmpty()) 0.0 else hits.toDouble() / words.size
            SentenceConfidence(s, score >= 0.4, score)
        }
}

// #21: 2-hop Graph Path Explainer
object GraphPathExplainer {
    fun findTwoHopPath(start: String, target: String, edges: List<Pair<String, String>>): List<String>? {
        val adj = edges.groupBy({ it.first }, { it.second })
        for (mid in adj[start].orEmpty()) {
            if (mid == target) return listOf(start, target)
            if (adj[mid].orEmpty().contains(target)) return listOf(start, mid, target)
        }
        return null
    }
}

// #22: Automated Project Executive Brief builder
data class ProjectExecutiveBrief(val projectName: String, val summaryBullets: List<String>, val openTaskCount: Int)

object ProjectExecutiveBriefBuilder {
    fun build(projectName: String, recentNotes: List<String>, openTaskCount: Int): ProjectExecutiveBrief =
        ProjectExecutiveBrief(projectName, recentNotes.take(5), openTaskCount)
}

// #23: Bookmark deduplicator & URL canonicalizer
object BookmarkDeduplicator {
    fun deduplicateUrls(urls: List<String>): List<String> =
        urls.map { it.trim().trimEnd('/') }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.US) }
}

// #24: Synthetic Q&A Self-Test generator from highlights
data class StudyQuizCard(val question: String, val answer: String)

object SyntheticQuizGenerator {
    fun fromFacts(facts: List<Pair<String, String>>): List<StudyQuizCard> =
        facts.map { (topic, detail) -> StudyQuizCard("What is key about $topic?", detail) }
}
