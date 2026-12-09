package com.zalmoxis.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zalmoxis.app.StoredConversationMessage

internal enum class AssistantActivity(val label: String) {
    IDLE("Ready"),
    THINKING("Thinking"),
    SEARCHING("Searching"),
    READING("Reading sources"),
    RETRIEVING_MEMORY("Finding relevant memory"),
    APPROVAL_REQUIRED("Waiting for your approval"),
    GENERATING("Writing response"),
    COMPLETED("Completed"),
    FAILED("Something went wrong"),
    CANCELLED("Cancelled"),
}

internal enum class ChatMessageRole(val label: String) {
    USER("You"),
    ASSISTANT("Zalmoxis"),
    TOOL("Activity"),
}

internal data class ChatScreenMessage(
    val id: String,
    val role: ChatMessageRole,
    val content: String,
    val citations: List<String> = emptyList(),
)

@Composable
internal fun ChatConversationScreen(
    conversationTitle: String,
    messages: List<ChatScreenMessage>,
    composerText: String,
    activity: AssistantActivity,
    modelLabel: String,
    busy: Boolean,
    onComposerTextChanged: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onNewConversation: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onStartVoice: () -> Unit,
    onAttach: () -> Unit,
    onCopyMessage: (ChatScreenMessage) -> Unit,
    onEditUserMessage: (ChatScreenMessage) -> Unit,
    onRegenerateMessage: (ChatScreenMessage) -> Unit,
    onShareMessage: (ChatScreenMessage) -> Unit,
    onSpeakMessage: (ChatScreenMessage) -> Unit,
    onSaveMessageToKnowledge: (ChatScreenMessage) -> Unit,
    onCitationSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, activity, busy) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Column(
        modifier = modifier.fillMaxSize().imePadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    conversationTitle.ifBlank { "New conversation" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    modelLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onOpenModelPicker) { Text("Model") }
            IconButton(onClick = onOpenHistory, modifier = Modifier.semantics { contentDescription = "Conversation history" }) {
                Text("☰", style = MaterialTheme.typography.titleMedium)
            }
            IconButton(onClick = onNewConversation, modifier = Modifier.semantics { contentDescription = "New conversation" }) {
                Text("+", style = MaterialTheme.typography.headlineSmall)
            }
        }

        if (messages.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("What would you like help with?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Your conversation history stays on this device.",
                    modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf("Help me plan today", "Find something in my Knowledge", "Summarize a document").forEach { prompt ->
                    TextButton(
                        onClick = {
                            onComposerTextChanged(prompt)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(prompt) }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp, horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    ChatMessageBubble(
                        message = message,
                        onCopy = { onCopyMessage(message) },
                        onEdit = { onEditUserMessage(message) },
                        onRegenerate = { onRegenerateMessage(message) },
                        onShare = { onShareMessage(message) },
                        onSpeak = { onSpeakMessage(message) },
                        onSave = { onSaveMessageToKnowledge(message) },
                        onCitationSelected = onCitationSelected,
                    )
                }
                if (busy || activity !in setOf(AssistantActivity.IDLE, AssistantActivity.COMPLETED, AssistantActivity.FAILED, AssistantActivity.CANCELLED)) {
                    item(key = "activity") { ActivityPill(activity = activity) }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 1.dp,
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                OutlinedTextField(
                    value = composerText,
                    onValueChange = { onComposerTextChanged(it.take(20_000)) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Message Zalmoxis") },
                    maxLines = 6,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedIndicatorColor = MaterialTheme.colorScheme.surface,
                        unfocusedIndicatorColor = MaterialTheme.colorScheme.surface,
                    ),
                    shape = RoundedCornerShape(18.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TextButton(onClick = onAttach, modifier = Modifier.semantics { contentDescription = "Attach a document or image" }) {
                        Text("＋ Attach")
                    }
                    TextButton(onClick = onStartVoice, modifier = Modifier.semantics { contentDescription = "Start voice conversation" }) {
                        Text("Voice")
                    }
                    Spacer(Modifier.weight(1f))
                    if (busy) {
                        Button(onClick = onStop) { Text("Stop") }
                    } else {
                        Button(onClick = onSend, enabled = composerText.isNotBlank()) { Text("Send") }
                    }
                }
            }
        }
        Text(
            "Zalmoxis can make mistakes. Review sources and approve actions before they run.",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatScreenMessage,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onRegenerate: () -> Unit,
    onShare: () -> Unit,
    onSpeak: () -> Unit,
    onSave: () -> Unit,
    onCitationSelected: (String) -> Unit,
) {
    val isUser = message.role == ChatMessageRole.USER
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Text(message.role.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            modifier = Modifier.fillMaxWidth(if (isUser) .92f else 1f),
            shape = RoundedCornerShape(18.dp),
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        ) {
            SelectionContainer {
                Text(
                    message.content,
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isUser) {
                TextButton(onClick = onEdit) { Text("Edit") }
            } else {
                TextButton(onClick = onCopy) { Text("Copy") }
                TextButton(onClick = onRegenerate) { Text("Regenerate") }
                TextButton(onClick = onShare) { Text("Share") }
                TextButton(onClick = onSpeak) { Text("Listen") }
                TextButton(onClick = onSave) { Text("Save") }
                message.citations.forEachIndexed { index, citation ->
                    TextButton(onClick = { onCitationSelected(citation) }) {
                        Text("Source ${index + 1}")
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityPill(activity: AssistantActivity) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.semantics { contentDescription = activity.label },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (activity in setOf(AssistantActivity.THINKING, AssistantActivity.SEARCHING, AssistantActivity.READING, AssistantActivity.RETRIEVING_MEMORY, AssistantActivity.GENERATING)) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            }
            Text(activity.label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

internal fun assistantActivityForRuntime(
    searching: Boolean,
    readingDocuments: Boolean,
    retrievingMemory: Boolean,
    waitingForApproval: Boolean,
    generating: Boolean,
    error: Boolean,
    cancelled: Boolean,
): AssistantActivity = when {
    error -> AssistantActivity.FAILED
    cancelled -> AssistantActivity.CANCELLED
    waitingForApproval -> AssistantActivity.APPROVAL_REQUIRED
    readingDocuments -> AssistantActivity.READING
    searching -> AssistantActivity.SEARCHING
    retrievingMemory -> AssistantActivity.RETRIEVING_MEMORY
    generating -> AssistantActivity.GENERATING
    else -> AssistantActivity.IDLE
}


internal fun StoredConversationMessage.toChatScreenMessage(): ChatScreenMessage =
    ChatScreenMessage(
        id = id,
        role = when (role.lowercase()) {
            "user" -> ChatMessageRole.USER
            "assistant" -> ChatMessageRole.ASSISTANT
            else -> ChatMessageRole.TOOL
        },
        content = content,
    )
