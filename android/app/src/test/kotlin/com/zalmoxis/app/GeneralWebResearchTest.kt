package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
import java.net.InetAddress
class GeneralWebResearchTest {
    @Test fun explicitChatLinksRouteToLiveResearch() {
        assertEquals(
            "https://github.com/google-ai-edge/gallery",
            researchTopicFromChat("Look at this repo: https://github.com/google-ai-edge/gallery"),
        )
        assertEquals(
            "https://example.org/article",
            researchTopicFromChat("Can you summarize this page? https://example.org/article#section."),
        )
        assertEquals(
            "https://example.org/article",
            researchTopicFromChat("https://example.org/article"),
        )
        assertNull(researchTopicFromChat("This error output mentioned https://example.org/article"))
    }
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
    @Test fun parsesPublicDuckDuckGoJsonWithoutHtmlScraping() {
        val json = """{"Heading":"Android","AbstractText":"Android overview","AbstractURL":"https://example.org/android","RelatedTopics":[{"Text":"A related result","FirstURL":"https://example.org/related"}]}"""
        val hits = GeneralWebResearch.parseDuckDuckGoInstant(json)
        assertEquals(listOf("https://example.org/android", "https://example.org/related"), hits.map { it.url })
    }
    @Test fun ranksRelevantAndDeduplicates() {
        val a = ResearchSearchHit("Android research","https://example.org/a","Android",0,"","web")
        val b = ResearchSearchHit("Other","https://example.org/b","Other",0,"","web")
        assertEquals(listOf(a,b),GeneralWebResearch.rank("Android",listOf(b,a,a)))
    }
}
