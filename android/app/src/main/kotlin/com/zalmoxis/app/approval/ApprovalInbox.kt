package com.zalmoxis.app.approval

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID

/** A durable, reviewable action waiting for an explicit user decision. */
data class ApprovalItem(
    val id: String,
    val revision: Int,
    val actionPreview: String,
    val destination: String,
    val payloadSummary: String,
    val sourceEvidence: List<String>,
    val payloadDigest: String,
    val expiresAtMillis: Long,
    val status: ApprovalStatus,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val approvedAtMillis: Long? = null,
    val rejectedAtMillis: Long? = null,
    val auditReferences: List<String> = emptyList(),
)

enum class ApprovalStatus { PENDING, APPROVED, REJECTED, EXPIRED, SUPERSEDED }

data class ApprovalAuditEntry(
    val reference: String,
    val approvalId: String,
    val revision: Int,
    val transition: ApprovalTransition,
    val payloadDigest: String,
    val actor: String,
    val atMillis: Long,
)

enum class ApprovalTransition { CREATED, EDITED, APPROVED, REJECTED, EXPIRED, SUPERSEDED }

data class ApprovalDecision(
    val item: ApprovalItem,
    val auditReference: String,
)

class ApprovalInboxException(message: String) : IllegalStateException(message)

/**
 * Persistent approval inbox. The store is deliberately independent of UI and security policy.
 * Callers must provide the exact canonical payload at creation, approval and edit time.
 */
