package com.zalmoxis.app.expansion

import java.util.Locale
import kotlin.math.sqrt

/**
 * 50-Point Expansion — Batch 2 (#11–#20): Memory, Knowledge & Retrieval.
 */

// #11: On-device vector index + Reciprocal Rank Fusion (RRF) with FTS5
data class VectorSearchResult(val id: String, val score: Double)

class OnDeviceVectorIndex {
    private val vectors = linkedMapOf<String, FloatArray>()

    fun upsert(id: String, embedding: FloatArray) {
        vectors[id] = embedding
    }

    fun delete(id: String) {
        vectors.remove(id)
    }

    fun search(queryEmbedding: FloatArray, topK: Int = 5): List<VectorSearchResult> =
        vectors.entries
            .map { (id, vec) -> VectorSearchResult(id, cosineSimilarity(queryEmbedding, vec)) }
            .sortedByDescending { it.score }
            .take(topK)

    fun fuseRrf(lexicalRankedIds: List<String>, vectorRankedIds: List<String>, k: Int = 60): List<VectorSearchResult> {
        val scores = linkedMapOf<String, Double>()
        lexicalRankedIds.forEachIndexed { idx, id ->
            scores[id] = (scores[id] ?: 0.0) + 1.0 / (k + idx + 1)
        }
        vectorRankedIds.forEachIndexed { idx, id ->
            scores[id] = (scores[id] ?: 0.0) + 1.0 / (k + idx + 1)
        }
        return scores.entries.map { VectorSearchResult(it.key, it.value) }.sortedByDescending { it.score }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Double {
        if (a.isEmpty() || a.size != b.size) return 0.0
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom == 0.0) 0.0 else dot / denom
    }
}

// #12: OCR & Vision structured field extractor
data class OcrExtractionResult(
    val documentType: String,
    val rawText: String,
    val extractedFields: Map<String, String>,
)

object OcrVisionIngestionPipeline {
    private val amountRegex = Regex("""\$\s?\d+(?:\.\d{2})?""")
    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val dateRegex = Regex("""\b\d{4}-\d{2}-\d{2}\b""")

    fun extractStructured(rawOcrText: String): OcrExtractionResult {
        val fields = linkedMapOf<String, String>()
        amountRegex.find(rawOcrText)?.let { fields["total_amount"] = it.value.replace(" ", "") }
        emailRegex.find(rawOcrText)?.let { fields["email"] = it.value }
        dateRegex.find(rawOcrText)?.let { fields["date"] = it.value }
        val docType = when {
            fields.containsKey("total_amount") -> "receipt"
            fields.containsKey("email") -> "business_card"
            else -> "whiteboard_or_note"
        }
        return OcrExtractionResult(docType, rawOcrText.trim(), fields)
    }
}

// #13: Bi-directional Obsidian / Logseq Markdown vault parser & writer
data class MarkdownNote(
    val title: String,
    val frontmatter: Map<String, String>,
    val wikiLinks: List<String>,
    val body: String,
)

object ObsidianVaultSyncEngine {
    private val wikiLinkRegex = Regex("""\[\[([^\]|#]+)(?:#[^\]|]+)?(?:\|[^\]]+)?\]\]""")

    fun parse(title: String, markdown: String): MarkdownNote {
        val fm = linkedMapOf<String, String>()
        var body = markdown
        if (markdown.startsWith("---\n")) {
            val end = markdown.indexOf("\n---\n", startIndex = 4)
            if (end > 4) {
                val fmBlock = markdown.substring(4, end)
                fmBlock.lines().forEach { line ->
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        fm[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
                    }
                }
                body = markdown.substring(end + 5)
            }
        }
        val links = wikiLinkRegex.findAll(body).map { it.groupValues[1].trim() }.distinct().toList()
        return MarkdownNote(title, fm, links, body)
    }

    fun render(note: MarkdownNote): String = buildString {
        if (note.frontmatter.isNotEmpty()) {
            append("---\n")
            note.frontmatter.forEach { (k, v) -> append("$k: $v\n") }
            append("---\n")
        }
        append(note.body)
    }
}

