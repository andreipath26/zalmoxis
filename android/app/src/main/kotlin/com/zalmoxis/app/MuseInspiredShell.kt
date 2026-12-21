package com.zalmoxis.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zalmoxis.app.security.ActionPreviewRequest
import kotlinx.coroutines.launch

private enum class MuseScreen { CHAT, FEED, IDEAS, GOALS, LIBRARY, SPACES, ACTIVITY, APPROVALS, IDENTITY, UPCOMING }

/**
 * The replacement application shell. It keeps Zalmoxis' existing colour scheme and
 * runtime callbacks, but changes the information architecture to an agent workspace:
 * chat, activity, approvals, identity/memory, goals, artifacts, ideas and Spaces.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MuseInspiredShell(
    priorTurns: List<Pair<String, String>>,
    priorTurnMeta: Map<Int, com.zalmoxis.app.ui.ChatTurnMeta>,
    activePrompt: String,
    response: String,
    activeCitationsLabel: String?,
    activeActionPreview: ActionPreviewRequest?,
    busy: Boolean,
    openCommitmentsCount: Int,
    speechOutputReady: Boolean,
    speechOutputInitializing: Boolean,
    prompt: String,
    onPromptChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onVoice: () -> Unit,
    onAttach: () -> Unit,
    onNewSession: () -> Unit,
    onSpeakResponse: () -> Unit,
    onStopSpeech: () -> Unit,
    onOpenActionPreview: (ActionPreviewRequest) -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenResearch: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWorkspace: () -> Unit,
    status: String,
) {
    var screen by rememberSaveable { mutableStateOf(MuseScreen.CHAT) }
    var showCreateSpace by rememberSaveable { mutableStateOf(false) }
    var spaceDraft by rememberSaveable { mutableStateOf("") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val go = { next: MuseScreen ->
        screen = next
        scope.launch { drawerState.close() }
    }

    BackHandler(enabled = screen != MuseScreen.CHAT || drawerState.isOpen) {
        if (drawerState.isOpen) scope.launch { drawerState.close() } else screen = MuseScreen.CHAT
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(320.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AgentAvatar(Modifier.size(42.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Zalmoxis", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Text("Your local AI companion", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    DrawerItem("⌂", "Main chat", screen == MuseScreen.CHAT) { go(MuseScreen.CHAT) }
                    DrawerItem("◈", "Feed", screen == MuseScreen.FEED) { go(MuseScreen.FEED) }
                    DrawerItem("✦", "Ideas", screen == MuseScreen.IDEAS) { go(MuseScreen.IDEAS) }
                    DrawerItem("✓", "Goals", screen == MuseScreen.GOALS) { go(MuseScreen.GOALS) }
                    DrawerItem("▣", "Library", screen == MuseScreen.LIBRARY) { go(MuseScreen.LIBRARY) }
                    DrawerItem("✚", "Create a Space", false) { showCreateSpace = true; scope.launch { drawerState.close() } }
                    DrawerItem("◌", "Spaces", screen == MuseScreen.SPACES) { go(MuseScreen.SPACES) }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    DrawerItem("◷", "Activity", screen == MuseScreen.ACTIVITY) { go(MuseScreen.ACTIVITY) }
                    DrawerItem("▣", "Approvals", screen == MuseScreen.APPROVALS) { go(MuseScreen.APPROVALS) }
                    DrawerItem("◉", "Identity & memory", screen == MuseScreen.IDENTITY) { go(MuseScreen.IDENTITY) }
                    DrawerItem("◴", "Upcoming", screen == MuseScreen.UPCOMING) { go(MuseScreen.UPCOMING) }
                    DrawerItem("⌕", "Research", false) { onOpenResearch(); scope.launch { drawerState.close() } }
                    DrawerItem("◫", "Models", false) { onOpenModels(); scope.launch { drawerState.close() } }
                    DrawerItem("⇄", "Connections", false) { onOpenConnections(); scope.launch { drawerState.close() } }
                    Spacer(Modifier.weight(1f))
                    DrawerItem("⚙", "Settings", false) { onOpenSettings(); scope.launch { drawerState.close() } }
                    DrawerItem("▤", "Workspace tools", false) { onOpenWorkspace(); scope.launch { drawerState.close() } }
                }
            }
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AgentAvatar(Modifier.size(30.dp))
                            Column {
                                Text(screen.title(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (busy) "Working on your request" else "Ready when you are",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (busy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.semantics { contentDescription = "Open Muse-style navigation" },
                        ) { Text("☰", style = MaterialTheme.typography.titleLarge) }
                    },
                    actions = {
                        TextButton(onClick = onNewSession) { Text("New") }
                        IconButton(onClick = { go(MuseScreen.ACTIVITY) }) { Text("⋯", style = MaterialTheme.typography.titleLarge) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    BottomItem("⌂", "Chat", screen == MuseScreen.CHAT) { go(MuseScreen.CHAT) }
                    BottomItem("◌", "Feed", screen == MuseScreen.FEED) { go(MuseScreen.FEED) }
                    BottomItem("✓", "Goals", screen == MuseScreen.GOALS) { go(MuseScreen.GOALS) }
                    BottomItem("▣", "Library", screen == MuseScreen.LIBRARY) { go(MuseScreen.LIBRARY) }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (screen) {
                    MuseScreen.CHAT -> ChatHome(
                        priorTurns, priorTurnMeta, activePrompt, response, activeCitationsLabel,
                        activeActionPreview, busy, openCommitmentsCount, speechOutputReady,
                        speechOutputInitializing, prompt, onPromptChange, onSend, onStop, onVoice,
                        onAttach, onSpeakResponse, onStopSpeech, onOpenActionPreview,
                    )
                    MuseScreen.FEED -> FeedScreen(onIdea = { onPromptChange(it); go(MuseScreen.CHAT) })
                    MuseScreen.IDEAS -> IdeasScreen(onIdea = { onPromptChange(it); go(MuseScreen.CHAT) })
                    MuseScreen.GOALS -> GoalsScreen(openCommitmentsCount, onOpenWorkspace, onIdea = { onPromptChange(it); go(MuseScreen.CHAT) })
                    MuseScreen.LIBRARY -> LibraryScreen(onOpenKnowledge, onOpenResearch)
                    MuseScreen.SPACES -> SpacesScreen(onCreate = { showCreateSpace = true }, onOpen = { onPromptChange(it); go(MuseScreen.CHAT) })
                    MuseScreen.ACTIVITY -> ActivityScreen(busy, status, activePrompt, response)
                    MuseScreen.APPROVALS -> ApprovalsScreen(activeActionPreview, onOpenActionPreview)
                    MuseScreen.IDENTITY -> IdentityScreen(onOpenKnowledge)
                    MuseScreen.UPCOMING -> UpcomingScreen(openCommitmentsCount, onOpenWorkspace)
                }
            }
        }
    }

    if (showCreateSpace) {
        AlertDialog(
            onDismissRequest = { showCreateSpace = false },
            title = { Text("Create a Space") },
            text = {
                OutlinedTextField(
                    value = spaceDraft,
                    onValueChange = { spaceDraft = it },
                    label = { Text("What should this Space do?") },
                    placeholder = { Text("A savings tracker for my next trip") },
                    minLines = 2,
                )
            },
            confirmButton = {
                TextButton(onClick = { showCreateSpace = false; go(MuseScreen.SPACES) }, enabled = spaceDraft.isNotBlank()) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateSpace = false }) { Text("Cancel") } },
        )
    }
}

private fun MuseScreen.title(): String = when (this) {
    MuseScreen.CHAT -> "Chat"
    MuseScreen.FEED -> "Feed"
    MuseScreen.IDEAS -> "Ideas"
    MuseScreen.GOALS -> "Goals"
    MuseScreen.LIBRARY -> "Library"
    MuseScreen.SPACES -> "Spaces"
    MuseScreen.ACTIVITY -> "Activity"
    MuseScreen.APPROVALS -> "Approvals"
    MuseScreen.IDENTITY -> "Identity"
    MuseScreen.UPCOMING -> "Upcoming"
}

@Composable private fun AgentAvatar(modifier: Modifier = Modifier) {
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
        Box(contentAlignment = Alignment.Center) { Text("Z", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold) }
    }
}

@Composable private fun DrawerItem(icon: String, label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(icon, style = MaterialTheme.typography.titleMedium)
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

@Composable private fun RowScope.BottomItem(icon: String, label: String, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(selected = selected, onClick = onClick, icon = { Text(icon) }, label = { Text(label) })
}

@Composable private fun ChatHome(
    priorTurns: List<Pair<String, String>>,
    priorTurnMeta: Map<Int, com.zalmoxis.app.ui.ChatTurnMeta>,
    activePrompt: String,
    response: String,
    citations: String?,
    action: ActionPreviewRequest?,
    busy: Boolean,
    openCommitments: Int,
    speechReady: Boolean,
    speechPreparing: Boolean,
    prompt: String,
    onPromptChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onVoice: () -> Unit,
    onAttach: () -> Unit,
    onSpeak: () -> Unit,
    onStopSpeech: () -> Unit,
    onOpenAction: (ActionPreviewRequest) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        if (priorTurns.isEmpty() && activePrompt.isBlank() && response.isBlank()) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("What can I take care of?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        Text("Ask Zalmoxis to think, remember, research, create, or act on your behalf.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item { QuickPrompt("Plan my day", "Turn commitments into a focused plan") { onPromptChange("Plan my day") } }
                item { QuickPrompt("Search my knowledge", "Find something in local memory and files") { onPromptChange("Search my knowledge") } }
                item { QuickPrompt("Create a Space", "Build a personal tracker or workspace") { onPromptChange("Create a Space") } }
                item { QuickPrompt("Start a voice conversation", "Talk naturally with Zalmoxis") { onVoice() } }
                item { StatusCard(openCommitments) }
            }
        } else {
            com.zalmoxis.app.ui.ChatCanvas(
                priorTurns = priorTurns, priorTurnMeta = priorTurnMeta, activePrompt = activePrompt,
                response = response, activeCitationsLabel = citations, activeActionPreview = action,
                busy = busy, openCommitmentsCount = openCommitments, speechOutputReady = speechReady,
                speechOutputInitializing = speechPreparing, onToday = {}, onKnowledge = {}, onModels = {},
                onVoice = onVoice, onSpeakResponse = onSpeak, onStopSpeech = onStopSpeech,
                onOpenActionPreview = onOpenAction, modifier = Modifier.weight(1f),
            )
        }
        AgentComposer(prompt, onPromptChange, busy, onSend, onStop, onAttach, onVoice)
    }
}

@Composable private fun AgentComposer(prompt: String, onPromptChange: (String) -> Unit, busy: Boolean, onSend: () -> Unit, onStop: () -> Unit, onAttach: () -> Unit, onVoice: () -> Unit) {
    Surface(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            TextField(value = prompt, onValueChange = onPromptChange, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Message Zalmoxis") }, maxLines = 5, colors = TextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, unfocusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainer, focusedIndicatorColor = MaterialTheme.colorScheme.surfaceContainer))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onAttach) { Text("＋") }
                TextButton(onClick = onVoice) { Text("Voice") }
                Spacer(Modifier.weight(1f))
                Button(onClick = if (busy) onStop else onSend, enabled = busy || prompt.isNotBlank()) { Text(if (busy) "Stop" else "Send") }
            }
        }
    }
}

@Composable private fun QuickPrompt(title: String, detail: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, fontWeight = FontWeight.SemiBold); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable private fun StatusCard(openCommitments: Int) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("Today", fontWeight = FontWeight.SemiBold); Text(if (openCommitments == 0) "Nothing needs your attention yet." else "$openCommitments commitment${if (openCommitments == 1) "" else "s"} waiting for review.", style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable private fun FeedScreen(onIdea: (String) -> Unit) = CollectionScreen("Your feed", "Zalmoxis can bring useful things to you instead of waiting for a prompt.", listOf("Give me a short morning brief", "Find a useful idea for my current projects", "Review what changed in my commitments"), onIdea)

@Composable private fun IdeasScreen(onIdea: (String) -> Unit) = CollectionScreen("Ideas", "Start with an outcome. Zalmoxis will choose the tools and keep the work visible.", listOf("Build a weekly planning board", "Summarize my latest documents", "Find and explain a research topic", "Create a reminder for tomorrow"), onIdea)

@Composable private fun CollectionScreen(title: String, subtitle: String, ideas: List<String>, onIdea: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold); Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)) }
        items(ideas) { idea -> QuickPrompt(idea, "Open this in chat and let Zalmoxis take it from there") { onIdea(idea) } }
    }
}

@Composable private fun GoalsScreen(openCommitments: Int, onOpenWorkspace: () -> Unit, onIdea: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Goals", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold); Text("Long-running work stays separate from ordinary chat.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { QuickPrompt("Today and commitments", "$openCommitments open item${if (openCommitments == 1) "" else "s"} · review, complete or reschedule") { onOpenWorkspace() } }
        item { QuickPrompt("Create a new goal", "Describe the outcome and let Zalmoxis break it into milestones") { onIdea("Help me create and track a new goal") } }
        item { QuickPrompt("Weekly review", "Summarize progress and suggest the next useful action") { onIdea("Give me a weekly review of my goals") } }
    }
}

@Composable private fun LibraryScreen(onKnowledge: () -> Unit, onResearch: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Library", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold); Text("Everything Zalmoxis creates, imports, or learns from.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { QuickPrompt("Knowledge and files", "Browse local documents, memories, and saved research") { onKnowledge() } }
        item { QuickPrompt("Research workspace", "Review sources, claims, and saved findings") { onResearch() } }
        item { QuickPrompt("System files", "Inspect the private files used by local workflows") { onKnowledge() } }
    }
}

@Composable private fun SpacesScreen(onCreate: () -> Unit, onOpen: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Spaces", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold); Text("Personal mini-apps shaped around your routines.", color = MaterialTheme.colorScheme.onSurfaceVariant) }; Button(onClick = onCreate) { Text("Create") } } }
        item { QuickPrompt("Welcome to Zalmoxis", "Your home for chat, memory, goals, and local tools") { onOpen("Show me what Zalmoxis can do") } }
        item { QuickPrompt("Project board", "A focused workspace for planning and follow-through") { onOpen("Create a project board for my current work") } }
        item { QuickPrompt("Savings tracker", "Track a target and see progress over time") { onOpen("Create a savings tracker") } }
    }
}

@Composable private fun ActivityScreen(busy: Boolean, status: String, activePrompt: String, response: String) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Activity", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold); Text("A transparent record of what Zalmoxis is doing.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { DetailCard(if (busy) "Working now" else "Last known state", if (busy) activePrompt.ifBlank { "Processing your request" } else status.ifBlank { "Ready" }, if (busy) "In progress" else "Complete") }
        if (response.isNotBlank()) item { DetailCard("Latest result", response.take(240), "Chat") }
        item { DetailCard("Local-first runtime", "Conversation, memory, and offline tools remain on this device unless you explicitly choose a remote route.", "Protected") }
    }
}

@Composable private fun ApprovalsScreen(active: ActionPreviewRequest?, onOpen: (ActionPreviewRequest) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Approvals", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold); Text("Review consequential actions before they run.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (active == null) item { DetailCard("No pending approvals", "Zalmoxis has not requested a consequential action.", "Clear") }
        else item { Card(onClick = { onOpen(active) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(active.title, fontWeight = FontWeight.SemiBold); Text(active.expectedEffect, style = MaterialTheme.typography.bodySmall); Text("Review action", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) } } }
    }
}

@Composable private fun IdentityScreen(onOpenKnowledge: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Identity & memory", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold); Text("Make the assistant consistent, inspectable, and yours.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { DetailCard("Identity", "Zalmoxis · local-first companion · remembers only what the app stores on this device.", "Edit in Settings") }
        item { DetailCard("Soul", "Behavioural boundaries and communication preferences for the assistant.", "Inspectable") }
        item { QuickPrompt("Memory facts", "Review, edit, import, or export confirmed memory facts") { onOpenKnowledge() } }
    }
}

@Composable private fun UpcomingScreen(openCommitments: Int, onOpenWorkspace: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Upcoming", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold); Text("Reminders, recurring work, and commitments that need attention.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { DetailCard("Today", "$openCommitments open commitment${if (openCommitments == 1) "" else "s"} in your local queue.", "Open workspace") }
        item { QuickPrompt("Manage reminders", "Create, reschedule, or cancel a local reminder") { onOpenWorkspace() } }
    }
}

@Composable private fun DetailCard(title: String, detail: String, label: String) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(title, fontWeight = FontWeight.SemiBold); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
    }
}
