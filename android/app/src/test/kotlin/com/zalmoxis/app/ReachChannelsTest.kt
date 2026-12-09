package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachChannelsTest {
    @Test fun feedRejectsUnsafeLinks() {
        val xml = """<rss><channel><item><title>News</title><link>https://example.org/a</link><pubDate>2026-12-09</pubDate></item><item><title>Bad</title><link>http://localhost</link></item></channel></rss>"""
        val hits = ReachChannels.parseFeed(xml)
        assertEquals(1,hits.size)
        assertEquals("2026-12-09",hits.single().updatedAt)
    }
    @Test fun routesCurrentPublicQuestionsOnly() {
        assertNotNull(ReachChannels.currentQuestion("What is the latest Android version?"))
        assertNull(ReachChannels.currentQuestion("What is my current password?"))
        assertNull(ReachChannels.currentQuestion("What is arithmetic?"))
        assertTrue(ReachChannels.explicitRepositoryRequest("Find GitHub repositories for Kotlin"))
        assertFalse(ReachChannels.explicitRepositoryRequest("Search the web for repositories"))
    }
    @Test fun selectsSpecializedChannels() {
        assertEquals(listOf("news","reddit","youtube"),ReachChannels.channels("latest Reddit and YouTube").map { it.id })
    }
}
