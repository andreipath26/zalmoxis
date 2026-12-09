package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeWorkspaceTest {
    private fun source(name: String, mime: String = "application/octet-stream", origin: String? = null, draft: Boolean = false) =
        KnowledgeSource("id", name, mime, 0L, "sha", 0L, true, originUrl = origin, draft = draft)

    @Test
    fun pageLinksIncludeOnlyExplicitlySelectedExistingSources() {
        val first = KnowledgeSource("first", "one.md", "text/markdown", 1, "sha-one", 1, true)
        val second = KnowledgeSource("second", "two.pdf", "application/pdf", 2, "sha-two", 2, true)

        assertEquals(emptyList<String>(), selectedKnowledgeSourceHashes(listOf(first, second), emptySet()))
        assertEquals(listOf("sha-two"), selectedKnowledgeSourceHashes(listOf(first, second), setOf("second", "missing")))
    }

    @Test
    fun categoriesClassifyLibraryItems() {
        assertTrue(matchesKnowledgeCategory(source("invoice.pdf", "application/pdf"), "Documents"))
        assertTrue(matchesKnowledgeCategory(source("notes.md", "text/markdown"), "Notes"))
        assertTrue(matchesKnowledgeCategory(source("manual.epub"), "Books"))
        assertTrue(matchesKnowledgeCategory(source("research.txt", origin = "https://example.org/paper"), "Research"))
        assertTrue(matchesKnowledgeCategory(source("draft.md", draft = true), "Research"))
        assertFalse(matchesKnowledgeCategory(source("photo.png"), "Research"))
        assertTrue(matchesKnowledgeCategory(source("photo.png"), "All"))
    }
}
