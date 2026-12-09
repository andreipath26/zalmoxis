package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachKnowledgeHistoryTest {
    @Test fun mentionKeepsProvenance() {
        val s=KnowledgeSource("id","source","text/plain",50L,"digest",1000L,true)
        val mentions=ReachKnowledgeHistory.mentions(s,"New York and NASA are mentioned.")
        assertTrue(mentions.any { it.label=="New York" && it.sha=="digest" && it.sourceId=="id" })
        assertTrue(mentions.any { it.label=="NASA" })
    }
    @Test fun archivesRouting() {
        assertTrue(ReachChannels.channels("Wayback historical webpage").any { it.id=="archives" })
    }
}