// #14: Memory Inspector & Hard Purge ("Why do you know this?")
data class MemoryProvenanceView(
    val factId: String,
    val statement: String,
    val sourceRef: String,
    val confidence: Double,
    val excerpt: String,
)

object MemoryInspectorEngine {
    fun explain(factId: String, statement: String, sourceRef: String?, confidence: Double, excerpt: String?): MemoryProvenanceView =
        MemoryProvenanceView(
            factId = factId,
            statement = statement,
            sourceRef = sourceRef ?: "Direct user conversation",
            confidence = confidence.coerceIn(0.0, 1.0),
            excerpt = excerpt ?: statement,
        )
}

// #15: Contradiction & staleness resolver
data class FactRecord(val id: String, val subject: String, val predicate: String, val value: String, val updatedAtMs: Long)
data class FactConflict(val subject: String, val predicate: String, val older: FactRecord, val newer: FactRecord)

object ContradictionResolver {
    fun findConflicts(facts: List<FactRecord>): List<FactConflict> {
        val grouped = facts.groupBy { "${it.subject.lowercase(Locale.US)}::${it.predicate.lowercase(Locale.US)}" }
        val conflicts = mutableListOf<FactConflict>()
        for ((_, group) in grouped) {
            val distinctValues = group.map { it.value.trim().lowercase(Locale.US) }.distinct()
            if (distinctValues.size > 1) {
                val sorted = group.sortedBy { it.updatedAtMs }
                conflicts.add(FactConflict(sorted.first().subject, sorted.first().predicate, sorted.first(), sorted.last()))
            }
        }
        return conflicts
    }
}

// #16: Periodic nightly memory compaction
object NightlyMemoryCompactor {
    fun compactEpisodicMessages(messages: List<String>, maxSummaryLines: Int = 5): List<String> =
        messages.map { it.trim() }
            .filter { it.length >= 12 }
            .distinctBy { it.lowercase(Locale.US) }
            .take(maxSummaryLines)
}

// #17: Cross-chat Ephemeral / Incognito room guard
class EphemeralIncognitoSession(var isIncognito: Boolean = false) {
    fun shouldPersistTurn(): Boolean = !isIncognito
    fun shouldReadPersonalMemory(): Boolean = !isIncognito
}

// #18: Entity timeline builder
data class TimelineEvent(val timestampMs: Long, val kind: String, val summary: String)

object EntityTimelineBuilder {
    fun buildForEntity(entityName: String, events: List<TimelineEvent>): List<TimelineEvent> =
        events.filter { it.summary.contains(entityName, ignoreCase = true) }
            .sortedByDescending { it.timestampMs }
}

// #19: Audio diarization & local Whisper transcript segmenter
data class DiarizedSegment(val speaker: String, val startSec: Int, val endSec: Int, val text: String)

object AudioDiarizationPipeline {
    private val lineRegex = Regex("""^\[(\d+):(\d+)\]\s+([^:]+):\s*(.+)$""")

    fun parseDiarizedTranscript(raw: String): List<DiarizedSegment> =
        raw.lines().mapNotNull { line ->
            val m = lineRegex.find(line.trim()) ?: return@mapNotNull null
            val sec = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
            DiarizedSegment(
                speaker = m.groupValues[3].trim(),
                startSec = sec,
                endSec = sec + 10,
                text = m.groupValues[4].trim(),
            )
        }
}

// #20: Inline citation chip formatter
data class CitationChip(val index: Int, val label: String, val targetRef: String)

object CitationFormatter {
    fun formatAnswerWithCitations(answer: String, sources: List<Pair<String, String>>): Pair<String, List<CitationChip>> {
        if (sources.isEmpty()) return answer to emptyList()
        val chips = sources.mapIndexed { idx, (label, ref) -> CitationChip(idx + 1, label, ref) }
        val suffix = chips.joinToString(" ") { "[${it.index}]" }
        return "$answer $suffix".trim() to chips
    }
}
