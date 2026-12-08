package com.zalmoxis.app.air

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Air-Adapted Cognitive, Symbolic & Storage Engine (#6–#9, #11–#17, #19, #20, #25, #26).
 */

// #6: Content-Addressed Revision Store & Rollback
class ContentAddressedRevisionStore {
    private val objects = linkedMapOf<String, String>()
    private val headByKey = linkedMapOf<String, MutableList<String>>()

    fun put(logicalKey: String, content: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        objects[hash] = content
        headByKey.getOrPut(logicalKey) { mutableListOf() }.add(hash)
        return hash
    }

    fun get(logicalKey: String): String? = headByKey[logicalKey]?.lastOrNull()?.let { objects[it] }

    fun rollback(logicalKey: String): String? {
        val history = headByKey[logicalKey] ?: return null
        if (history.size <= 1) return history.lastOrNull()?.let { objects[it] }
        history.removeAt(history.lastIndex)
        return objects[history.last()]
    }
}

// #7: Compact Random-Access GZIP Cold Block Store
object CompressedColdBlockStore {
    fun compactPut(text: String): ByteArray {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        return baos.toByteArray()
    }

    fun compactGet(compressed: ByteArray): String =
        GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes().toString(Charsets.UTF_8) }
}

// #8: Causal Chain Explainer & Finite Bayesian Update
object CausalAndBayesianEngine {
    fun explainCausal(start: String, target: String, reviewedEdges: List<Pair<String, String>>): List<String>? {
        val adj = reviewedEdges.groupBy({ it.first }, { it.second })
        val queue = ArrayDeque<List<String>>().apply { add(listOf(start)) }
        val visited = mutableSetOf(start)
        while (queue.isNotEmpty()) {
            val path = queue.removeFirst()
            val cur = path.last()
            if (cur == target) return path
            for (next in adj[cur].orEmpty()) {
                if (visited.add(next)) queue.add(path + next)
            }
        }
        return null
    }

    fun bayesianPosterior(prior: Double, likelihoodGivenTrue: Double, likelihoodGivenFalse: Double): Double {
        val pTrue = prior.coerceIn(0.0, 1.0)
        val num = pTrue * likelihoodGivenTrue
        val denom = num + (1.0 - pTrue) * likelihoodGivenFalse
        return if (denom == 0.0) 0.0 else num / denom
    }
}

// #9: Typed Dataflow Composition
sealed class DataflowValue {
    data class TextVal(val value: String) : DataflowValue()
    data class NumberVal(val value: Double) : DataflowValue()
    data class ListVal(val items: List<String>) : DataflowValue()
}

// #11: Spreading-Activation Associative Retrieval
object SpreadingActivationIndex {
    fun spread(seedNode: String, edges: List<Pair<String, String>>, decay: Double = 0.6, hops: Int = 2): Map<String, Double> {
        val scores = linkedMapOf(seedNode to 1.0)
        var frontier = mapOf(seedNode to 1.0)
        repeat(hops) {
            val nextFrontier = linkedMapOf<String, Double>()
            for ((node, act) in frontier) {
                for ((a, b) in edges) {
                    val neighbor = when {
                        a == node -> b
                        b == node -> a
                        else -> null
                    } ?: continue
                    val propagated = act * decay
                    if (propagated > (scores[neighbor] ?: 0.0)) {
                        scores[neighbor] = propagated
                        nextFrontier[neighbor] = propagated
                    }
                }
            }
            frontier = nextFrontier
        }
        return scores
    }
}

// #12: Symbolic Deduction Engine
data class SymbolicRule(val premise: String, val conclusion: String)

object SymbolicDeductionEngine {
    fun deduce(initialFacts: Set<String>, rules: List<SymbolicRule>): Set<String> {
        val known = initialFacts.toMutableSet()
        var changed = true
        while (changed) {
            changed = false
            for (r in rules) {
                if (known.contains(r.premise) && known.add(r.conclusion)) {
                    changed = true
                }
            }
        }
        return known
    }
}

