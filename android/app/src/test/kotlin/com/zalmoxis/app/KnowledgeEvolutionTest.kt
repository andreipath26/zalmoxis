package com.zalmoxis.app

import com.zalmoxis.app.knowledge.KnowledgeConcept
import com.zalmoxis.app.knowledge.KnowledgeEvolutionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeEvolutionTest {

    @Test
    fun testStalenessDetection() {
        val now = 1764500000000L // arbitrary fixed timestamp
        val freshConcept = KnowledgeConcept(
            id = "c1",
            title = "Current Lease",
            summary = "Lease agreement for 2026",
            linkedSourceSha256s = listOf("sha1"),
            lastUpdatedMillis = now - (10L * 24 * 3600 * 1000), // 10 days old
        )
        val freshReport = KnowledgeEvolutionEngine.evaluateStaleness(freshConcept, currentTimeMillis = now)
        assertFalse(freshReport.isStale)
        assertEquals(10L, freshReport.ageDays)

        val staleConcept = KnowledgeConcept(
            id = "c2",
            title = "Old Invoice Terms",
            summary = "Payment terms from 2025",
            linkedSourceSha256s = listOf("sha2"),
            lastUpdatedMillis = now - (100L * 24 * 3600 * 1000), // 100 days old
        )
        val staleReport = KnowledgeEvolutionEngine.evaluateStaleness(staleConcept, currentTimeMillis = now)
        assertTrue(staleReport.isStale)
        assertEquals(100L, staleReport.ageDays)
    }

    @Test
    fun testContradictionDetection() {
        val fact1 = "Two-factor authentication is required for all staff."
        val candidate1 = "Two-factor authentication is not required for remote workers."
        val (hasConflict, reason) = KnowledgeEvolutionEngine.detectContradiction(fact1, candidate1)

        assertTrue(hasConflict)
        assertTrue(reason?.contains("Direct negation") == true)

        val fact2 = "Project deadline is scheduled for December 15."
        val candidate2 = "Team meeting occurs weekly on Thursdays."
        val (noConflict, _) = KnowledgeEvolutionEngine.detectContradiction(fact2, candidate2)
        assertFalse(noConflict)
    }

    @Test
    fun testConceptConsolidationAndSourceGraphEvolution() {
        val base = KnowledgeConcept(
            id = "c3",
            title = "Zalmoxis Protocol",
            summary = "Initial draft v1",
            linkedSourceSha256s = listOf("shaA"),
            lastUpdatedMillis = 1000L,
            version = 1,
        )
        val consolidated = KnowledgeEvolutionEngine.consolidateConcepts(
            baseConcept = base,
            additionalSummary = "Added NectarLink local transport protocol",
            newSourceSha = "shaB",
        )

        assertEquals(2, consolidated.version)
        assertEquals(2, consolidated.linkedSourceSha256s.size)
        assertTrue(consolidated.linkedSourceSha256s.contains("shaA"))
        assertTrue(consolidated.linkedSourceSha256s.contains("shaB"))
        assertTrue(consolidated.summary.contains("[Consolidated Update]"))
    }
}
