package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachBatchTwoTest {
    @Test fun archiveHostIsFixed() {
        assertEquals("https://web.archive.org/web/20200101000000id_/https://example.org/",ReachArchive.snapshotUrl("http://web.archive.org/web/20200101000000/https://example.org/"))
        assertNull(ReachArchive.snapshotUrl("https://web.archive.org.example.org/web/20200101000000/https://example.org/"))
    }
    @Test fun consolidationPreservesConflictingObservations() {
        val a=ReachClaimIndex.Observation("the project is ready for public testing","a","a",1000L)
        val b=a.copy(sourceId="b",sha="b",observed=2000L)
        val c=a.copy(statement="the project is not ready for public testing",sourceId="c")
        val group=ReachClaimIndex.consolidate(listOf(a,b,c)).first()
        assertEquals(2,group.observations.size)
        assertEquals(listOf(c.statement),group.possibleConflicts)
    }
}
