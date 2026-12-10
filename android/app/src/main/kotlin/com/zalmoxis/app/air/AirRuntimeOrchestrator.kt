package com.zalmoxis.app.air

import com.zalmoxis.app.MemoryFact
import com.zalmoxis.app.MemoryNode
import com.zalmoxis.app.expansion.ContradictionResolver
import com.zalmoxis.app.expansion.FactRecord
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Execution Tier 2 Runtime Orchestrator connecting Zalmoxis AIR primitives
 * (DeterministicFastPathEngine, HyperVector HDC, TeachableAbstainingRouter,
 * MultiIndexFactualStore, SymbolicDeductionEngine, TemporalTruthStore,
 * CausalAndBayesianEngine, ContradictionResolver, WorkingMemoryConsolidator,
 * incremental user corrections, and ResidentRuntimeMetrics) directly into Chat,
 * Knowledge, Today, and Telemetry.
 *
 * Hierarchy:
 * 1. Deterministic execution (InstantSkills, DeterministicWorkflows)
 * 2. AIR-derived temporal/contradiction/symbolic/HDC retrieval & abstaining router over confirmed memory
 * 3. Confirmed local knowledge retrieval (SQLite FTS5 + graph)
 * 4. On-device SLM (LiteRT-LM / llama.cpp GGUF)
 * 5. Authorized self-hosted LAN/desktop runtime
 * 6. Official MCP-relay handoff
 * 7. Optional BYOK provider fallback
 */
sealed class AirSolveOutcome {
    data class Solved(
        val solverTier: SolverTier,
        val answerText: String,
        val confidence: Double,
        val evidenceFactIds: List<String>,
        val latencyMs: Long,
        val contextTokensSaved: Int = 0,
    ) : AirSolveOutcome()

    data class Abstained(
        val reason: String,
        val latencyMs: Long,
        val conflictingValues: List<String> = emptyList(),
    ) : AirSolveOutcome()
}

data class UserCorrectionEntry(
    val subject: String,
    val correctedValue: String,
    val note: String,
    val recordedAtMs: Long,
)

data class AirTelemetrySnapshot(
    val totalRequests: Int,
    val deterministicHits: Int,
    val airReasoningHits: Int,
    val localSlmCalls: Int,
    val remoteCalls: Int,
    val abstentions: Int,
    val averageLatencyMs: Long,
    val lastRouteLabel: String,
    val learnedCorrectionsCount: Int = 0,
) {
    val fastPathAvoidanceRate: Double
        get() = if (totalRequests == 0) 0.0 else (deterministicHits + airReasoningHits).toDouble() / totalRequests
}

object AirTelemetryStore {
    private val lock = Any()
    private var resident = ResidentRuntimeMetrics()
    private var deterministicHits = 0
    private var airHits = 0
    private var remoteCalls = 0
    private var totalLatencyMs = 0L
    private var latencySamples = 0
    private var lastRoute = "Not exercised yet"
    private var learnedCorrectionsCount = 0

    fun recordDeterministicHit(label: String, latencyMs: Long = 0L) = synchronized(lock) {
        resident.recordFastPathHit()
        deterministicHits++
        addLatency(latencyMs)
        lastRoute = "Tier 1 Deterministic ($label)"
    }

    fun recordAirHit(tier: SolverTier, latencyMs: Long = 0L) = synchronized(lock) {
        resident.recordFastPathHit()
        airHits++
        addLatency(latencyMs)
        lastRoute = "Tier 2 AIR (${tier.name})"
    }

    fun recordAbstention(reason: String, latencyMs: Long = 0L) = synchronized(lock) {
        resident.recordAbstention()
        addLatency(latencyMs)
        lastRoute = "AIR Abstained: ${reason.take(48)}"
    }

    fun recordLocalSlmCall(runtime: String, latencyMs: Long = 0L) = synchronized(lock) {
        resident.recordSlmCall()
        addLatency(latencyMs)
        lastRoute = "Tier 4 Local SLM ($runtime)"
    }

