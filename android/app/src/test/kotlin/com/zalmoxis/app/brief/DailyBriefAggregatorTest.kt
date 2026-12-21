package com.zalmoxis.app.brief

import com.zalmoxis.app.CommitmentPriority
import com.zalmoxis.app.CommitmentRecord
import com.zalmoxis.app.CommitmentSourceType
import com.zalmoxis.app.CommitmentStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class DailyBriefAggregatorTest {
    private val zone = ZoneId.of("UTC")
    private val now = 1_700_020_800_000L // 2023-11-15T00:00:00Z

    @Test
    fun `always emits deterministic sections in contract order`() {
        val brief = DailyBriefAggregator.build(DailyBriefSnapshot(), now, zone)
        assertEquals(
            listOf("Commitments", "Needs approval", "Failed jobs", "Research updates", "Knowledge updates", "Activity"),
            brief.sections.map { it.title },
        )
        assertEquals(0, brief.summary.totalItems)
    }

    @Test
    fun `explains overdue blocked and pending approval items`() {
        val commitment = commitment("c-overdue", "Send contract", CommitmentStatus.BLOCKED, CommitmentPriority.HIGH, now - 60_000)
        val brief = DailyBriefAggregator.build(
            DailyBriefSnapshot(
                commitments = listOf(commitment),
                pendingApprovals = listOf(BriefPendingApproval("a1", "Send contract", "client@example.com", now - 10_000)),
            ),
            now,
            zone,
        )
        val items = brief.items
        assertTrue(items.first { it.id == "commitment:c-overdue" }.reasons.map { it.code }.containsAll(listOf("overdue", "blocked")))
        assertEquals("pending_approval", items.first { it.id == "approval:a1" }.reasons.single().code)
        assertEquals(1, brief.summary.urgentItems)
    }

    @Test
    fun `filters windowed updates and failed jobs while retaining open commitments`() {
        val old = now - 3 * 24 * 60 * 60 * 1000L
        val brief = DailyBriefAggregator.build(
            DailyBriefSnapshot(
                commitments = listOf(commitment("c1", "Prepare report", CommitmentStatus.ACTIVE, CommitmentPriority.NORMAL, null)),
                failedJobs = listOf(
                    BriefFailedJob("old", "Old job", "boom", old, true),
                    BriefFailedJob("new", "New job", "boom", now - 1_000, true),
                ),
                researchUpdates = listOf(BriefResearchUpdate("old-r", "Old", "", old, "github")),
                knowledgeUpdates = listOf(BriefKnowledgeUpdate("new-k", "New", "Imported", now - 1_000, "local")),
            ),
            now,
            zone,
        )
        assertTrue(brief.items.any { it.id == "commitment:c1" })
        assertTrue(brief.items.none { it.id == "job:old" || it.id == "research:old-r" })
        assertEquals(1, brief.summary.failedJobCount)
        assertEquals(1, brief.summary.updateCount)
    }

    @Test
    fun `sorts by severity then newest then id and removes duplicate ids`() {
        val snapshot = DailyBriefSnapshot(
            activityEvents = listOf(
                BriefActivityEvent("b", "B", "", now - 1, "test", BriefSeverity.INFO),
                BriefActivityEvent("a", "A", "", now - 2, "test", BriefSeverity.INFO),
                BriefActivityEvent("b", "duplicate", "", now, "test", BriefSeverity.CRITICAL),
            )
        )
        val items = DailyBriefAggregator.build(snapshot, now, zone).sections.last().items
        assertEquals(listOf("activity:b", "activity:a"), items.map { it.id })
        assertEquals("duplicate", items.first().title)
    }

    private fun commitment(
        id: String,
        title: String,
        status: CommitmentStatus,
        priority: CommitmentPriority,
        dueAt: Long?,
    ) = CommitmentRecord(
        id = id, scopeUser = "user", scopeClient = "", title = title, notes = null, status = status,
        priority = priority, dueAtMillis = dueAt, dueLabel = null, snoozedUntilMillis = null,
        sourceType = CommitmentSourceType.MANUAL_TODAY, sourceRef = null, sourceExcerpt = null,
        provenanceSha256 = "sha", uncertaintyNote = null, conflictWithId = null, userConfirmed = true,
        createdAt = now - 10_000, updatedAt = now - 5_000, completedAt = null, revision = 1,
    )
}
