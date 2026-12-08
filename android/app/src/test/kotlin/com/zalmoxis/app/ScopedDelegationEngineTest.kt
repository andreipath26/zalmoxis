package com.zalmoxis.app

import com.zalmoxis.app.security.DelegationCapability
import com.zalmoxis.app.security.ScopedDelegationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScopedDelegationEngineTest {

    @Test
    fun `standing grant expires and can be revoked immediately`() {
        val now = 1_700_000_000_000L
        val grant = ScopedDelegationPolicy.authorize(
            capability = DelegationCapability.SUMMARIZE_APPROVED_FOLDERS,
            scopeLabel = "Workspace",
            ttlMillis = 3_600_000L,
            nowMillis = now,
        )

        val validCheck = ScopedDelegationPolicy.check(
            capability = DelegationCapability.SUMMARIZE_APPROVED_FOLDERS,
            grants = listOf(grant),
            nowMillis = now + 60_000L,
        )
        assertTrue(validCheck.allowed)

        val expiredCheck = ScopedDelegationPolicy.check(
            capability = DelegationCapability.SUMMARIZE_APPROVED_FOLDERS,
            grants = listOf(grant),
            nowMillis = now + 3_700_000L,
        )
        assertFalse(expiredCheck.allowed)
        assertTrue(expiredCheck.requiresFreshAuth)

        val revoked = ScopedDelegationPolicy.revoke(listOf(grant), grant.grantId)
        val revokedCheck = ScopedDelegationPolicy.check(
            capability = DelegationCapability.SUMMARIZE_APPROVED_FOLDERS,
            grants = revoked,
            nowMillis = now + 60_000L,
        )
        assertFalse(revokedCheck.allowed)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `high-impact capabilities cannot be issued as standing grants`() {
        ScopedDelegationPolicy.authorize(
            capability = DelegationCapability.MONEY_TRANSFER,
            scopeLabel = "Bank",
            ttlMillis = 3_600_000L,
        )
    }

    @Test
    fun `explicit contact whitelist and spending cap are enforced`() {
        val now = 1_700_000_000_000L
        val contactGrant = ScopedDelegationPolicy.authorize(
            capability = DelegationCapability.SEND_TO_SPECIFIED_CONTACTS,
            scopeLabel = "Trusted Contacts",
            ttlMillis = 3_600_000L,
            targetWhitelist = setOf("alice@example.com"),
            nowMillis = now,
        )
        assertTrue(
            ScopedDelegationPolicy.check(
                DelegationCapability.SEND_TO_SPECIFIED_CONTACTS,
                listOf(contactGrant),
                target = "alice@example.com",
                nowMillis = now + 1000L,
            ).allowed
        )
        assertFalse(
            ScopedDelegationPolicy.check(
                DelegationCapability.SEND_TO_SPECIFIED_CONTACTS,
                listOf(contactGrant),
                target = "stranger@evil.com",
                nowMillis = now + 1000L,
            ).allowed
        )

        val spendGrant = ScopedDelegationPolicy.authorize(
            capability = DelegationCapability.SPENDING_UNDER_CAP,
            scopeLabel = "Micro-purchases",
            ttlMillis = 3_600_000L,
            spendingCapUsd = 25.0,
            nowMillis = now,
        )
        assertTrue(
            ScopedDelegationPolicy.check(
                DelegationCapability.SPENDING_UNDER_CAP,
                listOf(spendGrant),
                amountUsd = 20.0,
                nowMillis = now + 1000L,
            ).allowed
        )
        assertFalse(
            ScopedDelegationPolicy.check(
                DelegationCapability.SPENDING_UNDER_CAP,
                listOf(spendGrant),
                amountUsd = 30.0,
                nowMillis = now + 1000L,
            ).allowed
        )
    }

    @Test
    fun `recordOutcome distinguishes authorization from execution failure`() {
        val failedOutcome = ScopedDelegationPolicy.recordOutcome(
            grantId = "grant-123",
            capability = DelegationCapability.ORGANIZE_LOCAL_NOTES,
            authorized = true,
            executionSucceeded = false,
            outcomeSummary = "Disk write failed",
        )
        assertTrue(failedOutcome.authorized)
        assertFalse(failedOutcome.executionSucceeded)
        assertTrue(failedOutcome.verificationSha256.length == 64)
    }
}
