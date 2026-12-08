package com.zalmoxis.app

import com.zalmoxis.app.bridge.NectarLinkCryptoPolicy
import com.zalmoxis.app.platform.FederatedRecord
import com.zalmoxis.app.platform.FederationSyncClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetitorParityFinalTest {

    @Test
    fun `brain dump splits messy multi-task input into structured commitments`() {
        val proposals = CommitmentEngine.parseBrainDump(
            "brain dump: call mom, pay electric bill tomorrow, review Q4 deck"
        )
        assertEquals(3, proposals.size)
        assertTrue(proposals.any { it.title.contains("call mom", ignoreCase = true) })
        assertTrue(proposals.any { it.title.contains("pay electric bill", ignoreCase = true) })
        assertTrue(proposals.any { it.title.contains("review Q4 deck", ignoreCase = true) })
    }

    @Test
    fun `focus time planner allocates non-overlapping daily blocks`() {
        val now = 1_700_000_000_000L
        val records = listOf(
            CommitmentRecord(
                id = "c1", scopeUser = "u", scopeClient = "c", title = "Ship release",
                notes = null, status = CommitmentStatus.ACTIVE, priority = CommitmentPriority.CRITICAL,
                dueAtMillis = now + 3_600_000L, dueLabel = "Today", snoozedUntilMillis = null,
                sourceType = CommitmentSourceType.EXPLICIT_CHAT, sourceRef = null, sourceExcerpt = null,
                provenanceSha256 = "00", uncertaintyNote = null, conflictWithId = null,
                userConfirmed = true, createdAt = now, updatedAt = now, completedAt = null, revision = 1,
            ),
            CommitmentRecord(
                id = "c2", scopeUser = "u", scopeClient = "c", title = "Reply to vendor",
                notes = null, status = CommitmentStatus.ACTIVE, priority = CommitmentPriority.NORMAL,
                dueAtMillis = null, dueLabel = null, snoozedUntilMillis = null,
                sourceType = CommitmentSourceType.EXPLICIT_CHAT, sourceRef = null, sourceExcerpt = null,
                provenanceSha256 = "00", uncertaintyNote = null, conflictWithId = null,
                userConfirmed = true, createdAt = now, updatedAt = now, completedAt = null, revision = 1,
            ),
        )
        val ranked = CommitmentEngine.rankForToday(records, now)
        val blocks = FocusTimePlanner.planDay(ranked, startHour = 9, endHour = 12, blockMinutes = 45, breakMinutes = 15)
        assertEquals(2, blocks.size)
        assertEquals("09:00–09:45", blocks[0].timeRangeLabel)
        assertEquals("10:00–10:45", blocks[1].timeRangeLabel)
    }

    @Test
    fun `public web content parser strips scripts and extracts title`() {
        val html = """
            <html><head><title>Zalmoxis Benchmarks</title><script>alert(1)</script></head>
            <body><h1>Results</h1><p>Local inference &amp; privacy.</p></body></html>
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val res = NativeResearch.parsePublicWebContent("https://example.com/bench", html)
        assertEquals("Zalmoxis Benchmarks", res.title)
        assertTrue(res.text.contains("Local inference & privacy."))
        assertTrue(!res.text.contains("alert(1)"))
    }

    @Test
    fun `federation sync client encrypts delta envelope with nectarlink aes-gcm`() {
        val local = listOf(FederatedRecord("n1", 2, 2000L, "sha2"))
        val remote = listOf(FederatedRecord("n1", 1, 1000L, "sha1"))
        val env = FederationSyncClient.buildEncryptedDeltaEnvelope(local, remote, "shared-secret")
        val decrypted = NectarLinkCryptoPolicy.decrypt(env, NectarLinkCryptoPolicy.deriveSharedKey("shared-secret"))
        assertTrue(decrypted.contains("n1|2|2000|sha2"))
    }
}
