package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiteRtTaskRecoveryPolicyTest {
    @Test
    fun retriesStateSevenFailureOnce() {
        val error = IllegalStateException("Status Code: 13. Message: Task failed with state: 7")

        assertTrue(LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(error, 0))
        assertFalse(LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(error, 1))
    }

    @Test
    fun findsStateSevenFailureInCauseChain() {
        val error = IllegalStateException(
            "Inference failed.",
            IllegalStateException("Status Code: 13. Message: Task failed with state: 7"),
        )

        assertTrue(LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(error, 0))
    }

    @Test
    fun retriesOtherInferenceFailuresOnceButNotCancellation() {
        assertTrue(
            LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(
                IllegalStateException("GPU invocation failed."),
                0,
            ),
        )
        assertFalse(
            LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(
                IllegalStateException("GPU invocation failed."),
                1,
            ),
        )
        assertFalse(
            LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(
                kotlinx.coroutines.CancellationException("turn cancelled"),
                0,
            ),
        )
    }

    @Test
    fun contextBudgetKeepsNewestSavedTurnsWithinRemainingTokens() {
        val messages = listOf(
            StoredConversationMessage("u1", "c", "user", "old ".repeat(120), 1),
            StoredConversationMessage("a1", "c", "assistant", "old answer ".repeat(100), 2),
            StoredConversationMessage("u2", "c", "user", "recent question", 3),
            StoredConversationMessage("a2", "c", "assistant", "recent answer", 4),
        )

        val selected = LiteRtContextBudget.fitHistory(
            messages,
            LiteRtContextBudget.estimateTokens("recent question") +
                LiteRtContextBudget.estimateTokens("recent answer") + 12,
        )

        assertTrue(selected.size <= 2)
        assertTrue(selected.last().content == "recent answer")
        assertFalse(selected.any { it.content.startsWith("old") })
    }

    @Test
    fun contextBudgetEstimatesUnicodeWithoutSplittingCodePoints() {
        assertTrue(LiteRtContextBudget.estimateTokens("Bonjour café") > 0)
        assertTrue(LiteRtContextBudget.estimateTokens("你好 🙂") >= 3)
    }

    @Test
    fun contextBudgetNeverRestoresAnOrphanAssistantMessage() {
        val messages = listOf(
            StoredConversationMessage("u1", "c", "user", "question that needs many tokens", 1),
            StoredConversationMessage("a1", "c", "assistant", "short answer", 2),
        )

        val selected = LiteRtContextBudget.fitHistory(
            messages,
            LiteRtContextBudget.estimateTokens("short answer") + 4,
        )

        assertTrue(selected.isEmpty())
    }

    @Test
    fun restoredHistoryDropsCancelledUserTurnWithoutAReply() {
        val messages = listOf(
            StoredConversationMessage("u1", "c", "user", "completed request", 1),
            StoredConversationMessage("a1", "c", "assistant", "completed reply", 2),
            StoredConversationMessage("u2", "c", "user", "cancelled request", 3),
        )

        val selected = LiteRtContextBudget.fitHistory(messages, 1000)

        assertEquals(listOf("completed request", "completed reply"), selected.map { it.content })
    }
}
