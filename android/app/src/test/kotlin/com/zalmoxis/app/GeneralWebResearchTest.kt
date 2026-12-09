package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
import java.net.InetAddress
class GeneralWebResearchTest {
    @Test fun rejectsUnsafeDestinations() {
        for (u in listOf("http://example.org","https://127.0.0.1","https://user@example.org","https://example.org:8080","https://host.local","https://[::1]")) assertFalse(u,GeneralWebResearch.validUrl(u))
        assertTrue(GeneralWebResearch.validUrl("https://example.org/article"))
        for (ip in listOf("10.0.0.1","127.0.0.1","169.254.169.254","100.64.0.1","192.168.1.1","::1","fc00::1","fe80::1")) assertFalse(ip,GeneralWebResearch.publicAddress(InetAddress.getByName(ip)))
        assertTrue(GeneralWebResearch.publicAddress(InetAddress.getByName("8.8.8.8")))
    }
    @Test fun extractsAndFiltersSearchResults() {
        val html = """<div class="result"><a class="result__a" href="https://example.org/article">Example</a><p class="result__snippet">Evidence</p></div><div class="result"><a class="result__a" href="https://127.0.0.1">Bad</a></div>"""
        val hits = GeneralWebResearch.parseWeb(html)
        assertEquals(1,hits.size)
        assertEquals("Evidence",hits.single().description)
        assertEquals("https://example.org/article",hits.single().url)
    }
    @Test fun ranksRelevantAndDeduplicates() {
        val a = ResearchSearchHit("Android research","https://example.org/a","Android",0,"","web")
        val b = ResearchSearchHit("Other","https://example.org/b","Other",0,"","web")
        assertEquals(listOf(a,b),GeneralWebResearch.rank("Android",listOf(b,a,a)))
    }
}
