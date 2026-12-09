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
}
