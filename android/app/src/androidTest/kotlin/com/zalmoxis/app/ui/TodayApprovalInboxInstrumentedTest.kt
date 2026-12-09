package com.zalmoxis.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zalmoxis.app.security.ActionPreviewRequest
import com.zalmoxis.app.security.ConsequentialActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TodayApprovalInboxInstrumentedTest {
    @Test
    fun approvalQueueSurvivesStoreRecreationAndCanBeDismissed() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("zalmoxis_today_approval_inbox", 0).edit().clear().commit()
        val request = ActionPreviewRequest(
            actionType = ConsequentialActionType.CREATE_EMAIL_DRAFT,
            title = "Follow-up: Call Mina",
            destination = "Email app compose window for mina@example.org",
            payloadSummary = "To: mina@example.org\nSubject: Follow-up: Call Mina",
            scopeDescription = "Opens compose only.",
            expectedEffect = "User reviews draft.",
            undoOrCompensatingAction = "Close compose without sending.",
            sourceRef = "test",
        )
        val firstStore = TodayApprovalInbox(context)
        val inserted = firstStore.enqueue(
            commitmentId = "commitment-1",
            request = request,
            recipientEmail = "mina@example.org",
            nowMillis = 1234L,
        )

        val storedPayload = context.getSharedPreferences("zalmoxis_today_approval_inbox", 0)
            .getString("pending_encrypted", "")
            .orEmpty()
        assertFalse(storedPayload.contains("mina@example.org"))
        val restored = TodayApprovalInbox(context).listPending().single()
        assertEquals(inserted.id, restored.id)
        assertEquals(inserted.commitmentId, restored.commitmentId)
        assertEquals(request.computePayloadHash(), restored.request.computePayloadHash())
        assertEquals("mina@example.org", restored.recipientEmail)
        assertTrue(TodayApprovalInbox(context).remove(inserted.id))
        assertEquals(0, TodayApprovalInbox(context).listPending().size)
    }
}
