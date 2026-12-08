package com.zalmoxis.app

import com.zalmoxis.app.air.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class AirCognitivePortTest {

    @Test
    fun neuralPrimitivesAndFastPaths() {
        val v1 = HyperVector.encodeText("quarterly budget review")
        val v2 = HyperVector.encodeText("quarterly budget review")
        val v3 = HyperVector.encodeText("completely unrelated banana")
        assertEquals(1.0, v1.similarity(v2), 0.0001)
        assertTrue(v1.similarity(v3) < 0.7)

        val bound = v1.xorBind(v3)
        assertEquals(v1.words.toList(), bound.xorBind(v3).words.toList())
        assertEquals(v1.words.toList(), v1.permute(7).permute(-7).words.toList())

        val ternary = PackedTernaryWeights(8)
        ternary.setWeight(0, 1)
        ternary.setWeight(1, -1)
        assertEquals(1, ternary.getWeight(0))
        assertEquals(-1, ternary.getWeight(1))
        assertEquals(0, ternary.scoreBinaryFeatures(booleanArrayOf(true, true)))

        assertEquals("540441", DeterministicFastPathEngine.tryEvaluate("calculate 583 * 927"))
        assertEquals("Paris", DeterministicFastPathEngine.tryEvaluate("capital of france", mapOf("capital of france" to "Paris")))

        val router = TeachableAbstainingRouter(0.8)
        router.teach("finance", "quarterly budget review")
        assertFalse(router.route("quarterly budget review").abstained)
        assertTrue(router.route("zxqwyv").abstained)

        val pred = TransitionPredictor()
        pred.observe("morning_brief", "focus_block")
        assertEquals("focus_block", pred.predictNext("morning_brief"))

        val ram = WeightlessRamPatternNet()
        ram.train("1011", "urgent")
        assertEquals("urgent", ram.classify("1011"))

        val packed = CompactQuantizedArchive.pack(1, ternary.toByteArray())
        val (ver, payload) = CompactQuantizedArchive.unpack(packed)
        assertEquals(1, ver)
        assertEquals(2, payload.size)
    }

    @Test
    fun cognitiveSymbolicAndStorage() {
        val rev = ContentAddressedRevisionStore()
        rev.put("note1", "v1")
        rev.put("note1", "v2")
        assertEquals("v2", rev.get("note1"))
        assertEquals("v1", rev.rollback("note1"))

        val gz = CompressedColdBlockStore.compactPut("Long transcript text")
        assertEquals("Long transcript text", CompressedColdBlockStore.compactGet(gz))

        assertEquals(listOf("A", "B", "C"), CausalAndBayesianEngine.explainCausal("A", "C", listOf("A" to "B", "B" to "C")))
        assertTrue(CausalAndBayesianEngine.bayesianPosterior(0.5, 0.9, 0.1) > 0.85)

        val spread = SpreadingActivationIndex.spread("Alice", listOf("Alice" to "ProjectX", "ProjectX" to "Deadline"))
        assertTrue((spread["Deadline"] ?: 0.0) > 0.0)

        val deduced = SymbolicDeductionEngine.deduce(setOf("A"), listOf(SymbolicRule("A", "B"), SymbolicRule("B", "C")))
        assertTrue(deduced.contains("C"))

        assertEquals(SolverTier.FAST_PATH, AdaptiveRepresentationSelector.select(true, true, true, true))

        val temp = TemporalTruthStore()
        temp.recordClaim(TemporalClaim("Alice", "role", "Lead", 100L, 200L))
        assertEquals(1, temp.queryAt("Alice", "role", 150L).size)
        assertEquals(0, temp.queryAt("Alice", "role", 250L).size)

        assertEquals(listOf("buy milk"), WorkingMemoryConsolidator.promoteRepeated(listOf("Buy milk", "buy milk")))
        assertTrue(QuoteProvenanceCurator.curate("Due Fri", "Contract due Fri by 5pm.", "due Fri").verified)
        assertEquals(listOf("due_date"), GapDiscoveryAndElicitor.findMissingSlots(setOf("title", "due_date"), setOf("title")))
        assertEquals("def foo():", DeterministicCodeRepair.fixMissingPythonColon("def foo()"))

        val facts = MultiIndexFactualStore()
        facts.putFact("France", "capital", "Paris")
        assertEquals("Paris", facts.getFact("france", "capital"))
    }

    @Test
    fun packagingApprovalsCheckpointsAndMetrics() {
        val approvals = ContentBoundSkillApprovals()
        approvals.approveSkill("summarize", "sha_v1")
        assertTrue(approvals.isApproved("summarize", "sha_v1"))
        assertFalse(approvals.isApproved("summarize", "sha_v2")) // modified content invalidates approval
        approvals.revokeSkill("summarize")
        assertFalse(approvals.isApproved("summarize", "sha_v1"))

        val data = "pkg-payload".toByteArray()
        val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        assertTrue(PortableKnowledgePackage.verifyManifest(KnowledgePackageManifest("p1", "1.0", sha), data))

        val cp = IncrementalCheckpointStore()
        cp.save(IngestionCheckpoint("job1", 42, 1000L))
        assertEquals(42, cp.load("job1")?.cursorIndex)

        val metrics = ResidentRuntimeMetrics()
        metrics.recordFastPathHit()
        metrics.recordSlmCall()
        assertEquals(0.5, metrics.fastPathHitRate, 0.001)
    }
}
