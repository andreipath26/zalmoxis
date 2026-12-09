package com.zalmoxis.app

import com.zalmoxis.app.proactive.ActiveFocusTracker
import com.zalmoxis.app.proactive.AlertPriority
import com.zalmoxis.app.proactive.BatteryBudgetGate
import com.zalmoxis.app.proactive.KnowledgeGapType
import com.zalmoxis.app.proactive.ProactiveAlert
import com.zalmoxis.app.proactive.ProactivePosture
import com.zalmoxis.app.proactive.ProactiveSettings
import com.zalmoxis.app.proactive.ProperKnowledgeGapDetector
import com.zalmoxis.app.proactive.RelevanceScorer
import com.zalmoxis.app.proactive.SuePulseDecision
import com.zalmoxis.app.proactive.VeronicaEscalationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveEnginePhase3Test {

    private fun sampleCommitment(
        id: String = "c1",
        title: String = "Submit tax filing",
        status: CommitmentStatus = CommitmentStatus.ACTIVE,
        priority: CommitmentPriority = CommitmentPriority.HIGH,
        dueAtMillis: Long? = null,
        conflictWithId: String? = null,
    ) = CommitmentRecord(
        id = id,
        scopeUser = "local_user",
        scopeClient = "personal",
        title = title,
        notes = null,
        status = status,
        priority = priority,
        dueAtMillis = dueAtMillis,
        dueLabel = null,
        snoozedUntilMillis = null,
        sourceType = CommitmentSourceType.EXPLICIT_CHAT,
        sourceRef = null,
        sourceExcerpt = null,
        provenanceSha256 = "0000",
        uncertaintyNote = null,
        conflictWithId = conflictWithId,
        userConfirmed = status != CommitmentStatus.PROPOSED,
        createdAt = 1_000L,
        updatedAt = 1_000L,
        completedAt = null,
        revision = 1,
    )

    @Test
    fun `sentinel dates honor calendar boundaries and leap years`() {
        val sentinel = com.zalmoxis.app.proactive.SentinelWatchWorker
        assertEquals(AlertPriority.CRITICAL, sentinel.filterRelevantObligations(listOf("due" to "2027-01-01"), "2026-12-31").single().priority)
        assertEquals(AlertPriority.CRITICAL, sentinel.filterRelevantObligations(listOf("due" to "2028-03-01"), "2028-02-29").single().priority)
        assertTrue(sentinel.filterRelevantObligations(listOf("invalid" to "2026-02-30"), "2026-02-28").isEmpty())
    }

    @Test
    fun `background reminders exclude unconfirmed snoozed conflicted closed and distant records`() {
        val now = 1_700_000_000_000L
        val due = sampleCommitment(id = "due", dueAtMillis = now + 60_000)
        val candidates = listOf(due,
            due.copy(id = "unconfirmed", userConfirmed = false),
            due.copy(id = "snoozed", status = CommitmentStatus.SNOOZED, snoozedUntilMillis = now + 120_000),
            due.copy(id = "conflict", conflictWithId = "other"),
            due.copy(id = "closed", status = CommitmentStatus.COMPLETED),
            due.copy(id = "distant", dueAtMillis = now + 172_800_000),
            due.copy(id = "undated", dueAtMillis = null))
        assertEquals(listOf("due"), com.zalmoxis.app.proactive.BackgroundCommitmentPolicy.eligible(candidates, now, 0.6).map { it.id })
    }

    @Test
    fun `relevance scorer filters low-priority undated items below threshold`() {
        val now = 1_700_000_000_000L
        val low = sampleCommitment(id = "low", priority = CommitmentPriority.LOW, dueAtMillis = null)
        val urgent = sampleCommitment(id = "urgent", priority = CommitmentPriority.CRITICAL, dueAtMillis = now + 3_600_000L)
        val filtered = RelevanceScorer.filterByThreshold(listOf(low, urgent), threshold = 0.6, nowMillis = now)
        assertEquals(1, filtered.size)
        assertEquals("urgent", filtered.first().first.id)
    }

    @Test
    fun `proper knowledge gap detector catches missing deadline, target, and conflicts`() {
        val items = listOf(
            sampleCommitment(id = "g1", title = "Pay invoice", priority = CommitmentPriority.HIGH, dueAtMillis = null),
            sampleCommitment(id = "g2", title = "Send email", priority = CommitmentPriority.NORMAL, dueAtMillis = 2_000_000L),
            sampleCommitment(id = "g3", title = "Renew license", conflictWithId = "g0"),
        )
        val gaps = ProperKnowledgeGapDetector.detectGaps(items)
        assertTrue(gaps.any { it.commitmentId == "g1" && it.gapType == KnowledgeGapType.MISSING_DEADLINE })
        assertTrue(gaps.any { it.commitmentId == "g2" && it.gapType == KnowledgeGapType.MISSING_TARGET })
        assertTrue(gaps.any { it.commitmentId == "g3" && it.gapType == KnowledgeGapType.UNRESOLVED_CONFLICT })
    }

    @Test
    fun `active focus tracker proposes next step for blocked and waiting commitments`() {
        val items = listOf(
            sampleCommitment(id = "b1", title = "Deploy release", status = CommitmentStatus.BLOCKED),
            sampleCommitment(id = "w1", title = "Vendor reply", status = CommitmentStatus.WAITING),
        )
        val obstacles = ActiveFocusTracker.analyzeObstacles(items)
        assertEquals(2, obstacles.size)
        assertTrue(obstacles[0].suggestedNextStep.contains("blocker"))
        assertTrue(obstacles[1].suggestedNextStep.contains("follow up"))
    }

    @Test
    fun `battery budget gate and veronica escalation enforce quiet hours and battery limits`() {
        val (okLowBat, _) = BatteryBudgetGate.canRunProactivePulse(12, isCharging = false, powerSaveMode = false, thermalTier = ThermalTier.NOMINAL)
        assertFalse(okLowBat)

        val alert = ProactiveAlert("a1", "Overdue", "Pay tax", AlertPriority.CRITICAL, null, null)
        val settings = ProactiveSettings(quietHoursEnabled = true, quietStartHour = 22, quietEndHour = 7)

        val quietTransition = VeronicaEscalationPolicy.evaluate(
            currentPosture = ProactivePosture.MONITORING,
            relevantAlerts = listOf(alert),
            settings = settings,
            currentHourOfDay = 23,
            currentDateIso = "2026-12-08",
            batteryPercent = 80,
            isCharging = false,
            powerSaveMode = false,
            thermalTier = ThermalTier.NOMINAL,
        )
        assertEquals(SuePulseDecision.DELAY, quietTransition.decision)

        val activeTransition = VeronicaEscalationPolicy.evaluate(
            currentPosture = ProactivePosture.MONITORING,
            relevantAlerts = listOf(alert),
            settings = settings,
            currentHourOfDay = 10,
            currentDateIso = "2026-12-08",
            batteryPercent = 80,
            isCharging = false,
            powerSaveMode = false,
            thermalTier = ThermalTier.NOMINAL,
        )
        assertEquals(SuePulseDecision.ACT, activeTransition.decision)
        assertEquals(ProactivePosture.ESCALATED, activeTransition.to)
    }
}