class ApprovalInboxStore(
    private val persistence: ApprovalInboxPersistence,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {
    private val lock = Any()

    fun create(request: ApprovalRequest): ApprovalItem = synchronized(lock) {
        val now = clockMillis()
        request.validate(now)
        val id = idFactory().requireNotBlank { "Approval id must not be blank." }
        val digest = ApprovalPayloadBinding.digest(request.exactPayload, request.destination)
        val item = ApprovalItem(
            id = id,
            revision = 1,
            actionPreview = request.actionPreview,
            destination = request.destination,
            payloadSummary = request.payloadSummary,
            sourceEvidence = request.sourceEvidence.toList(),
            payloadDigest = digest,
            expiresAtMillis = request.expiresAtMillis,
            status = ApprovalStatus.PENDING,
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        val state = persistence.read()
        val reference = auditReference(item, 1)
        persistence.write(state.add(item, audit(item, ApprovalTransition.CREATED, request.actor, now, reference)))
        item.copy(auditReferences = listOf(reference))
    }

    fun get(id: String): ApprovalItem? = synchronized(lock) { persistence.read().items[id] }

    fun pending(nowMillis: Long = clockMillis()): List<ApprovalItem> = synchronized(lock) {
        persistence.read().items.values
            .filter { it.status == ApprovalStatus.PENDING && it.expiresAtMillis > nowMillis }
            .sortedWith(compareBy<ApprovalItem> { it.expiresAtMillis }.thenBy { it.createdAtMillis })
    }

    fun history(id: String): List<ApprovalAuditEntry> = synchronized(lock) {
        persistence.read().audit.filter { it.approvalId == id }
    }

    fun approve(id: String, expectedPayloadDigest: String, actor: String, nowMillis: Long = clockMillis()): ApprovalDecision =
        transition(id, expectedPayloadDigest, actor, nowMillis, ApprovalTransition.APPROVED) { item, now ->
            item.copy(status = ApprovalStatus.APPROVED, approvedAtMillis = now, updatedAtMillis = now)
        }

    fun reject(id: String, expectedPayloadDigest: String, actor: String, nowMillis: Long = clockMillis()): ApprovalDecision =
        transition(id, expectedPayloadDigest, actor, nowMillis, ApprovalTransition.REJECTED) { item, now ->
            item.copy(status = ApprovalStatus.REJECTED, rejectedAtMillis = now, updatedAtMillis = now)
        }

    /** Editing never preserves approval: it creates a new pending revision bound to the new payload. */
    fun edit(
        id: String,
        expectedPayloadDigest: String,
        request: ApprovalEditRequest,
        nowMillis: Long = clockMillis(),
    ): ApprovalDecision = synchronized(lock) {
        val state = persistence.read()
        val current = requireMutable(state.items[id], id, expectedPayloadDigest, nowMillis)
        request.validate(nowMillis)
        val newDigest = ApprovalPayloadBinding.digest(request.exactPayload, request.destination)
        val edited = current.copy(
            revision = current.revision + 1,
            actionPreview = request.actionPreview,
            destination = request.destination,
            payloadSummary = request.payloadSummary,
            sourceEvidence = request.sourceEvidence.toList(),
            payloadDigest = newDigest,
            expiresAtMillis = request.expiresAtMillis,
            status = ApprovalStatus.PENDING,
            updatedAtMillis = nowMillis,
            approvedAtMillis = null,
            rejectedAtMillis = null,
        )
        val reference = auditReference(edited, state.audit.count { it.approvalId == id } + 1)
        val withAudit = edited.copy(auditReferences = current.auditReferences + reference)
        persistence.write(
            state.replace(withAudit, audit(withAudit, ApprovalTransition.EDITED, request.actor, nowMillis, reference)),
        )
        ApprovalDecision(withAudit, reference)
    }

    /** Materializes expiry as an audited state transition. */
    fun expire(nowMillis: Long = clockMillis()): Int = synchronized(lock) {
        val state = persistence.read()
        var next = state
        var count = 0
        state.items.values.filter { it.status == ApprovalStatus.PENDING && it.expiresAtMillis <= nowMillis }.forEach { item ->
            val expired = item.copy(status = ApprovalStatus.EXPIRED, updatedAtMillis = nowMillis)
            val reference = auditReference(expired, next.audit.count { it.approvalId == item.id } + 1)
            val withAudit = expired.copy(auditReferences = item.auditReferences + reference)
            next = next.replace(withAudit, audit(withAudit, ApprovalTransition.EXPIRED, "system", nowMillis, reference))
            count++
        }
        if (count > 0) persistence.write(next)
        count
    }

    fun all(): List<ApprovalItem> = synchronized(lock) { persistence.read().items.values.sortedByDescending { it.updatedAtMillis } }

    private fun transition(
        id: String,
        expectedPayloadDigest: String,
        actor: String,
        nowMillis: Long,
        transition: ApprovalTransition,
        update: (ApprovalItem, Long) -> ApprovalItem,
    ): ApprovalDecision = synchronized(lock) {
        val state = persistence.read()
        val current = requireMutable(state.items[id], id, expectedPayloadDigest, nowMillis)
        val changed = update(current, nowMillis)
        val reference = auditReference(changed, state.audit.count { it.approvalId == id } + 1)
        val withAudit = changed.copy(auditReferences = current.auditReferences + reference)
        persistence.write(state.replace(withAudit, audit(withAudit, transition, actor, nowMillis, reference)))
        ApprovalDecision(withAudit, reference)
    }

    private fun requireMutable(item: ApprovalItem?, id: String, expectedDigest: String, now: Long): ApprovalItem {
        if (item == null) throw ApprovalInboxException("Approval does not exist: $id")
        if (item.status != ApprovalStatus.PENDING) throw ApprovalInboxException("Approval is not pending.")
        if (item.expiresAtMillis <= now) throw ApprovalInboxException("Approval has expired.")
        if (!ApprovalPayloadBinding.constantTimeEquals(item.payloadDigest, expectedDigest)) {
            throw ApprovalInboxException("Approval payload no longer matches the reviewed payload.")
        }
        return item
    }

    private fun audit(item: ApprovalItem, transition: ApprovalTransition, actor: String, now: Long, reference: String) =
        ApprovalAuditEntry(reference, item.id, item.revision, transition, item.payloadDigest, actor.requireNotBlank { "Actor must not be blank." }, now)

    private fun auditReference(item: ApprovalItem, sequence: Int) = "approval:${item.id}:${item.revision}:$sequence"
}

data class ApprovalRequest(
    val actionPreview: String,
    val destination: String,
    val payloadSummary: String,
    val exactPayload: String,
    val sourceEvidence: List<String> = emptyList(),
    val expiresAtMillis: Long,
    val actor: String = "system",
) {
    fun validate(now: Long) {
        requireFields(actionPreview, destination, payloadSummary, exactPayload)
        require(expiresAtMillis > now) { "Approval expiry must be in the future." }
    }
}

data class ApprovalEditRequest(
    val actionPreview: String,
    val destination: String,
    val payloadSummary: String,
    val exactPayload: String,
    val sourceEvidence: List<String> = emptyList(),
    val expiresAtMillis: Long,
    val actor: String,
) {
    fun validate(now: Long) {
        requireFields(actionPreview, destination, payloadSummary, exactPayload)
        require(expiresAtMillis > now) { "Approval expiry must be in the future." }
    }
}

private fun requireFields(vararg values: String) {
    values.forEach { require(it.isNotBlank()) { "Approval fields must not be blank." } }
}

private fun String.requireNotBlank(message: () -> String): String {
    require(isNotBlank(), message)
    return this
}

object ApprovalPayloadBinding {
    /** Binds the executable payload and its destination; changing either invalidates approval. */
    fun digest(exactPayload: String, destination: String): String {
        require(exactPayload.isNotEmpty()) { "Exact payload must not be empty." }
        require(destination.isNotEmpty()) { "Destination must not be empty." }
        val bound = "payload:${exactPayload.toByteArray(StandardCharsets.UTF_8).size}:$exactPayload|destination:${destination.toByteArray(StandardCharsets.UTF_8).size}:$destination"
        val bytes = MessageDigest.getInstance("SHA-256").digest(bound.toByteArray(StandardCharsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    fun constantTimeEquals(left: String, right: String): Boolean {
        val a = left.toByteArray(StandardCharsets.UTF_8)
        val b = right.toByteArray(StandardCharsets.UTF_8)
        var result = a.size xor b.size
        val max = maxOf(a.size, b.size)
        for (i in 0 until max) result = result or ((if (i < a.size) a[i].toInt() else 0) xor (if (i < b.size) b[i].toInt() else 0))
        return result == 0
    }
}

data class ApprovalInboxState(
    val items: Map<String, ApprovalItem> = emptyMap(),
    val audit: List<ApprovalAuditEntry> = emptyList(),
) {
    fun add(item: ApprovalItem, entry: ApprovalAuditEntry) = copy(
        items = items + (item.id to item.copy(auditReferences = listOf(entry.reference))),
        audit = audit + entry,
    )

    fun replace(item: ApprovalItem, entry: ApprovalAuditEntry) = copy(
        items = items + (item.id to item),
        audit = audit + entry,
    )
}
