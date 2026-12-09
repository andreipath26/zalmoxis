package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachBrowserReviewTest {
    @Test fun explicitExcerptRetainsProvenance() {
        val x=ReachBrowserHandoff.reviewedText("https://example.org/article","Title","Reviewed text")
        assertEquals("user-browser-excerpt",x.adapter)
        assertEquals("https://example.org/article",x.canonicalUrl)
        assertEquals(ReachPersistence.hash("Reviewed text"),x.sha256)
    }
    @Test fun strictDates() {
        assertNull(ReachValidity.parseDate(""))
        assertEquals(86400000L,ReachValidity.parseDate("2026-12-10")!!-ReachValidity.parseDate("2026-12-09")!!)
        try { ReachValidity.parseDate("2026-02-30"); fail("Invalid date accepted") } catch(_: java.time.DateTimeException) {}
    }
}
