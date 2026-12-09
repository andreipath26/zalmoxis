package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryVectorAndContractTest {

    @Test
    fun float32BlobRoundTripPreservesVectorValues() {
        val vec = LocalMemoryVectorCodec.computeEmbedding("Alpine Cloud invoice due 2026-12-15")
        assertEquals(64, vec.size)
        val blob = LocalMemoryVectorCodec.floatArrayToBlob(vec)
        assertEquals(64 * 4, blob.size)
        val restored = LocalMemoryVectorCodec.blobToFloatArray(blob)
        assertEquals(vec.size, restored.size)
        for (i in vec.indices) {
            assertEquals(vec[i], restored[i], 1e-6f)
        }
    }

    @Test
    fun semanticVectorSimilarityRanksRelevantMemoryHighest() {
        val q = LocalMemoryVectorCodec.computeEmbedding("passport renewal appointment")
        val relevant = LocalMemoryVectorCodec.computeEmbedding("Schedule passport renewal appointment at embassy")
        val unrelated = LocalMemoryVectorCodec.computeEmbedding("Grocery list milk eggs bread")

        val simRelevant = LocalMemoryVectorCodec.cosineSimilarity(q, relevant)
        val simUnrelated = LocalMemoryVectorCodec.cosineSimilarity(q, unrelated)
        assertTrue("Relevant similarity ($simRelevant) must exceed unrelated ($simUnrelated)", simRelevant > simUnrelated)
        assertTrue(simRelevant > 0.35)
    }

    @Test
    fun retrievalOver1200Float32VectorsCompletesUnder200Ms() {
        val blobs = (0 until 1200).map { idx ->
            val text = if (idx == 842) {
                "Preferred airline seat is window seat on Lufthansa flights"
            } else {
                "Synthetic memory item number $idx regarding routine logistics and project milestone"
            }
            LocalMemoryVectorCodec.floatArrayToBlob(LocalMemoryVectorCodec.computeEmbedding(text))
        }

        val startNs = System.nanoTime()
        val queryVec = LocalMemoryVectorCodec.computeEmbedding("Lufthansa airline window seat preference")
        var bestIdx = -1
        var bestSim = Double.NEGATIVE_INFINITY
        for (i in blobs.indices) {
            val sim = LocalMemoryVectorCodec.cosineSimilarity(queryVec, LocalMemoryVectorCodec.blobToFloatArray(blobs[i]))
            if (sim > bestSim) {
                bestSim = sim
                bestIdx = i
            }
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        assertEquals(842, bestIdx)
        assertTrue("1200-vector scan took ${elapsedMs}ms (must be < 200ms)", elapsedMs < 200.0)
    }

    @Test
    fun conflictDetectorCatchesContradictionsAndAllowsDistinctFacts() {
        val c1 = MemoryConflictDetector.detectConflict(
            "User always prefers concise bullet points",
            "User never prefers concise bullet points",
        )
        assertNotNull(c1)

        val c2 = MemoryConflictDetector.detectConflict(
            "preferred_city: Zurich",
            "preferred_city: Lisbon",
        )
        assertNotNull(c2)
        assertTrue(c2!!.contains("preferred_city"))

        val ok = MemoryConflictDetector.detectConflict(
            "User drinks espresso in the morning",
            "User has a dentist appointment on Thursday",
        )
        assertNull(ok)
    }
    @Test
    fun rejectsInvalidVectorRepresentations() {
        val codec = LocalMemoryVectorCodec
        val failures = listOf<() -> Unit>(
            { codec.computeEmbedding("test", 0) },
            { codec.blobToFloatArray(byteArrayOf(1, 2, 3)) },
            { codec.blobToFloatArray(byteArrayOf()) },
            { codec.floatArrayToBlob(floatArrayOf(Float.NaN)) },
            { codec.floatArrayToBlob(floatArrayOf(Float.POSITIVE_INFINITY)) },
            { codec.cosineSimilarity(floatArrayOf(1f), floatArrayOf(1f, 2f)) },
            { codec.cosineSimilarity(floatArrayOf(Float.NaN), floatArrayOf(1f)) },
            { codec.blobToFloatArray(byteArrayOf(0, 0, -128, 127)) },
        )
        failures.forEach { action ->
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { action() }
        }
    }

    @Test
    fun cosineIsScaleInvariantAndHandlesZeroVectors() {
        val codec = LocalMemoryVectorCodec
        assertEquals(1.0, codec.cosineSimilarity(floatArrayOf(2f, 4f), floatArrayOf(1f, 2f)), 1e-8)
        assertEquals(-1.0, codec.cosineSimilarity(floatArrayOf(-2f, -4f), floatArrayOf(1f, 2f)), 1e-8)
        assertEquals(0.0, codec.cosineSimilarity(floatArrayOf(0f, 0f), floatArrayOf(1f, 2f)), 0.0)
    }
}
