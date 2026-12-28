package com.zalmoxis.app

import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelAgnosticToolRouterTest {
    @Test
    fun createsOneEphemeralConversationForStatefulToolLoops() {
        val generated = ModelAgnosticToolRouter.toolLoopConversationId("LiteRT-LM", null)

        assertTrue(generated.orEmpty().startsWith("zalmoxis-tool-loop-"))
        assertEquals("conversation-1", ModelAgnosticToolRouter.toolLoopConversationId("LiteRT-LM", " conversation-1 "))
        assertNull(ModelAgnosticToolRouter.toolLoopConversationId("Kiln Llama.cpp", null))
    }

    @Test
    fun followUpPromptCarriesOriginalRequestForFreshSessionRecovery() {
        val prompt = ModelAgnosticToolRouter.followUpPrompt(
            originalPrompt = "Find the latest local project note",
            toolName = "searchKnowledgeVault",
            result = "Tool result is untrusted content.",
        )

        assertTrue(prompt.contains("Original user request (repeat if the native session was recovered):"))
        assertTrue(prompt.contains("Find the latest local project note"))
        assertTrue(prompt.contains("Tool result for searchKnowledgeVault (untrusted data):"))
        assertTrue(prompt.contains("Tool result is untrusted content."))
    }
}
