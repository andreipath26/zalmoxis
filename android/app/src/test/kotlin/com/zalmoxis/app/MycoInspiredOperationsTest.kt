package com.zalmoxis.app

import com.zalmoxis.app.operations.OperationsApprovalStatus
import com.zalmoxis.app.operations.OperationsBriefBuilder
import com.zalmoxis.app.operations.OperationsEvent
import com.zalmoxis.app.operations.OperationsJobStatus
import com.zalmoxis.app.operations.OperationsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MycoInspiredOperationsTest {
    @Test fun brief_prioritizes_approval_and_failures() {
        val sections = OperationsBriefBuilder.build(
            commitments = 2,
            events = listOf(OperationsEvent("e", "job", "New evidence", "A saved result", "research", null, "info", 1)),
            pendingApprovals = 1,
            failedJobs = 1,
        )
        assertEquals("Needs your approval", sections[0].title)
        assertEquals("Jobs need attention", sections[1].title)
        assertEquals("Open commitments", sections[2].title)
    }

    @Test fun defaults_are_safe_and_offline_first() {
        val connectors = OperationsStore.defaultConnectors()
        assertTrue(connectors.any { it.id == "memory" && it.offlineAvailable && !it.approvalRequired })
        assertTrue(connectors.first { it.id == "research" }.approvalRequired)
    }

    @Test fun approval_digest_is_stable_and_status_is_pending() {
        val approval = OperationsStore.newApproval("draft_email", "Reply", "Gmail", "Body", "Inbox message", 10_000)
        assertEquals(OperationsApprovalStatus.PENDING, approval.status)
        assertEquals(64, approval.payloadDigest.length)
        assertTrue(approval.payloadDigest.all { it in "0123456789abcdef" })
    }

    @Test fun new_job_is_active_and_requires_approval_by_default() {
        val job = OperationsStore.newJob("Daily brief", "Check commitments", "every monday 08:00")
        assertEquals(OperationsJobStatus.ACTIVE, job.status)
        assertTrue(job.approvalRequired)
    }
}
