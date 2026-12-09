package com.zalmoxis.app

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
    fun doesNotRetryOtherFailures() {
        assertFalse(
            LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(
                IllegalStateException("Status Code: 13. Message: GPU invocation failed."),
                0,
            ),
        )
        assertFalse(
            LiteRtTaskRecoveryPolicy.shouldRetryWithFreshConversation(
                IllegalStateException("Status Code: 8. Message: context exhausted"),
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
}
