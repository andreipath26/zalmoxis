package com.zalmoxis.app.ui

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import com.zalmoxis.app.security.ActionPreviewRequest
import com.zalmoxis.app.security.ConsequentialActionType
import java.util.UUID

/**
 * Durable, app-private inbox for user-requested actions awaiting an explicit review.
 * It stores previews only; no action is executed by enqueueing a request.
 */
internal data class TodayPendingApproval(
    val id: String,
    val commitmentId: String,
    val request: ActionPreviewRequest,
    val createdAtMillis: Long,
    val triggerAtMillis: Long? = null,
    val recipientEmail: String? = null,
)

internal class TodayApprovalInbox(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun listPending(): List<TodayPendingApproval> = synchronized(lock) {
        val array = runCatching { JSONArray(preferences.getString(KEY_ITEMS, "[]") ?: "[]") }
            .getOrElse { JSONArray() }
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                parse(item)?.let(::add)
            }
        }.sortedByDescending { it.createdAtMillis }
    }

    fun enqueue(
        commitmentId: String,
        request: ActionPreviewRequest,
        triggerAtMillis: Long? = null,
        recipientEmail: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): TodayPendingApproval = synchronized(lock) {
        val existing = listPending()
        require(existing.size < MAX_PENDING) { "Too many pending approvals. Review or dismiss one first." }
        val row = TodayPendingApproval(
            id = "approval-${UUID.randomUUID()}",
            commitmentId = commitmentId,
            request = request,
            createdAtMillis = nowMillis,
            triggerAtMillis = triggerAtMillis,
            recipientEmail = recipientEmail,
        )
        val next = JSONArray().apply {
            existing.forEach { put(encode(it)) }
            put(encode(row))
        }
        check(preferences.edit().putString(KEY_ITEMS, next.toString()).commit()) {
            "Could not save this approval request."
        }
        row
    }

    fun remove(id: String): Boolean = synchronized(lock) {
        val existing = listPending()
        val nextRows = existing.filterNot { it.id == id }
        if (nextRows.size == existing.size) return@synchronized false
        val next = JSONArray().apply { nextRows.forEach { put(encode(it)) } }
        preferences.edit().putString(KEY_ITEMS, next.toString()).commit()
    }

    private fun encode(item: TodayPendingApproval): JSONObject = JSONObject()
        .put("id", item.id)
        .put("commitmentId", item.commitmentId)
        .put("createdAtMillis", item.createdAtMillis)
        .put("triggerAtMillis", item.triggerAtMillis)
        .put("recipientEmail", item.recipientEmail)
        .put("actionType", item.request.actionType.name)
        .put("title", item.request.title)
        .put("destination", item.request.destination)
        .put("payloadSummary", item.request.payloadSummary)
        .put("scopeDescription", item.request.scopeDescription)
        .put("expectedEffect", item.request.expectedEffect)
        .put("undoOrCompensatingAction", item.request.undoOrCompensatingAction)
        .put("requestedAmount", item.request.requestedAmount)
        .put("sourceRef", item.request.sourceRef)

    private fun parse(row: JSONObject): TodayPendingApproval? = runCatching {
        val type = ConsequentialActionType.valueOf(row.getString("actionType"))
        val request = ActionPreviewRequest(
            actionType = type,
            title = row.getString("title"),
            destination = row.getString("destination"),
            payloadSummary = row.getString("payloadSummary"),
            scopeDescription = row.getString("scopeDescription"),
            expectedEffect = row.getString("expectedEffect"),
            undoOrCompensatingAction = row.getString("undoOrCompensatingAction"),
            requestedAmount = if (row.isNull("requestedAmount")) null else row.getDouble("requestedAmount"),
            sourceRef = if (row.isNull("sourceRef")) null else row.getString("sourceRef"),
        )
        TodayPendingApproval(
            id = row.getString("id"),
            commitmentId = row.getString("commitmentId"),
            request = request,
            createdAtMillis = row.getLong("createdAtMillis"),
            triggerAtMillis = if (row.isNull("triggerAtMillis")) null else row.getLong("triggerAtMillis"),
            recipientEmail = if (row.isNull("recipientEmail")) null else row.getString("recipientEmail"),
        )
    }.getOrNull()

    private companion object {
        const val PREFERENCES = "zalmoxis_today_approval_inbox"
        const val KEY_ITEMS = "pending"
        const val MAX_PENDING = 50
        val lock = Any()
    }
}
