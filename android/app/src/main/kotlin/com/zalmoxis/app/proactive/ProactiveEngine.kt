package com.zalmoxis.app.proactive

import com.zalmoxis.app.CommitmentPriority
import com.zalmoxis.app.CommitmentRecord
import com.zalmoxis.app.CommitmentStatus
import com.zalmoxis.app.ThermalTier
import java.util.Locale

enum class SuePulseDecision {
    ACT,
    DELAY,
    NON_ACTION,
}

data class PostureTransition(
    val from: ProactivePosture,
    val to: ProactivePosture,
    val decision: SuePulseDecision,
    val reason: String,
)

enum class KnowledgeGapType(val label: String) {
    MISSING_DEADLINE("Missing deadline"),
    UNRESOLVED_CONFLICT("Unresolved conflict"),
    MISSING_TARGET("Missing recipient or target"),
    UNCONFIRMED_PROPOSAL("Needs confirmation"),
}

data class KnowledgeGapPrompt(
    val commitmentId: String,
    val commitmentTitle: String,
    val gapType: KnowledgeGapType,
    val question: String,
)

data class ObstacleProposal(
    val commitmentId: String,
    val title: String,
    val status: CommitmentStatus,
    val suggestedNextStep: String,
)

object RelevanceScorer {
    fun scoreCommitment(record: CommitmentRecord, nowMillis: Long = System.currentTimeMillis()): Double {
        if (!record.status.isOpen) return 0.0
        var score = when (record.priority) {
            CommitmentPriority.CRITICAL -> 0.55
            CommitmentPriority.HIGH -> 0.40
            CommitmentPriority.NORMAL -> 0.25
            CommitmentPriority.LOW -> 0.10
        }
        val dueMs = record.dueAtMillis
        if (dueMs != null) {
            val hoursUntilDue = (dueMs - nowMillis) / 3_600_000.0
            score += when {
                hoursUntilDue <= 0.0 -> 0.45
                hoursUntilDue <= 24.0 -> 0.35
                hoursUntilDue <= 48.0 -> 0.25
                hoursUntilDue <= 168.0 -> 0.10
                else -> 0.0
            }
        }
        if (record.conflictWithId != null || record.status == CommitmentStatus.BLOCKED) {
            score += 0.20
        }
        return score.coerceIn(0.0, 1.0)
    }

    fun filterByThreshold(
        records: List<CommitmentRecord>,
        threshold: Double = 0.6,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<Pair<CommitmentRecord, Double>> {
        return records.map { it to scoreCommitment(it, nowMillis) }
            .filter { (_, score) -> score >= threshold }
            .sortedByDescending { it.second }
    }
}

object ProperKnowledgeGapDetector {
    private val ACTION_NEEDING_TARGET = listOf("email", "send", "call", "pay", "transfer", "reply", "message")

