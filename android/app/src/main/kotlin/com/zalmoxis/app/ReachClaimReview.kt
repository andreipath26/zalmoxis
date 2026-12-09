package com.zalmoxis.app

import android.content.Context
import org.json.JSONObject

/** User review state is separate from source provenance and never changes imported content. */
internal enum class ClaimReviewDecision(val value: String) {
    PENDING("pending"),
    CONFIRMED("confirmed"),
    DISMISSED("dismissed");

    companion object {
        fun fromValue(value: String?): ClaimReviewDecision =
            values().firstOrNull { it.value == value } ?: PENDING
    }
}

internal data class ClaimReviewRecord(
    val sourceId: String,
    val sourceSha256: String,
    val statement: String,
    val decision: ClaimReviewDecision,
    val recordedAtMillis: Long,
)

internal object ReachClaimReview {
    private fun prefs(context: Context) =
        context.getSharedPreferences("reach_claim_review_v1", Context.MODE_PRIVATE)

    /** Stable key includes the source digest so a changed source becomes a fresh observation. */
    internal fun key(sourceId: String, sourceSha256: String, statement: String): String =
        "review_" + ReachPersistence.hash("$sourceId\n$sourceSha256\n$statement")

    internal fun shouldShowInNeedsReview(decision: ClaimReviewDecision): Boolean =
        decision == ClaimReviewDecision.PENDING

    fun decision(context: Context, observation: ReachClaimIndex.Observation): ClaimReviewDecision {
        val raw = prefs(context).getString(key(observation.sourceId, observation.sha, observation.statement), null)
            ?: return ClaimReviewDecision.PENDING
        return runCatching { ClaimReviewDecision.fromValue(JSONObject(raw).optString("decision")) }
            .getOrDefault(ClaimReviewDecision.PENDING)
    }

    fun records(context: Context): List<ClaimReviewRecord> = prefs(context).all.entries.mapNotNull { (key, raw) ->
        if (!key.startsWith("review_") || raw !is String) return@mapNotNull null
        runCatching {
            val value = JSONObject(raw)
            ClaimReviewRecord(
                sourceId = value.getString("source_id"),
                sourceSha256 = value.getString("source_sha256"),
                statement = value.getString("statement"),
                decision = ClaimReviewDecision.fromValue(value.optString("decision")),
                recordedAtMillis = value.optLong("recorded_at", 0L),
            )
        }.getOrNull()
    }.sortedByDescending { it.recordedAtMillis }

    /** Persist an explicit user decision against the exact captured source version and observation. */
    @Synchronized
    fun setDecision(
        context: Context,
        sourceId: String,
        sourceSha256: String,
        statement: String,
        decision: ClaimReviewDecision,
    ): Boolean {
        require(decision != ClaimReviewDecision.PENDING)
        require(statement.length in 1..300)
        require(sourceSha256.matches(Regex("[a-fA-F0-9]{64}")))
        require(LocalKnowledgeVault.list(context).any { it.id == sourceId && it.sha256.equals(sourceSha256, true) }) {
            "The original source version is no longer available."
        }
        val value = JSONObject()
            .put("source_id", sourceId)
            .put("source_sha256", sourceSha256)
            .put("statement", statement)
            .put("decision", decision.value)
            .put("recorded_at", System.currentTimeMillis())
        return prefs(context).edit()
            .putString(key(sourceId, sourceSha256, statement), value.toString())
            .commit()
    }

    /** Reopen without deleting provenance or rewriting the observation. */
    @Synchronized
    fun reopen(context: Context, sourceId: String, sourceSha256: String, statement: String): Boolean =
        prefs(context).edit().remove(key(sourceId, sourceSha256, statement)).commit()
}
