package com.zalmoxis.app.proactive

import com.zalmoxis.app.CommitmentRecord
import com.zalmoxis.app.CommitmentStatus

internal object BackgroundCommitmentPolicy {
    fun eligible(records: List<CommitmentRecord>, now: Long, threshold: Double): List<CommitmentRecord> =
        records.filter {
            it.userConfirmed && it.status in setOf(CommitmentStatus.ACTIVE, CommitmentStatus.WAITING, CommitmentStatus.BLOCKED, CommitmentStatus.SNOOZED) &&
                it.conflictWithId == null && (it.snoozedUntilMillis ?: Long.MIN_VALUE) <= now &&
                it.dueAtMillis?.let { due -> due <= now + 86_400_000L } == true
        }.filter { RelevanceScorer.scoreCommitment(it, now) >= threshold.coerceIn(0.0, 1.0) }
            .sortedByDescending { RelevanceScorer.scoreCommitment(it, now) }
}