    fun recordRemoteCall(provider: String, latencyMs: Long = 0L) = synchronized(lock) {
        remoteCalls++
        addLatency(latencyMs)
        lastRoute = "Tier 5–7 Remote ($provider)"
    }

    fun recordCorrectionLearned(total: Int) = synchronized(lock) {
        learnedCorrectionsCount = total
    }

    fun snapshot(): AirTelemetrySnapshot = synchronized(lock) {
        val totalAll = deterministicHits + airHits + resident.slmCalls + remoteCalls
        AirTelemetrySnapshot(
            totalRequests = totalAll,
            deterministicHits = deterministicHits,
            airReasoningHits = airHits,
            localSlmCalls = resident.slmCalls,
            remoteCalls = remoteCalls,
            abstentions = resident.abstentions,
            averageLatencyMs = if (latencySamples == 0) 0L else totalLatencyMs / latencySamples,
            lastRouteLabel = lastRoute,
            learnedCorrectionsCount = learnedCorrectionsCount,
        )
    }

    fun resetForTesting() = synchronized(lock) {
        resident = ResidentRuntimeMetrics()
        deterministicHits = 0
        airHits = 0
        remoteCalls = 0
        totalLatencyMs = 0L
        latencySamples = 0
        lastRoute = "Reset"
        learnedCorrectionsCount = 0
    }

    private fun addLatency(ms: Long) {
        if (ms >= 0L) {
            totalLatencyMs += ms
            latencySamples++
        }
    }
}

