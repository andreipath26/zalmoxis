package com.zalmoxis.app.approval

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalInboxTest {
    private val now = 1_000L
    private fun store() = ApprovalInboxStore(InMemoryApprovalInboxPersistence(), { now })
    private fun request(payload: String = "{\"to\":\"a@example.com\",\"body\":\"hello\"}") = ApprovalRequest(
        actionPreview = "Send email",
        destination = "a@example.com",
        payloadSummary = "Send hello",
        exactPayload = payload,
        sourceEvidence = listOf("conversation:42", "document:7"),
        expiresAtMillis = 2_000L,
        actor = "assistant",
    )

    @Test fun createPersistsPreviewEvidenceExpiryAndAuditReference() {
        val store = store()
        val item = store.create(request())
        assertEquals(ApprovalStatus.PENDING, item.status)
        assertEquals(listOf("conversation:42", "document:7"), item.sourceEvidence)
        assertEquals(1, store.history(item.id).size)
        assertEquals(ApprovalTransition.CREATED, store.history(item.id).single().transition)
        assertTrue(item.auditReferences.single().startsWith("approval:"))
    }

    @Test fun exactPayloadDigestIsRequiredForApprovalAndCannotBeReplayedAfterEdit() {
        val store = store()
        val item = store.create(request())
        assertThrows(ApprovalInboxException::class.java) {
            store.approve(item.id, ApprovalPayloadBinding.digest("tampered", item.destination), "user")
        }
        val edited = store.edit(item.id, item.payloadDigest, ApprovalEditRequest(
            actionPreview = "Send edited email", destination = "b@example.com", payloadSummary = "Edited",
            exactPayload = "{\"to\":\"b@example.com\"}", sourceEvidence = listOf("conversation:42"),
            expiresAtMillis = 3_000L, actor = "user",
        ))
        assertEquals(2, edited.item.revision)
        assertEquals(ApprovalStatus.PENDING, edited.item.status)
        assertThrows(ApprovalInboxException::class.java) { store.approve(item.id, item.payloadDigest, "user") }
        val approved = store.approve(edited.item.id, edited.item.payloadDigest, "user")
        assertEquals(ApprovalStatus.APPROVED, approved.item.status)
    }

    @Test fun changingDestinationWithTheSamePayloadRequiresANewApproval() {
        val store = store()
        val item = store.create(request())
        val edited = store.edit(item.id, item.payloadDigest, ApprovalEditRequest(
            actionPreview = item.actionPreview,
            destination = "different@example.com",
            payloadSummary = item.payloadSummary,
            exactPayload = request().exactPayload,
            expiresAtMillis = 3_000L,
            actor = "user",
        ))
        assertFalse(item.payloadDigest == edited.item.payloadDigest)
        assertThrows(ApprovalInboxException::class.java) { store.approve(item.id, item.payloadDigest, "user") }
        assertEquals(ApprovalStatus.APPROVED, store.approve(item.id, edited.item.payloadDigest, "user").item.status)
    }

    @Test fun rejectAndApproveAreOneShotAndExpiryFailsClosed() {
        val store = store()
        val rejected = store.create(request())
        store.reject(rejected.id, rejected.payloadDigest, "user")
        assertThrows(ApprovalInboxException::class.java) { store.approve(rejected.id, rejected.payloadDigest, "user") }

        val expired = store.create(request())
        store.expire(2_000L)
        assertEquals(ApprovalStatus.EXPIRED, store.get(expired.id)!!.status)
        assertThrows(ApprovalInboxException::class.java) { store.approve(expired.id, expired.payloadDigest, "user", 2_000L) }
    }

    @Test fun filePersistenceRoundTripsAndCorruptionFailsClosed() {
        val file = File.createTempFile("zalmoxis-approval", ".db")
        try {
            val first = ApprovalInboxStore(FileApprovalInboxPersistence(file), { now })
            val created = first.create(request())
            val second = ApprovalInboxStore(FileApprovalInboxPersistence(file), { now })
            assertEquals(created, second.get(created.id))
            file.writeText("corrupt")
            assertTrue(FileApprovalInboxPersistence(file).read().items.isEmpty())
        } finally { file.delete() }
    }

    @Test fun pendingExcludesExpiredItemsWithoutApprovingThem() {
        val store = store()
        val item = store.create(request())
        assertFalse(store.pending(2_000L).contains(item))
        assertEquals(ApprovalStatus.PENDING, store.get(item.id)!!.status)
    }
}
