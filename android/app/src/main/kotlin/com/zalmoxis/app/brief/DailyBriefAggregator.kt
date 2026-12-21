package com.zalmoxis.app.brief

import com.zalmoxis.app.CommitmentRecord
import com.zalmoxis.app.CommitmentStatus
import java.time.Instant
import java.time.ZoneId

/**
 * Builds the Daily Brief without model calls, wall-clock reads or nondeterministic collection order.
 * Repositories provide a snapshot; this class only projects it into explainable sections.
 */
object DailyBriefAggregator {

    fun build(
        snapshot: DailyBriefSnapshot,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        lookbackDays: Long = 1,
    ): DailyBrief {
        require(lookbackDays >= 0) { "lookbackDays must not be negative" }
        val now = Instant.ofEpochMilli(nowMillis)
        val start = now.atZone(zoneId).toLocalDate().minusDays(lookbackDays)
            .atStartOfDay(zoneId).toInstant().toEpochMilli()
        val sections = listOf(
            DailyBriefSection(BriefSectionKey.COMMITMENTS, BriefSectionKey.COMMITMENTS.title, commitmentItems(snapshot.commitments, nowMillis, zoneId)),
            DailyBriefSection(BriefSectionKey.APPROVALS, BriefSectionKey.APPROVALS.title, approvalItems(snapshot.pendingApprovals, nowMillis)),
            DailyBriefSection(BriefSectionKey.FAILED_JOBS, BriefSectionKey.FAILED_JOBS.title, failedJobItems(snapshot.failedJobs, start, nowMillis)),
            DailyBriefSection(BriefSectionKey.RESEARCH, BriefSectionKey.RESEARCH.title, researchItems(snapshot.researchUpdates, start, nowMillis)),
            DailyBriefSection(BriefSectionKey.KNOWLEDGE, BriefSectionKey.KNOWLEDGE.title, knowledgeItems(snapshot.knowledgeUpdates, start, nowMillis)),
            DailyBriefSection(BriefSectionKey.ACTIVITY, BriefSectionKey.ACTIVITY.title, activityItems(snapshot.activityEvents, start, nowMillis)),
        )
        val items = sections.flatMap { it.items }
        return DailyBrief(
            generatedAtMillis = nowMillis,
            windowStartMillis = start,
            windowEndMillis = nowMillis,
            sections = sections,
            summary = DailyBriefSummary(
                totalItems = items.size,
                urgentItems = items.count { it.severity.weight >= BriefSeverity.HIGH.weight },
                pendingApprovalCount = sections.first { it.key == BriefSectionKey.APPROVALS }.items.size,
                failedJobCount = sections.first { it.key == BriefSectionKey.FAILED_JOBS }.items.size,
                updateCount = sections.filter { it.key == BriefSectionKey.RESEARCH || it.key == BriefSectionKey.KNOWLEDGE }
                    .sumOf { it.items.size },
            ),
        )
    }

    private fun commitmentItems(
        commitments: List<CommitmentRecord>,
        nowMillis: Long,
        zoneId: ZoneId,
    ): List<DailyBriefItem> = commitments
        .asSequence()
        .filter { it.status.isOpen }
        .map { commitment -> commitmentItem(commitment, nowMillis, zoneId) }
        .toList()
        .stableSort()

    private fun commitmentItem(commitment: CommitmentRecord, nowMillis: Long, zoneId: ZoneId): DailyBriefItem {
        val due = commitment.dueAtMillis
        val localToday = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val dueDate = due?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
        val overdue = due != null && due < nowMillis
        val dueToday = dueDate == localToday
        val reasons = buildList {
            if (overdue) add(BriefReason("overdue", "Overdue", "Its due time has passed.", listOf(commitment.id)))
            else if (dueToday) add(BriefReason("due_today", "Due today", "Its due date is today.", listOf(commitment.id)))
            if (commitment.status == CommitmentStatus.BLOCKED) {
                add(BriefReason("blocked", "Blocked", "It cannot progress until its blocker is resolved.", listOf(commitment.id)))
            }
            if (commitment.status == CommitmentStatus.WAITING) {
                add(BriefReason("waiting", "Waiting", "It is waiting for an external response or event.", listOf(commitment.id)))
            }
            if (commitment.status == CommitmentStatus.PROPOSED) {
                add(BriefReason("unconfirmed", "Needs confirmation", "It was captured as a proposal and is not confirmed yet.", listOf(commitment.id)))
            }
            if (isEmpty()) add(BriefReason("open_commitment", "Open commitment", "It remains active and has not been completed.", listOf(commitment.id)))
        }
        val severity = when {
            overdue || commitment.priority.weight >= 4 -> BriefSeverity.CRITICAL
            dueToday || commitment.status == CommitmentStatus.BLOCKED -> BriefSeverity.HIGH
            commitment.priority.weight >= 3 || commitment.status == CommitmentStatus.WAITING -> BriefSeverity.MEDIUM
            else -> BriefSeverity.INFO
        }
        val detail = listOfNotNull(
            commitment.notes?.takeIf { it.isNotBlank() },
            commitment.dueLabel?.takeIf { it.isNotBlank() },
            commitment.status.label,
        ).joinToString(" · ")
        return DailyBriefItem(
            id = "commitment:${commitment.id}",
            kind = BriefItemKind.COMMITMENT,
            title = commitment.title,
            detail = detail,
            actionLabel = when {
                overdue || dueToday -> "Review commitment"
                commitment.status == CommitmentStatus.BLOCKED -> "Resolve blocker"
                commitment.status == CommitmentStatus.WAITING -> "Follow up"
                commitment.status == CommitmentStatus.PROPOSED -> "Confirm commitment"
                else -> "Open commitment"
            },
            severity = severity,
            occurredAtMillis = commitment.updatedAt,
            reasons = reasons,
        )
    }