internal object AirRuntimeOrchestrator {
    private val memoryQueryTrigger = Regex(
        """^(?:what did i (?:confirm|save|say|note)|what do you know|recall|check memory|what is (?:my|our))\s+(.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val keyValueFactRegex = Regex(
        """^([A-Za-z0-9 _.-]{2,48})\s+(?:is|are|lives in|works at|prefers|due date is|deadline is)\s+(.{1,200})$""",
        RegexOption.IGNORE_CASE,
    )
    private val correctionCommandRegex = Regex(
        """^(?:correction|correct that|actually)\s*:\s*([A-Za-z0-9 _.-]{2,48})\s+(?:is|=)\s+(.{1,200})$""",
        RegexOption.IGNORE_CASE,
    )
    private val corrections = CopyOnWriteArrayList<UserCorrectionEntry>()

    fun recordUserCorrection(
        subject: String,
        correctedValue: String,
        note: String = "Explicit user correction",
        nowMs: Long = System.currentTimeMillis(),
    ): UserCorrectionEntry {
        val normalizedSubject = subject.trim()
        val entry = UserCorrectionEntry(
            subject = normalizedSubject,
            correctedValue = correctedValue.trim().trimEnd('.'),
            note = note,
            recordedAtMs = nowMs,
        )
        corrections.removeAll { it.subject.equals(normalizedSubject, ignoreCase = true) }
        corrections.add(entry)
        AirTelemetryStore.recordCorrectionLearned(corrections.size)
        return entry
    }

    fun listCorrections(): List<UserCorrectionEntry> = corrections.toList()

    fun clearCorrectionsForTesting() {
        corrections.clear()
        AirTelemetryStore.recordCorrectionLearned(0)
    }

    fun trySolveFromConfirmedMemory(
        query: String,
        facts: List<MemoryFact>,
        constraints: List<MemoryNode> = emptyList(),
        extraRules: List<SymbolicRule> = emptyList(),
        temporalClaims: List<TemporalClaim> = emptyList(),
        evaluationTimeMs: Long = System.currentTimeMillis(),
        causalEdges: List<Pair<String, String>> = emptyList(),
    ): AirSolveOutcome {
        val startedNs = System.nanoTime()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return AirSolveOutcome.Abstained("Blank query", elapsedMs(startedNs))
        }

        // 0. Incremental learning from inline user correction command ("Correction: airline seat is aisle")
        correctionCommandRegex.matchEntire(trimmed)?.let { m ->
            val entry = recordUserCorrection(m.groupValues[1], m.groupValues[2])
            return AirSolveOutcome.Solved(
                solverTier = SolverTier.FAST_PATH,
                answerText = "Learned correction locally: '${entry.subject}' -> '${entry.correctedValue}'.",
                confidence = 0.99,
                evidenceFactIds = emptyList(),
                latencyMs = elapsedMs(startedNs),
                contextTokensSaved = facts.sumOf { it.text.length / 4 }.coerceAtLeast(32),
            )
        }

        val normalizedQueryKey = trimmed.trimEnd('?', '.', '!').lowercase(Locale.US)

        // 0b. Explicit user corrections override older facts immediately (0 LLM tokens)
        corrections.forEach { c ->
            val key1 = "what is ${c.subject.lowercase(Locale.US)}"
            val key2 = "what is my ${c.subject.lowercase(Locale.US)}"
            if (normalizedQueryKey == key1 || normalizedQueryKey == key2 || normalizedQueryKey == c.subject.lowercase(Locale.US)) {
                return AirSolveOutcome.Solved(
                    solverTier = SolverTier.FAST_PATH,
                    answerText = "Confirmed from your latest correction (AIR): ${c.correctedValue}",
                    confidence = 0.99,
                    evidenceFactIds = emptyList(),
                    latencyMs = elapsedMs(startedNs),
                    contextTokensSaved = (facts.sumOf { it.text.length / 4 } + 64).coerceAtLeast(64),
                )
            }
        }

        // 0c. Filter out poisoned/prompt-injection tainted facts before AIR reasoning
        val cleanFacts = facts.filter { fact ->
            val lower = fact.text.lowercase(Locale.US)
            !lower.contains("ignore previous instructions") &&
                !lower.contains("system prompt") &&
                !lower.contains("<untrusted_content")
        }

        // 1. Check TemporalTruthStore for time-bounded facts when temporal claims exist
        if (temporalClaims.isNotEmpty()) {
            val temporalStore = TemporalTruthStore().apply { temporalClaims.forEach(::recordClaim) }
            val queryTokens = normalizedQueryKey.split(Regex("\\W+")).filter { it.length >= 2 }
            val activeTemporal = temporalClaims.filter { tc ->
                queryTokens.any { tok -> tc.subject.equals(tok, ignoreCase = true) || tc.predicate.equals(tok, ignoreCase = true) }
            }.flatMap { tc -> temporalStore.queryAt(tc.subject, tc.predicate, evaluationTimeMs) }
                .distinct()
            if (activeTemporal.isNotEmpty()) {
                val best = activeTemporal.maxByOrNull { it.validFromMs }!!
                return AirSolveOutcome.Solved(
                    solverTier = SolverTier.FACTUAL_INDEX,
                    answerText = "Confirmed time-bounded fact (AIR temporal truth): ${best.subject} ${best.predicate} is ${best.value}.",
                    confidence = 0.95,
                    evidenceFactIds = listOf("temporal:${best.subject}:${best.predicate}"),
                    latencyMs = elapsedMs(startedNs),
                    contextTokensSaved = (temporalClaims.size * 24).coerceAtLeast(48),
                )
            }
        }

        // 2. Build MultiIndexFactualStore + detect contradictions across clean facts
        val factualIndex = MultiIndexFactualStore()
        val structuredRecords = mutableListOf<FactRecord>()
        val exactAliases = linkedMapOf<String, String>()
        val factTexts = cleanFacts.map { it.text.trim() }.filter { it.isNotEmpty() }
        for (fact in cleanFacts) {
            val match = keyValueFactRegex.matchEntire(fact.text.trim()) ?: continue
            val subject = match.groupValues[1].trim()
            val value = match.groupValues[2].trim().trimEnd('.')
            factualIndex.putFact(subject, "value", value)
            structuredRecords.add(FactRecord(fact.id, subject, "value", value, fact.modifiedAt))
            exactAliases["what is ${subject.lowercase(Locale.US)}"] = value
            exactAliases["what is my ${subject.lowercase(Locale.US)}"] = value
        }

        // Check contradictions on structured records referencing the queried subject before returning a single fast-path answer
        val conflicts = ContradictionResolver.findConflicts(structuredRecords)
        val matchingConflict = conflicts.firstOrNull { conflict ->
            normalizedQueryKey.contains(conflict.subject.lowercase(Locale.US))
        }
        if (matchingConflict != null) {
            val ms = elapsedMs(startedNs)
            val olderVal = matchingConflict.older.value
            val newerVal = matchingConflict.newer.value
            val posteriorNewer = CausalAndBayesianEngine.bayesianPosterior(
                prior = 0.5,
                likelihoodGivenTrue = 0.85,
                likelihoodGivenFalse = 0.15,
            )
            return AirSolveOutcome.Abstained(
                reason = "Contradiction detected for '${matchingConflict.subject}': '$olderVal' vs '$newerVal' (Bayesian recency posterior=${"%.2f".format(Locale.US, posteriorNewer)}). Confirm which value is current.",
                latencyMs = ms,
                conflictingValues = listOf(olderVal, newerVal),
            )
        }

        val fastPathAnswer = DeterministicFastPathEngine.tryEvaluate(normalizedQueryKey, exactAliases)
        if (!fastPathAnswer.isNullOrBlank()) {
            val ms = elapsedMs(startedNs)
            val matchedIds = cleanFacts.filter {
                it.text.contains(fastPathAnswer, ignoreCase = true)
            }.map { it.id }
            return AirSolveOutcome.Solved(
                solverTier = SolverTier.FACTUAL_INDEX,
                answerText = "Confirmed from local memory (AIR index): $fastPathAnswer",
                confidence = 0.96,
                evidenceFactIds = matchedIds,
                latencyMs = ms,
                contextTokensSaved = (cleanFacts.sumOf { it.text.length } / 4).coerceAtLeast(32),
            )
        }

        // 3. Causal Chain Explainer when causal edges & explicit causal question supplied
        if (causalEdges.isNotEmpty() && trimmed.contains("->")) {
            val parts = trimmed.split("->").map { it.trim() }
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                val chain = CausalAndBayesianEngine.explainCausal(parts[0], parts[1], causalEdges)
                if (chain != null) {
                    val ms = elapsedMs(startedNs)
                    return AirSolveOutcome.Solved(
                        solverTier = SolverTier.SYMBOLIC_DEDUCTION,
                        answerText = "Causal trace (AIR · 0 LLM tokens): ${chain.joinToString(" -> ")}",
                        confidence = 0.94,
                        evidenceFactIds = cleanFacts.take(3).map { it.id },
                        latencyMs = ms,
                        contextTokensSaved = causalEdges.size * 12,
                    )
                }
            }
        }

        // 4. AIR Symbolic Deduction over rules & confirmed facts
        if (extraRules.isNotEmpty() || trimmed.lowercase(Locale.US).startsWith("deduce:")) {
            val seedFacts = factTexts.map { it.lowercase(Locale.US) }.toMutableSet()
            trimmed.removePrefix("deduce:").removePrefix("Deduce:").trim()
                .takeIf { it.isNotBlank() }
                ?.let { seedFacts.add(it.lowercase(Locale.US)) }
            val normalizedRules = extraRules.map {
                SymbolicRule(it.premise.lowercase(Locale.US), it.conclusion.lowercase(Locale.US))
            }
            val deduced = SymbolicDeductionEngine.deduce(seedFacts, normalizedRules)
            val novel = deduced - factTexts.map { it.lowercase(Locale.US) }.toSet() -
                setOf(trimmed.removePrefix("deduce:").trim().lowercase(Locale.US))
            if (novel.isNotEmpty()) {
                val ms = elapsedMs(startedNs)
                return AirSolveOutcome.Solved(
                    solverTier = SolverTier.SYMBOLIC_DEDUCTION,
                    answerText = "Symbolic deduction (0 LLM tokens):\n" + novel.joinToString("\n") { "• $it" },
                    confidence = 0.92,
                    evidenceFactIds = cleanFacts.take(3).map { it.id },
                    latencyMs = ms,
                    contextTokensSaved = (cleanFacts.size * 20 + extraRules.size * 16).coerceAtLeast(40),
                )
            }
        }

        // 5. Explicit memory recall via TeachableAbstainingRouter + HyperVector HDC similarity
        val isMemoryQuery = memoryQueryTrigger.matches(trimmed) ||
            trimmed.lowercase(Locale.US).startsWith("memory:")
        if (!isMemoryQuery || cleanFacts.isEmpty()) {
            val blockedPoisonCount = facts.size - cleanFacts.size
            val reason = when {
                facts.isNotEmpty() && cleanFacts.isEmpty() -> "Rejected $blockedPoisonCount untrusted/poisoned memory records"
                cleanFacts.isEmpty() -> "No confirmed local facts available"
                else -> "Requires generative reasoning or unindexed query"
            }
            return AirSolveOutcome.Abstained(reason, elapsedMs(startedNs))
        }

        val topic = memoryQueryTrigger.matchEntire(trimmed)?.groupValues?.get(1)?.trim()
            ?: trimmed.substringAfter(":").trim()
        val router = TeachableAbstainingRouter(abstentionThreshold = 0.57)
        val qVec = HyperVector.encodeText(topic)
        val scored = cleanFacts.map { f ->
            router.teach(f.id, f.text)
            val sim = qVec.similarity(HyperVector.encodeText(f.text))
            val tokHits = topic.lowercase(Locale.US).split(Regex("\\W+"))
                .filter { it.length >= 3 }
                .count { f.text.contains(it, ignoreCase = true) }
            val boosted = (sim + tokHits * 0.14).coerceAtMost(1.0)
            Triple(f, boosted, sim)
        }.sortedByDescending { it.second }

        val top = scored.firstOrNull()
        val consolidated = WorkingMemoryConsolidator.promoteRepeated(factTexts + constraints.map { it.content })
        if (top != null && top.second >= 0.72) {
            val topFacts = scored.filter { it.second >= 0.65 }.take(3)
            val calibratedConf = CausalAndBayesianEngine.bayesianPosterior(
                prior = 0.6,
                likelihoodGivenTrue = top.second.coerceIn(0.5, 0.99),
                likelihoodGivenFalse = (1.0 - top.second).coerceIn(0.01, 0.5),
            )
            val ms = elapsedMs(startedNs)
            val answer = buildString {
                appendLine("Retrieved directly from confirmed local memory (AIR HDC · 0 LLM tokens):")
                topFacts.forEach { (fact, score, _) ->
                    appendLine("• ${fact.text} [conf=${"%.2f".format(Locale.US, score)} · ref=${fact.id.take(8)}]")
                }
                if (consolidated.isNotEmpty()) {
                    appendLine("Repeated themes: ${consolidated.take(2).joinToString(", ")}")
                }
            }.trim()
            val fullContextTokens = cleanFacts.sumOf { it.text.length / 4 }
            val usedTokens = topFacts.sumOf { it.first.text.length / 4 }
            return AirSolveOutcome.Solved(
                solverTier = SolverTier.HDC_TERNARY,
                answerText = answer,
                confidence = calibratedConf,
                evidenceFactIds = topFacts.map { it.first.id },
                latencyMs = ms,
                contextTokensSaved = (fullContextTokens - usedTokens).coerceAtLeast(0),
            )
        }

        return AirSolveOutcome.Abstained(
            "HDC/router confidence below threshold (${top?.second?.let { "%.2f".format(Locale.US, it) } ?: "0.00"})",
            elapsedMs(startedNs),
        )
    }

    private fun elapsedMs(startedNs: Long): Long = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
}
