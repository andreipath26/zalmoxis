package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachBatchOneTest {
    @Test fun followsEvidenceGaps() {
        assertTrue(ReachPlanner.nextQuery("Android",emptyList(),emptyList())!!.contains("primary sources"))
        assertNull(ReachPlanner.nextQuery("Android",emptyList(),listOf("Android independent primary sources")))
    }
    @Test fun multilingualQueriesAreBounded() {
        val variants = ReachPlanner.languageQueries("Android")
        assertEquals(3,variants.size)
        assertTrue(variants.all { it.startsWith("Android ") && it.length <= 160 })
    }
    @Test fun claimsCarryCitationsAndPossibleConflicts() {
        val a = ResearchSearchHit("A","https://example.org/a","",0,"","web")
        val b = a.copy(url="https://example.com/b")
        val claims = ReachEvidence.claims(listOf(a to "The project is ready for testing.",b to "The project is not ready for testing."))
        assertEquals(listOf(1),claims.first().sources)
        assertEquals(listOf(2),claims.first().conflicting)
    }
}