// #13: Adaptive Representation Selector
enum class SolverTier { FAST_PATH, FACTUAL_INDEX, SYMBOLIC_DEDUCTION, HDC_TERNARY, LOCAL_SLM, HYBRID_CLOUD }

object AdaptiveRepresentationSelector {
    fun select(hasFastPathHit: Boolean, hasFactualHit: Boolean, hasSymbolicMatch: Boolean, localSlmReady: Boolean): SolverTier = when {
        hasFastPathHit -> SolverTier.FAST_PATH
        hasFactualHit -> SolverTier.FACTUAL_INDEX
        hasSymbolicMatch -> SolverTier.SYMBOLIC_DEDUCTION
        localSlmReady -> SolverTier.LOCAL_SLM
        else -> SolverTier.HYBRID_CLOUD
    }
}

// #14: Time-Bounded Truth Claims (temporal-record / temporal-at)
data class TemporalClaim(val subject: String, val predicate: String, val value: String, val validFromMs: Long, val validToMs: Long?)

class TemporalTruthStore {
    private val claims = mutableListOf<TemporalClaim>()

    fun recordClaim(claim: TemporalClaim) {
        claims.add(claim)
    }

    fun queryAt(subject: String, predicate: String, atMs: Long): List<TemporalClaim> =
        claims.filter {
            it.subject.equals(subject, ignoreCase = true) &&
                it.predicate.equals(predicate, ignoreCase = true) &&
                atMs >= it.validFromMs &&
                (it.validToMs == null || atMs <= it.validToMs)
        }
}

// #15: Working-Memory Consolidation
object WorkingMemoryConsolidator {
    fun promoteRepeated(workingItems: List<String>, minOccurrences: Int = 2): List<String> =
        workingItems.groupingBy { it.trim().lowercase(Locale.US) }
            .eachCount()
            .filterValues { it >= minOccurrences }
            .keys
            .toList()
}

// #16: Quote-Provenance Curator
data class CuratedClaim(val claim: String, val sourceQuote: String?, val verified: Boolean)

object QuoteProvenanceCurator {
    fun curate(claim: String, sourceDocument: String, quote: String?): CuratedClaim {
        val exactMatch = !quote.isNullOrBlank() && sourceDocument.contains(quote)
        return CuratedClaim(claim, quote, verified = exactMatch)
    }
}

// #17: Active Gap Discovery & Elicitation
object GapDiscoveryAndElicitor {
    fun findMissingSlots(requiredSlots: Set<String>, providedSlots: Set<String>): List<String> =
        requiredSlots.filterNot { providedSlots.contains(it) }
}

// #19: Multi-Language Query Normalizer
object LocaleQueryNormalizer {
    fun normalize(query: String, languageCode: String): String =
        "[lang=${languageCode.lowercase(Locale.US)}] ${query.trim()}"
}

// #20: Deterministic Code-Repair primitives
object DeterministicCodeRepair {
    fun fixMissingPythonColon(line: String): String {
        val t = line.trimEnd()
        return if ((t.startsWith("def ") || t.startsWith("if ") || t.startsWith("for ")) && !t.endsWith(":")) "$t:" else line
    }
}

// #25: Explicit Verification Boundary
sealed class EpistemicRecord {
    data class UntrustedModelOutput(val rawText: String) : EpistemicRecord()
    data class VerifiedKnowledgeRecord(val fact: String, val reviewerId: String) : EpistemicRecord()
}

// #26: Multi-Index Factual Store
class MultiIndexFactualStore {
    private val exactFacts = linkedMapOf<Pair<String, String>, String>()

    fun putFact(entity: String, relation: String, value: String) {
        exactFacts[entity.lowercase(Locale.US) to relation.lowercase(Locale.US)] = value
    }

    fun getFact(entity: String, relation: String): String? =
        exactFacts[entity.lowercase(Locale.US) to relation.lowercase(Locale.US)]
}