    fun detectGaps(records: List<CommitmentRecord>): List<KnowledgeGapPrompt> {
        val gaps = mutableListOf<KnowledgeGapPrompt>()
        for (c in records.filter { it.status.isOpen }) {
            if (c.conflictWithId != null) {
                gaps.add(
                    KnowledgeGapPrompt(
                        commitmentId = c.id,
                        commitmentTitle = c.title,
                        gapType = KnowledgeGapType.UNRESOLVED_CONFLICT,
                        question = "Resolve conflict with existing commitment before acting on '${c.title}'.",
                    )
                )
                continue
            }
            if (c.status == CommitmentStatus.PROPOSED) {
                gaps.add(
                    KnowledgeGapPrompt(
                        commitmentId = c.id,
                        commitmentTitle = c.title,
                        gapType = KnowledgeGapType.UNCONFIRMED_PROPOSAL,
                        question = "Confirm whether '${c.title}' should be tracked in Today.",
                    )
                )
                continue
            }
            if (c.dueAtMillis == null && (c.priority == CommitmentPriority.HIGH || c.priority == CommitmentPriority.CRITICAL)) {
                gaps.add(
                    KnowledgeGapPrompt(
                        commitmentId = c.id,
                        commitmentTitle = c.title,
                        gapType = KnowledgeGapType.MISSING_DEADLINE,
                        question = "When is '${c.title}' due? Adding a deadline enables timely reminders.",
                    )
                )
            }
            val lower = c.title.lowercase(Locale.US)
            val needsTarget = ACTION_NEEDING_TARGET.any { lower.contains(it) }
            if (needsTarget && c.title.split(Regex("\\s+")).size <= 3 && !c.title.contains("@")) {
                gaps.add(
                    KnowledgeGapPrompt(
                        commitmentId = c.id,
                        commitmentTitle = c.title,
                        gapType = KnowledgeGapType.MISSING_TARGET,
                        question = "Who or where is '${c.title}' directed to?",
                    )
                )
            }
        }
        return gaps
    }
}

object ActiveFocusTracker {
    fun analyzeObstacles(records: List<CommitmentRecord>): List<ObstacleProposal> {
        return records.filter {
            it.status == CommitmentStatus.BLOCKED || it.status == CommitmentStatus.WAITING
        }.map { c ->
            val step = when (c.status) {
                CommitmentStatus.BLOCKED -> "Identify blocker for '${c.title}' or break into a smaller offline task."
                CommitmentStatus.WAITING -> "Check status / follow up on '${c.title}'."
                else -> "Review '${c.title}'."
            }
            ObstacleProposal(
                commitmentId = c.id,
                title = c.title,
                status = c.status,
                suggestedNextStep = step,
            )
        }
    }
}

object BatteryBudgetGate {
    fun canRunProactivePulse(
        batteryPercent: Int?,
        isCharging: Boolean,
        powerSaveMode: Boolean,
        thermalTier: ThermalTier,
    ): Pair<Boolean, String> {
        if (thermalTier == ThermalTier.CRITICAL) {
            return false to "Paused: device thermal status is critical."
        }
        if (powerSaveMode && !isCharging) {
            return false to "Delayed: Battery Saver is active."
        }
        if (batteryPercent != null && batteryPercent <= 15 && !isCharging) {
            return false to "Paused: battery at $batteryPercent% (proactivity must earn its battery budget)."
        }
        return true to "Allowed within battery & thermal budget."
    }
}

object VeronicaEscalationPolicy {
    fun evaluate(
        currentPosture: ProactivePosture,
        relevantAlerts: List<ProactiveAlert>,
        settings: ProactiveSettings,
        currentHourOfDay: Int,
        currentDateIso: String,
        batteryPercent: Int?,
        isCharging: Boolean,
        powerSaveMode: Boolean,
        thermalTier: ThermalTier,
    ): PostureTransition {
        val (batteryOk, batteryReason) = BatteryBudgetGate.canRunProactivePulse(
            batteryPercent, isCharging, powerSaveMode, thermalTier
        )
        if (!batteryOk) {
            return PostureTransition(
                from = currentPosture,
                to = ProactivePosture.PASSIVE,
                decision = SuePulseDecision.DELAY,
                reason = batteryReason,
            )
        }

        if (relevantAlerts.isEmpty()) {
            return PostureTransition(
                from = currentPosture,
                to = ProactivePosture.MONITORING,
                decision = SuePulseDecision.NON_ACTION,
                reason = "No commitments exceeded relevance threshold (${settings.relevanceThreshold}).",
            )
        }

        val (dispatchOk, policyReason) = ProactivePolicy.shouldDispatchNotification(
            settings, currentHourOfDay, currentDateIso
        )
        if (!dispatchOk) {
            return PostureTransition(
                from = currentPosture,
                to = ProactivePosture.MONITORING,
                decision = SuePulseDecision.DELAY,
                reason = policyReason,
            )
        }

        val hasCritical = relevantAlerts.any { it.priority == AlertPriority.CRITICAL }
        return if (hasCritical) {
            PostureTransition(
                from = currentPosture,
                to = ProactivePosture.ESCALATED,
                decision = SuePulseDecision.ACT,
                reason = "Veronica escalation: ${relevantAlerts.count { it.priority == AlertPriority.CRITICAL }} critical alert(s).",
            )
        } else {
            PostureTransition(
                from = currentPosture,
                to = ProactivePosture.ACTIVE,
                decision = SuePulseDecision.ACT,
                reason = "Surfaced ${relevantAlerts.size} relevant proactive alert(s).",
            )
        }
    }
}
