package com.zalmoxis.app.ui

import com.zalmoxis.app.StoredConversationMessage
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
    fun voiceLabelsReflectActualRuntimePhaseAndPermission() {
        assertEquals(VoiceSessionState.LISTENING, voiceSessionStateFromRuntime(true, "Listening to you", false))
        assertEquals(VoiceSessionState.THINKING, voiceSessionStateFromRuntime(true, "Thinking", false))
        assertEquals(VoiceSessionState.SPEAKING, voiceSessionStateFromRuntime(true, "Speaking", false))
        assertEquals(VoiceSessionState.INTERRUPTED, voiceSessionStateFromRuntime(true, "Paused (audio interrupted)", false))
        assertEquals(VoiceSessionState.MUTED, voiceSessionStateFromRuntime(true, "Listening", true))
        assertEquals(VoiceSessionState.WAITING_FOR_PERMISSION, voiceSessionStateFromRuntime(false, "Idle", false, permissionRequired = true))
        assertEquals(VoiceSessionState.FAILED, voiceSessionStateFromRuntime(true, "Listening", false, hasError = true))
    }

    @Test
    fun storedMessagesMapToVisibleChatRoles() {
        val user = StoredConversationMessage("1", "c", "user", "Question", 10)
        val assistant = StoredConversationMessage("2", "c", "assistant", "Answer", 20)
        val tool = StoredConversationMessage("3", "c", "tool", "Action approved", 30)
        assertEquals(ChatMessageRole.USER, user.toChatScreenMessage().role)
        assertEquals(ChatMessageRole.ASSISTANT, assistant.toChatScreenMessage().role)
        assertEquals(ChatMessageRole.TOOL, tool.toChatScreenMessage().role)
    }

    @Test
    fun todayAttentionSummaryHandlesEmptySingularAndPluralCounts() {
        assertEquals("Nothing urgent is waiting.", todayAttentionText(0))
        assertEquals("Nothing urgent is waiting.", todayAttentionText(-1))
        assertEquals("1 item is on your list.", todayAttentionText(1))
        assertEquals("4 items are on your list.", todayAttentionText(4))
    }
}
