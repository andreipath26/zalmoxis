package com.zalmoxis.app

import com.zalmoxis.app.air.AirRuntimeOrchestrator
import com.zalmoxis.app.air.AirSolveOutcome
import com.zalmoxis.app.air.AirTelemetryStore
import com.zalmoxis.app.air.SolverTier
import com.zalmoxis.app.air.SymbolicRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AirRuntimeOrchestratorTest {

    @Before
    fun setUp() {
        AirTelemetryStore.resetForTesting()
    }

    @After
    fun tearDown() {
        AirTelemetryStore.resetForTesting()
    }

    private fun fact(id: String, text: String) = MemoryFact(
        id = id,
        userId = "personal_user",
        clientId = "personal_client",
        text = text,
        sourceType = "user_confirmed",
        sourceRef = "chat",
        createdAt = 1000L,
        modifiedAt = 1000L,
        revision = 1,
    )

    @Test
    fun solvesExactConfirmedFactViaFactualIndexWithZeroTokens() {
        val facts = listOf(
            fact("fact-001", "backup passcode location is safe deposit box 14"),
            fact("fact-002", "architect works at Bucharest Studio"),
        )
        val outcome = AirRuntimeOrchestrator.trySolveFromConfirmedMemory(
            query = "What is my backup passcode location?",
            facts = facts,
        )
        assertTrue("Expected Solved but got $outcome", outcome is AirSolveOutcome.Solved)
        val solved = outcome as AirSolveOutcome.Solved
        assertEquals(SolverTier.FACTUAL_INDEX, solved.solverTier)
        assertTrue(solved.answerText.contains("safe deposit box 14"))
        assertEquals(listOf("fact-001"), solved.evidenceFactIds)
    }

    @Test
    fun solvesChainedSymbolicDeductionRules() {
        val facts = listOf(fact("f-1", "offline mode active"))
        val rules = listOf(
            SymbolicRule("offline mode active", "cloud routing disabled"),
            SymbolicRule("cloud routing disabled", "only local tools allowed"),
        )
        val outcome = AirRuntimeOrchestrator.trySolveFromConfirmedMemory(
            query = "deduce: offline mode active",
            facts = facts,
            extraRules = rules,
        )
        assertTrue(outcome is AirSolveOutcome.Solved)
        val solved = outcome as AirSolveOutcome.Solved
        assertEquals(SolverTier.SYMBOLIC_DEDUCTION, solved.solverTier)
        assertTrue(solved.answerText.contains("cloud routing disabled"))
        assertTrue(solved.answerText.contains("only local tools allowed"))
    }

    @Test
    fun solvesExplicitMemoryQueryViaHdcSimilarity() {
        val facts = listOf(
            fact("hdc-11112222", "quarterly dentist appointment scheduled every Tuesday morning at Alpine Clinic"),
            fact("hdc-33334444", "vehicle tire pressure target is 36 PSI cold"),
        )
        val outcome = AirRuntimeOrchestrator.trySolveFromConfirmedMemory(
            query = "memory: dentist appointment Alpine Clinic Tuesday",
            facts = facts,
        )
        assertTrue("Expected HDC Solved outcome, got $outcome", outcome is AirSolveOutcome.Solved)
        val solved = outcome as AirSolveOutcome.Solved
        assertEquals(SolverTier.HDC_TERNARY, solved.solverTier)
        assertTrue(solved.answerText.contains("Alpine Clinic"))
        assertTrue(solved.evidenceFactIds.contains("hdc-11112222"))
    }

    @Test
    fun abstainsWhenNoFactsOrUnindexedGenerativePrompt() {
        val emptyOutcome = AirRuntimeOrchestrator.trySolveFromConfirmedMemory(
            query = "memory: non-existent topic",
            facts = emptyList(),
        )
        assertTrue(emptyOutcome is AirSolveOutcome.Abstained)

        val unindexed = AirRuntimeOrchestrator.trySolveFromConfirmedMemory(
            query = "Write a three-stanza sonnet about autumn rain",
            facts = listOf(fact("f-99", "home router ssid is ZalmoxisLAN")),
        )
        assertTrue(unindexed is AirSolveOutcome.Abstained)
    }

    @Test
    fun telemetryStoreTracksTiersAvoidanceRateAndResetsCleanly() {
        AirTelemetryStore.recordDeterministicHit("math", 2L)
        AirTelemetryStore.recordAirHit(SolverTier.FACTUAL_INDEX, 4L)
        AirTelemetryStore.recordAbstention("generative prompt", 3L)
        AirTelemetryStore.recordLocalSlmCall("LiteRT-LM", 120L)
        AirTelemetryStore.recordRemoteCall("DeepSeek", 300L)

        val snap = AirTelemetryStore.snapshot()
        assertEquals(1, snap.deterministicHits)
        assertEquals(1, snap.airReasoningHits)
        assertEquals(1, snap.abstentions)
        assertEquals(1, snap.localSlmCalls)
        assertEquals(1, snap.remoteCalls)
        assertEquals(4, snap.totalRequests) // 3 resident + 1 remote
        assertEquals(0.5, snap.fastPathAvoidanceRate, 1e-6)
        assertTrue(snap.lastRouteLabel.contains("DeepSeek"))

        AirTelemetryStore.resetForTesting()
        val resetSnap = AirTelemetryStore.snapshot()
        assertEquals(0, resetSnap.totalRequests)
        assertEquals(0, resetSnap.deterministicHits)
        assertEquals(0, resetSnap.airReasoningHits)
        assertEquals(0, resetSnap.localSlmCalls)
        assertEquals(0, resetSnap.remoteCalls)
        assertEquals("Reset", resetSnap.lastRouteLabel)
    }
}
