package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationPromptBudgetTest {
    @Test
    fun keepsCurrentRequestAndFitsOptionalContextByUtf8Bytes() {
        val current = "Explain café"
        val prompt = ConversationPromptBudget.compose(
            currentRequest = current,
            additionalContext = "A".repeat(20),
            historyContext = "B".repeat(20),
            maxUtf8Bytes = 70,
        )

        assertTrue(prompt.contains(current))
        assertTrue(ConversationPromptBudget.utf8Size(prompt) <= 70)
        assertTrue(prompt.contains("Additional context:"))
        assertFalse(prompt.contains("Previous conversation:"))
    }

    @Test
    fun rejectsCurrentRequestThatCannotFitInsteadOfCallingNativeRuntime() {
        try {
            ConversationPromptBudget.compose(
                currentRequest = "🙂".repeat(20),
                maxUtf8Bytes = 40,
            )
            throw AssertionError("Expected an oversized message to be rejected.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("too long"))
        }
    }

    @Test
    fun emptyOptionalContextDoesNotChangePrompt() {
        assertEquals(
            ConversationPromptBudget.compose("hello", maxUtf8Bytes = 40),
            ConversationPromptBudget.compose("hello", additionalContext = " ", historyContext = "", maxUtf8Bytes = 40),
        )
    }
}
