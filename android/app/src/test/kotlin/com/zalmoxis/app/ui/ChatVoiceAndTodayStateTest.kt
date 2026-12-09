package com.zalmoxis.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatVoiceAndTodayStateTest {
    @Test
    fun runtimeStatusMapsToPlainLanguageWithoutInventingProgress() {
        assertEquals(
            AssistantActivity.APPROVAL_REQUIRED,
            assistantActivityForRuntime(
                searching = false,
                readingDocuments = false,
                retrievingMemory = false,
                waitingForApproval = true,
                generating = false,
                error = false,
                cancelled = false,
            ),
        )
        assertEquals(
            AssistantActivity.SEARCHING,
            assistantActivityForRuntime(
                searching = true,
                readingDocuments = false,
                retrievingMemory = false,
                waitingForApproval = false,
                generating = false,
                error = false,
                cancelled = false,
            ),
        )
        assertEquals(
            AssistantActivity.FAILED,
            assistantActivityForRuntime(
                searching = false,
                readingDocuments = false,
                retrievingMemory = false,
                waitingForApproval = false,
                generating = false,
                error = true,
                cancelled = false,
            ),
        )
        assertEquals(
            AssistantActivity.IDLE,
            assistantActivityForRuntime(
                searching = false,
                readingDocuments = false,
                retrievingMemory = false,
                waitingForApproval = false,
                generating = false,
                error = false,
                cancelled = false,
            ),
        )
    }

    @Test
    fun todayAttentionSummaryHandlesEmptySingularAndPluralCounts() {
        assertEquals("Nothing urgent is waiting.", todayAttentionText(0))
        assertEquals("Nothing urgent is waiting.", todayAttentionText(-1))
        assertEquals("1 item is on your list.", todayAttentionText(1))
        assertEquals("4 items are on your list.", todayAttentionText(4))
    }
}