    private fun approvalItems(approvals: List<BriefPendingApproval>, nowMillis: Long): List<DailyBriefItem> = approvals
        .asSequence()
        .map { approval ->
            val expiredSoon = approval.expiresAtMillis?.let { it > nowMillis && it - nowMillis <= 24 * HOUR_MS } == true
            DailyBriefItem(
                id = "approval:${approval.id}",
                kind = BriefItemKind.APPROVAL,
                title = approval.action,
                detail = "${approval.target} · ${approval.riskLabel}",
                actionLabel = "Review approval",
                severity = if (expiredSoon) BriefSeverity.HIGH else BriefSeverity.MEDIUM,
                occurredAtMillis = approval.requestedAtMillis,
                reasons = listOf(
                    BriefReason("pending_approval", "Approval required", "The action is prepared but has not been authorised.", listOf(approval.id))
                ) + if (expiredSoon) listOf(BriefReason("approval_expiring", "Expiring soon", "The approval expires within 24 hours.", listOf(approval.id))) else emptyList(),
            )
        }
        .toList()
        .stableSort()

    private fun failedJobItems(jobs: List<BriefFailedJob>, start: Long, now: Long): List<DailyBriefItem> = jobs
        .asSequence()
        .filter { it.failedAtMillis in start..now }
        .map { job ->
            DailyBriefItem(
                id = "job:${job.id}",
                kind = BriefItemKind.FAILED_JOB,
                title = job.name,
                detail = job.error,
                actionLabel = if (job.retryable) "Retry job" else "Inspect job",
                severity = BriefSeverity.HIGH,
                occurredAtMillis = job.failedAtMillis,
                reasons = listOf(
                    BriefReason("job_failed", "Job failed", "The last run ended with an error${if (job.retryable) " and can be retried" else " and is not marked retryable"}.", listOfNotNull(job.id, job.runId))
                ),
            )
        }
        .toList()
        .stableSort()

    private fun researchItems(updates: List<BriefResearchUpdate>, start: Long, now: Long): List<DailyBriefItem> = updates
        .asSequence()
        .filter { it.updatedAtMillis in start..now }
        .map { update ->
            DailyBriefItem(
                id = "research:${update.id}", kind = BriefItemKind.RESEARCH_UPDATE, title = update.title,
                detail = listOfNotNull(update.summary.takeIf { it.isNotBlank() }, "${update.citationCount} citation(s)").joinToString(" · "),
                actionLabel = "Review research", severity = BriefSeverity.INFO, occurredAtMillis = update.updatedAtMillis,
                reasons = listOf(BriefReason("research_updated", "Research updated", "A tracked research source produced a new or changed result.", listOf(update.id))),
            )
        }.toList().stableSort()

    private fun knowledgeItems(updates: List<BriefKnowledgeUpdate>, start: Long, now: Long): List<DailyBriefItem> = updates
        .asSequence()
        .filter { it.updatedAtMillis in start..now }
        .map { update ->
            val confidence = update.confidence?.let { " · confidence ${"%.2f".format(java.util.Locale.ROOT, it)}" }.orEmpty()
            DailyBriefItem(
                id = "knowledge:${update.id}", kind = BriefItemKind.KNOWLEDGE_UPDATE, title = update.title,
                detail = update.summary + confidence, actionLabel = "Review knowledge", severity = BriefSeverity.INFO,
                occurredAtMillis = update.updatedAtMillis,
                reasons = listOf(BriefReason("knowledge_updated", "Knowledge updated", "A local knowledge source was added or changed.", listOf(update.id))),
            )
        }.toList().stableSort()

    private fun activityItems(events: List<BriefActivityEvent>, start: Long, now: Long): List<DailyBriefItem> = events
        .asSequence()
        .filter { it.occurredAtMillis in start..now }
        .map { event ->
            DailyBriefItem(
                id = "activity:${event.id}", kind = BriefItemKind.ACTIVITY, title = event.title, detail = event.detail,
                actionLabel = "Open activity", severity = event.severity, occurredAtMillis = event.occurredAtMillis,
                reasons = listOf(BriefReason("recent_activity", "Recent activity", "This event occurred within the brief window.", listOf(event.id))),
            )
        }.toList().stableSort()

    private fun List<DailyBriefItem>.stableSort(): List<DailyBriefItem> = this
        .sortedWith(compareByDescending<DailyBriefItem> { it.severity.weight }.thenByDescending { it.occurredAtMillis }.thenBy { it.id })
        .distinctBy { it.id }

    private const val HOUR_MS = 60L * 60L * 1000L
}
