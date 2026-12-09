package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachEvidenceTest {
    @Test fun exactAgreementAndNegation() {
        val a = ResearchSearchHit("A","https://example.org/a","",0,"","web")
        val b = a.copy(url="https://example.com/b")
        val report = ReachEvidence.assess(listOf(a to "The public project is now available. The project is ready for testing.",b to "The public project is now available. The project is not ready for testing."))
        assertEquals(1,report.repeated)
        assertEquals(1,report.possibleConflict)
    }
    @Test fun videoTargetsAreRestricted() {
        assertEquals("jNQXAC9IVRw",ReachRemote.videoId("https://www.youtube.com/watch?v=jNQXAC9IVRw"))
        assertNull(ReachRemote.videoId("https://youtube.com.example.org/watch?v=jNQXAC9IVRw"))
    }
}
