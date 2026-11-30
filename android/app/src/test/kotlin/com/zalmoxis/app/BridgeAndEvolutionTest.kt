package com.zalmoxis.app

import com.zalmoxis.app.bridge.EcoAgentPlanner
import com.zalmoxis.app.bridge.TokenBudgetManager
import com.zalmoxis.app.knowledge.*
import org.junit.Assert.*
import org.junit.Test

class BridgeAndEvolutionTest {

    @Test
    fun testEcoAgentPlannerSensitiveConfinement() {
        // Task with password/credential -> must stay LOCAL_ONLY
        val plan = EcoAgentPlanner.planExecution("Organize bank_account statements and check password reset email")
        assertEquals("LOCAL_ONLY", plan.route)
        assertEquals(0, plan.tokenCostEstimate)

        // General coding task -> can use hybrid planning
        val hybridPlan = EcoAgentPlanner.planExecution("Explain the difference between Dijkstra and A* search")
        assertEquals("HYBRID_CLOUD_PLAN_LOCAL_EXEC", hybridPlan.route)
        assertTrue(hybridPlan.tokenCostEstimate > 0)
    }

    @Test
    fun testTokenBudgetManagerAllocationAndCache() {
        val manager = TokenBudgetManager(maxDailyTokens = 1000)
        // First allocation without prefix cache
        assertTrue(manager.requestAllocation(300))

        // Allocation with repeated prefix cache (50% discount)
        val prefix = "System prompt with extensive instructions that exceeds fifty characters length..."
        assertTrue(manager.requestAllocation(400, promptPrefix = prefix))

        val stats = manager.getUsageStats()
        assertEquals(500, stats["tokensUsed"]) // 300 + 200
        assertEquals(1, stats["cacheHits"])
        assertEquals(1, stats["cacheMisses"])

        // Exceed budget
        assertFalse(manager.requestAllocation(600))
    }

    @Test
    fun testDreamCycleAndFsrsRetention() {
        val dreamReport = DreamCycleWorker.runDreamCycle(activeFactsCount = 40, historicalFactsCount = 100)
        assertEquals(10, dreamReport.consolidatedNodesCount)
        assertEquals(80, dreamReport.purgedHistoricalCount)
        assertTrue(dreamReport.memorySavingsBytes > 0)

        // FSRS retention score: freshly reviewed (0 days elapsed) -> score near 1.0
        val fresh = FsrsRetentionEngine.assessRetention("fact-1", currentDay = 10.0, lastReviewedDay = 10.0, stabilityDays = 30.0)
        assertEquals(1.0, fresh.retrievabilityScore, 0.05)

        // Decayed fact (60 days elapsed with stability 10) -> score decay
        val decayed = FsrsRetentionEngine.assessRetention("fact-2", currentDay = 70.0, lastReviewedDay = 10.0, stabilityDays = 10.0)
        assertTrue(decayed.retrievabilityScore < 0.6)
    }

    @Test
    fun testHermesSkillExtractorAndKnowledgeLinter() {
        val history = listOf(
            listOf("read_pdf", "extract_tables", "save_csv"),
            listOf("read_pdf", "extract_tables", "save_csv"),
            listOf("read_pdf", "extract_tables", "save_csv"),
            listOf("search_web", "summarize"),
        )
        val extracted = HermesSkillExtractor.extractRecurringPatterns(history)
        assertEquals(1, extracted.size)
        assertEquals(3, extracted[0].parameterizedSteps.size)

        val concepts = listOf(
            KnowledgeConcept("c-1", "Orphan Concept", "Valid length description of an orphan concept.", emptyList(), System.currentTimeMillis()),
            KnowledgeConcept("c-2", "Short", "Too short", listOf("sha256-1"), System.currentTimeMillis()),
        )
        val issues = KnowledgeLinter.lintConcepts(concepts)
        assertEquals(2, issues.size)
    }
}
