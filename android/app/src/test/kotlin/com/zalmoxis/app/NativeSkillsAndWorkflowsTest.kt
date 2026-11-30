package com.zalmoxis.app

import com.zalmoxis.app.execution.DeviceWorkflows
import com.zalmoxis.app.skills.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NativeSkillsAndWorkflowsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testCalendarSkillCreateAndList() {
        CalendarSkill.clearEventsForTesting()
        val start = System.currentTimeMillis() + 3600000
        val end = start + 3600000

        val result = CalendarSkill.createEvent("Design Sync", start, end, "Discuss architecture")
        assertTrue(result.success)
        assertTrue(result.auditHash.isNotEmpty())

        val events = CalendarSkill.listEvents(start - 1000, end + 1000)
        assertEquals(1, events.size)
        assertEquals("Design Sync", events[0].title)
    }

    @Test
    fun testAlarmAndReminderSkill() {
        val alarmRes = AlarmReminderSkill.setAlarm(7, 30, "Morning wake up")
        assertTrue(alarmRes.success)
        assertTrue(AlarmReminderSkill.listAlarms().contains(7 to 30))

        val reminderRes = AlarmReminderSkill.setReminder("Submit weekly review", System.currentTimeMillis() + 7200000)
        assertTrue(reminderRes.success)
        assertEquals(1, AlarmReminderSkill.listReminders().size)
    }

    @Test
    fun testFileManagementPathTraversalGuard() {
        val root = tempFolder.newFolder("safe_dir")
        val safeFile = tempFolder.newFile("safe_dir/test.txt")
        safeFile.writeText("Safe content")

        val content = FileManagementSkill.readApprovedFile(root, "test.txt")
        assertEquals("Safe content", content)

        // Traversal attempt must throw
        assertThrows(IllegalArgumentException::class.java) {
            FileManagementSkill.readApprovedFile(root, "../unsafe.txt")
        }
    }

    @Test
    fun testEmailDraftingAndUserApproval() {
        val draft = EmailDraftingSkill.createDraft("partner@example.com", "Project Status", "Here is the verified status report.")
        assertFalse(draft.isApproved)

        val approvalResult = EmailDraftingSkill.approveAndSendDraft(draft.id)
        assertTrue(approvalResult.success)
        assertTrue(EmailDraftingSkill.listDrafts().first { it.id == draft.id }.isApproved)
    }

    @Test
    fun testSkillRoutingEngine() {
        assertEquals("TIER_1_INSTANT_SKILLS", SkillRoutingEngine.routeQuery("12 * 84 / 2"))
        assertEquals("NATIVE_CALENDAR_SKILL", SkillRoutingEngine.routeQuery("schedule a meeting with Bob"))
        assertEquals("NATIVE_ALARM_SKILL", SkillRoutingEngine.routeQuery("set an alarm for 6 AM"))
        assertEquals("NATIVE_EMAIL_SKILL", SkillRoutingEngine.routeQuery("draft email to team"))
        assertEquals("TIER_3_AGENT_REASONING", SkillRoutingEngine.routeQuery("Synthesize quarterly financial records and suggest strategy"))
    }

    @Test
    fun testAuditLogExporterTamperEvidentHash() {
        val records = listOf(
            mapOf("action" to "INSERT", "node_id" to "node-1"),
            mapOf("action" to "SUPERSEDE", "node_id" to "node-2"),
        )
        val jsonOutput = AuditLogExporter.exportTamperEvidentJson(records)
        assertTrue(jsonOutput.contains("final_merkle_root"))
        assertTrue(jsonOutput.contains("audit_merkle_hash"))
    }

    @Test
    fun testDeviceWorkflowsSummarizeAndVerify() {
        val folder = tempFolder.newFolder("notes")
        tempFolder.newFile("notes/a.txt").writeText("Alpha note")
        tempFolder.newFile("notes/b.md").writeText("Beta note")

        val summary = DeviceWorkflows.summarizeFolder(folder)
        assertTrue(summary.contains("Summarized 2 document(s)"))

        val receipt = DeviceWorkflows.executePreapprovedWorkflow("daily_cleanup", listOf("clean_cache", "archive_logs"))
        assertTrue(receipt.success)
        assertEquals(2, receipt.executedSteps)
    }
}
