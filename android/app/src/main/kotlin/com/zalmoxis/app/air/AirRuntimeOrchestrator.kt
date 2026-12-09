package com.zalmoxis.app.air

import com.zalmoxis.app.MemoryFact
import com.zalmoxis.app.MemoryNode
import java.util.Locale

/**
 * Execution Tier 2 Runtime Orchestrator connecting Zalmoxis AIR primitives
 * (DeterministicFastPathEngine, HyperVector HDC, TeachableAbstainingRouter,
 * MultiIndexFactualStore, SymbolicDeductionEngine, WorkingMemoryConsolidator,
 * and ResidentRuntimeMetrics) directly into Chat & Telemetry.
 *
 * Hierarchy:
 * 1. Deterministic execution (InstantSkills, DeterministicWorkflows)
 * 2. AIR-derived symbolic + HDC retrieval & abstaining router over confirmed memory
 * 3. On-device SLM (LiteRT-LM / llama.cpp GGUF)
 * 4. Explicitly authorized remote assistance (opt-in Cloud / Hosted Bridge)
 */
sealed class AirSolveOutcome {
    data class Solved(
        val solverTier: SolverTier,
        val answerText: String,
        val confidence: Double,
        val evidenceFactIds: List<String>,
        val latencyMs: Long,
    ) : AirSolveOutcome()

    data class Abstained(
        val reason: String,
        val latencyMs: Long,
    ) : AirSolveOutcome()
}

data class AirTelemetrySnapshot(
    val totalRequests: Int,
    val deterministicHits: Int,
    val airReasoningHits: Int,
    val localSlmCalls: Int,
    val remoteCalls: Int,
    val abstentions: Int,
    val averageLatencyMs: Long,
    val lastRouteLabel: String,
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
        lastRoute = "Tier 3 Local SLM ($runtime)"
    }

    fun recordRemoteCall(provider: String, latencyMs: Long = 0L) = synchronized(lock) {
        remoteCalls++
        addLatency(latencyMs)
        lastRoute = "Tier 4 Remote ($provider)"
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
        """^([A-Za-z0-9 _.-]{2,48})\s+(?:is|are|lives in|works at|prefers)\s+(.{1,200})$""",
        RegexOption.IGNORE_CASE,
    )

    fun trySolveFromConfirmedMemory(
        query: String,
        facts: List<MemoryFact>,
        constraints: List<MemoryNode> = emptyList(),
        extraRules: List<SymbolicRule> = emptyList(),
    ): AirSolveOutcome {
        val startedNs = System.nanoTime()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return AirSolveOutcome.Abstained("Blank query", elapsedMs(startedNs))
        }

        // 1. AIR DeterministicFastPathEngine over explicit user memory aliases
        val factualIndex = MultiIndexFactualStore()
        val exactAliases = linkedMapOf<String, String>()
        val factTexts = facts.map { it.text.trim() }.filter { it.isNotEmpty() }
        for (fact in facts) {
            val match = keyValueFactRegex.matchEntire(fact.text.trim()) ?: continue
            val subject = match.groupValues[1].trim()
            val value = match.groupValues[2].trim().trimEnd('.')
            factualIndex.putFact(subject, "value", value)
            exactAliases["what is ${subject.lowercase(Locale.US)}"] = value
            exactAliases["what is my ${subject.lowercase(Locale.US)}"] = value
        }
        val normalizedQueryKey = trimmed.trimEnd('?', '.', '!').lowercase(Locale.US)
        val fastPathAnswer = DeterministicFastPathEngine.tryEvaluate(normalizedQueryKey, exactAliases)
        if (!fastPathAnswer.isNullOrBlank()) {
            val ms = elapsedMs(startedNs)
            val matchedIds = facts.filter {
                it.text.contains(fastPathAnswer, ignoreCase = true)
            }.map { it.id }
            return AirSolveOutcome.Solved(
                solverTier = SolverTier.FACTUAL_INDEX,
                answerText = "Confirmed from local memory (AIR index): $fastPathAnswer",
                confidence = 0.96,
                evidenceFactIds = matchedIds,
                latencyMs = ms,
            )
        }

        // 2. AIR Symbolic Deduction over rules & confirmed facts (explicit rule queries or chained facts)
        if (extraRules.isNotEmpty() || trimmed.lowercase(Locale.US).startsWith("deduce:")) {
            val seedFacts = factTexts.map { it.lowercase(Locale.US) }.toMutableSet()
            trimmed.removePrefix("deduce:").removePrefix("Deduce:").trim()
                .takeIf { it.isNotBlank() }
                ?.let { seedFacts.add(it.lowercase(Locale.US)) }
            val deduced = SymbolicDeductionEngine.deduce(seedFacts, extraRules)
            val novel = deduced - factTexts.map { it.lowercase(Locale.US) }.toSet() -
                setOf(trimmed.removePrefix("deduce:").trim().lowercase(Locale.US))
            if (novel.isNotEmpty()) {
                val ms = elapsedMs(startedNs)
                return AirSolveOutcome.Solved(
                    solverTier = SolverTier.SYMBOLIC_DEDUCTION,
                    answerText = "Symbolic deduction (0 LLM tokens):\n" + novel.joinToString("\n") { "• $it" },
                    confidence = 0.92,
                    evidenceFactIds = facts.take(3).map { it.id },
                    latencyMs = ms,
                )
            }
        }

        // 3. Explicit memory recall via TeachableAbstainingRouter + HyperVector HDC similarity
        val isMemoryQuery = memoryQueryTrigger.matches(trimmed) ||
            trimmed.lowercase(Locale.US).startsWith("memory:")
        if (!isMemoryQuery || facts.isEmpty()) {
            return AirSolveOutcome.Abstained(
                if (facts.isEmpty()) "No confirmed local facts available" else "Requires generative reasoning or unindexed query",
                elapsedMs(startedNs),
            )
        }

        val topic = memoryQueryTrigger.matchEntire(trimmed)?.groupValues?.get(1)?.trim()
            ?: trimmed.substringAfter(":").trim()
        val router = TeachableAbstainingRouter(abstentionThreshold = 0.57)
        val qVec = HyperVector.encodeText(topic)
        val scored = facts.map { f ->
            router.teach(f.id, f.text)
            val sim = qVec.similarity(HyperVector.encodeText(f.text))
            val tokHits = topic.lowercase(Locale.US).split(Regex("\\W+"))
                .filter { it.length >= 3 }
                .count { f.text.contains(it, ignoreCase = true) }
            val boosted = (sim + tokHits * 0.12).coerceAtMost(1.0)
            Triple(f, boosted, sim)
        }.sortedByDescending { it.second }

        val top = scored.firstOrNull()
        val consolidated = WorkingMemoryConsolidator.promoteRepeated(factTexts + constraints.map { it.content })
        if (top != null && top.second >= 0.72) {
            val topFacts = scored.filter { it.second >= 0.65 }.take(3)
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
            return AirSolveOutcome.Solved(
                solverTier = SolverTier.HDC_TERNARY,
                answerText = answer,
                confidence = top.second,
                evidenceFactIds = topFacts.map { it.first.id },
                latencyMs = ms,
            )
        }

        return AirSolveOutcome.Abstained(
            "HDC/router confidence below threshold (${top?.second?.let { "%.2f".format(Locale.US, it) } ?: "0.00"})",
            elapsedMs(startedNs),
        )
    }

    private fun elapsedMs(startedNs: Long): Long = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
}
