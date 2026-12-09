package com.zalmoxis.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeWorkspaceTest {
    private fun source(name: String, mime: String = "application/octet-stream", origin: String? = null, draft: Boolean = false) =
        KnowledgeSource("id", name, mime, 0L, "sha", 0L, true, originUrl = origin, draft = draft)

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
