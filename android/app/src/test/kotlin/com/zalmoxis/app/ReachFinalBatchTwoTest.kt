package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachFinalBatchTwoTest {
    @Test fun validityBounds() {
        val revision=ReachValidity.Revision(100L,200L,"Reviewed",300L)
        assertFalse(ReachValidity.validAt(revision,99L))
        assertTrue(ReachValidity.validAt(revision,150L))
        assertFalse(ReachValidity.validAt(revision,201L))
    }
    @Test fun neuralScoreCanRetrieveWithoutLexicalMatch() {
        val source=KnowledgeSource("id","source","text/plain",50L,"digest",1000L,true)
        val docs=listOf(ReachKnowledgeIndex.Document(source,"An unrelated spelling"))
        assertEquals("id",ReachKnowledgeIndex.search("unmatched meaning",docs,mapOf("id" to 0.95)).first().source.id)
    }
}
