package com.zalmoxis.app

import com.zalmoxis.app.knowledge.AffectiveContinuityTracker
import com.zalmoxis.app.knowledge.AffectiveTone
import com.zalmoxis.app.knowledge.AiMemoryMarkdownExporter
import com.zalmoxis.app.knowledge.DerivedPersonaGenerator
import com.zalmoxis.app.knowledge.DreamCycleWorker
import com.zalmoxis.app.knowledge.FsrsRetentionEngine
import com.zalmoxis.app.knowledge.GenerativeUiArtifactBuilder
import com.zalmoxis.app.knowledge.HermesSkillExtractor
import com.zalmoxis.app.knowledge.KnowledgeConcept
import com.zalmoxis.app.knowledge.KnowledgeGraphExplorer
import com.zalmoxis.app.knowledge.MemoryTreeBuilder
import com.zalmoxis.app.knowledge.StalenessAndContradictionDetector
import com.zalmoxis.app.security.SubAgentDivergenceMonitor
import com.zalmoxis.app.skills.SkillPersona
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeEvolutionPhase5Test {

    @Test
    fun `memory tree, graph explorer, and markdown export preserve structure`() {
        val c1 = KnowledgeConcept("c1", "Project Roadmap", "Core milestones and architecture.", listOf("sha-a"), 1000L, 1)
        val c2 = KnowledgeConcept("c2", "Project Security", "Pipelock and biometric gates.", listOf("sha-a"), 1000L, 1)
        val tree = MemoryTreeBuilder.buildTree(listOf(c1, c2))
        assertEquals(0, tree.depth)
        assertTrue(tree.children.isNotEmpty())

        val related = KnowledgeGraphExplorer.findRelatedConcepts(c1, listOf(c1, c2))
        assertEquals(1, related.size)
        assertEquals("c2", related.first().id)

        val md = AiMemoryMarkdownExporter.exportMarkdownArchive(listOf(c1))
        assertTrue(md.contains("## Project Roadmap (v1)"))
    }

    @Test
    fun `derived persona never exceeds parent capabilities and logs divergence`() {
        SubAgentDivergenceMonitor.clearForTesting()
        val derived = DerivedPersonaGenerator.deriveBoundedPersona(
            parent = SkillPersona.DUME,
            derivedName = "Viv-Calc",
            requestedCapabilities = setOf("math_calc", "send_email_unrestricted"),
            roleDescription = "Math helper",
        )
        assertEquals(setOf("math_calc"), derived.allowedCapabilities)
        assertFalse(derived.allowedCapabilities.contains("send_email_unrestricted"))
        assertEquals(1, SubAgentDivergenceMonitor.getBlockedDivergences().size)
    }

    @Test
    fun `fsrs, dream cycle, hermes extraction, affective continuity, staleness, and html artifact work`() {
        val r = FsrsRetentionEngine.computeRetrievability(currentDay = 20.0, lastReviewedDay = 10.0, stabilityDays = 10.0)
        assertTrue(r in 0.4..0.8)

        val dream = DreamCycleWorker.runDreamCycle(activeFactsCount = 12, historicalFactsCount = 10)
        assertEquals(3, dream.consolidatedNodesCount)
        assertEquals(8, dream.purgedHistoricalCount)

        val patterns = HermesSkillExtractor.extractRecurringPatterns(
            listOf(
                listOf("open_today", "rank"),
                listOf("open_today", "rank"),
                listOf("open_today", "rank"),
            )
        )
        assertEquals(1, patterns.size)

        assertEquals(AffectiveTone.URGENT_STRESSED, AffectiveContinuityTracker.assessTone("Urgent invoice overdue"))
        assertTrue(AffectiveContinuityTracker.weightConfidence("Urgent invoice", 0.6) > 0.6)

        val staleConcept = KnowledgeConcept("s1", "Old Note", "Brief", emptyList(), lastUpdatedMillis = 1_000L, version = 1)
        val issues = StalenessAndContradictionDetector.scan(listOf(staleConcept), nowMillis = 40L * 86_400_000L)
        assertTrue(issues.any { it.description.contains("stale") })

        val html = GenerativeUiArtifactBuilder.buildKnowledgeHtml(listOf(staleConcept), issues)
        assertTrue(html.contains("<!DOCTYPE html>"))
        assertTrue(html.contains("Old Note"))
    }
}
