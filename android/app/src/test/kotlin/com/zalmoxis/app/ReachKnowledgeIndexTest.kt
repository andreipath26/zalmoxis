package com.zalmoxis.app
import org.junit.Test
import org.junit.Assert.*
class ReachKnowledgeIndexTest {
    private fun doc(id: String,text: String) = ReachKnowledgeIndex.Document(
        KnowledgeSource(id,id,"text/plain",text.length.toLong(),id,1000L,true,"https://example.org/"+id),text)
    @Test fun ranksMultipleTermsWithoutExactPhrase() {
        val a = doc("a","Android inference runs on mobile hardware with quantized models.")
        val b = doc("b","Bread is baked in an oven.")
        assertEquals("a",ReachKnowledgeIndex.search("mobile inference Android",listOf(b,a)).first().source.id)
    }
    @Test fun graphUsesActualSourceIds() {
        val a = doc("a","Android inference quantized models mobile hardware")
        val b = doc("b","Android inference quantized models mobile performance")
        assertEquals("b",ReachKnowledgeIndex.graph(listOf(a,b)).single().targetId)
        assertTrue(ReachKnowledgeIndex.graph(listOf(a)).isEmpty())
    }
    @Test fun temporalSourcesRemainInspectable() {
        val a = doc("a","first").source
        val b = a.copy(id="b",sha256="new",fetchedAtMillis=2000L)
        assertEquals(listOf("b","a"),ReachKnowledgeIndex.versions(listOf(a,b),a.originUrl!!).map { it.id })
        assertTrue(ReachKnowledgeIndex.stale(a,31L*86400000L))
    }
    @Test fun specializedRoutes() {
        assertTrue(ReachChannels.channels("arxiv preprint").any { it.id=="arxiv" })
        assertTrue(ReachChannels.channels("PubMed clinical study").any { it.id=="pubmed" })
        assertTrue(ReachChannels.channels("GitLab project").any { it.id=="gitlab" })
    }
}
