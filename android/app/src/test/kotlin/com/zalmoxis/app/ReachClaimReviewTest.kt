package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReachClaimReviewTest {
    @Test
    fun onlyPendingObservationsRemainInNeedsReview() {
        assertTrue(ReachClaimReview.shouldShowInNeedsReview(ClaimReviewDecision.PENDING))
        assertFalse(ReachClaimReview.shouldShowInNeedsReview(ClaimReviewDecision.CONFIRMED))
        assertFalse(ReachClaimReview.shouldShowInNeedsReview(ClaimReviewDecision.DISMISSED))
    }

    @Test
    fun decisionParserDefaultsUnknownValuesToPending() {
        assertEquals(ClaimReviewDecision.CONFIRMED, ClaimReviewDecision.fromValue("confirmed"))
        assertEquals(ClaimReviewDecision.DISMISSED, ClaimReviewDecision.fromValue("dismissed"))
        assertEquals(ClaimReviewDecision.PENDING, ClaimReviewDecision.fromValue("future-value"))
        assertEquals(ClaimReviewDecision.PENDING, ClaimReviewDecision.fromValue(null))
    }

    @Test
    fun storageKeyIsStableAndBoundToSourceVersionAndStatement() {
        val key = ReachClaimReview.key("source-1", "a".repeat(64), "observed statement")
        assertEquals(key, ReachClaimReview.key("source-1", "a".repeat(64), "observed statement"))
        assertNotEquals(key, ReachClaimReview.key("source-2", "a".repeat(64), "observed statement"))
        assertNotEquals(key, ReachClaimReview.key("source-1", "b".repeat(64), "observed statement"))
        assertNotEquals(key, ReachClaimReview.key("source-1", "a".repeat(64), "different statement"))
    }
}
