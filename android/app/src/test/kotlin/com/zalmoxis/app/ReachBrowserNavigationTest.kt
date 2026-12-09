package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachBrowserNavigationTest {
    @Test fun sameOriginOnly() {
        val base="https://example.org/docs"
        assertEquals("https://example.org/a",ReachBrowserNavigation.resolve(base,"/a"))
        assertNull(ReachBrowserNavigation.resolve(base,"https://other.example.org/a"))
        assertNull(ReachBrowserNavigation.resolve(base,"https://example.org:8443/a"))
        assertNull(ReachBrowserNavigation.resolve(base,"javascript:alert(1)"))
    }
    @Test fun selectsRelevantNavigation() {
        val base="https://example.org/docs"
        val html="<a href='/android'>Android reference</a><a href='/bread'>Bread</a><a href='https://other.example.org/android'>Android</a>"
        assertEquals(listOf("https://example.org/android"),ReachBrowserNavigation.rankedLinks(base,html,"Android"))
    }
}
