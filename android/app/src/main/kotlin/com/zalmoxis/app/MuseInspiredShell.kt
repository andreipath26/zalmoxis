package com.zalmoxis.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zalmoxis.app.security.ActionPreviewRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private enum class MuseScreen {
    CHAT,
    SEARCH,
    FEED,
    IDEAS,
    GOALS,
    LIBRARY,
    SPACES,
    ACTIVITY,
    APPROVALS,
    IDENTITY,
}

private data class MuseSpaceItem(
    val id: String,
    val title: String,
    val description: String,
    val items: List<String> = emptyList(),
)

/**
 * Muse-inspired agent workspace shell for Zalmoxis.
 * Mirrors Muse's architecture: one persistent agent with a name, avatar & live status line,
 * Main Chat + Side Chats, Feed, Ideas, Goals, Library, Spaces, and transparent Activity/Approvals.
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
    hasAttachment: Boolean = false,
    activeModelLabel: String = "Local",
    activePersonaLabel: String = "FRIDAY",
    onPromptChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onVoice: () -> Unit,
    onAttach: () -> Unit,
    onOpenModelPersonaSheet: () -> Unit = {},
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
    onOpenToday: () -> Unit = onOpenWorkspace,
    status: String,
) {
    val context = LocalContext.current
    val musePrefs = remember(context) { context.getSharedPreferences("zalmoxis_muse", android.content.Context.MODE_PRIVATE) }
    val memoryCore = remember(context) { LocalMemoryCore(context) }

    var agentName by rememberSaveable {
        mutableStateOf(musePrefs.getString("agent_name", "Zalmoxis") ?: "Zalmoxis")
    }
    var showCustomizeAgent by rememberSaveable { mutableStateOf(false) }
    var agentNameDraft by rememberSaveable { mutableStateOf(agentName) }

    var screen by rememberSaveable { mutableStateOf(MuseScreen.CHAT) }
    var activeRoomTitle by rememberSaveable { mutableStateOf("Main chat") }
    var sideChats by rememberSaveable { mutableStateOf(listOf<String>()) }
    var showNewSideChat by rememberSaveable { mutableStateOf(false) }
    var sideChatDraft by rememberSaveable { mutableStateOf("") }

    var spaces by remember {
        mutableStateOf(loadSavedSpaces(musePrefs.getString("spaces_json", null)))
    }
    var selectedSpace by remember { mutableStateOf<MuseSpaceItem?>(null) }
    var showCreateSpace by rememberSaveable { mutableStateOf(false) }
    var spaceTitleDraft by rememberSaveable { mutableStateOf("") }
    var spaceDescDraft by rememberSaveable { mutableStateOf("") }

    var showStageSheet by remember { mutableStateOf(false) }

    var liveCommitments by remember { mutableStateOf(emptyList<CommitmentRecord>()) }
    var liveFacts by remember { mutableStateOf(emptyList<MemoryFact>()) }
    LaunchedEffect(screen, openCommitmentsCount) {
        withContext(Dispatchers.IO) {
            runCatching {
                liveCommitments = memoryCore.listCommitments(
                    MemoryScopePolicy.PERSONAL_USER,
                    MemoryScopePolicy.PERSONAL_CLIENT,
                    includeClosed = false,
                )
                liveFacts = memoryCore.listFacts(
                    MemoryScopePolicy.PERSONAL_USER,
                    MemoryScopePolicy.PERSONAL_CLIENT,
                )
            }
        }
    }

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
                modifier = Modifier.width(310.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                agentNameDraft = agentName
                                showCustomizeAgent = true
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AgentAvatar(agentName, Modifier.size(42.dp))
                        Column(Modifier.weight(1f)) {
                            Text(agentName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                "$activeModelLabel · $activePersonaLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(4.dp))

                    // Core Muse Navigation
                    DrawerItem(Icons.Rounded.ChatBubbleOutline, "Main chat", screen == MuseScreen.CHAT && activeRoomTitle == "Main chat") {
                        activeRoomTitle = "Main chat"
                        go(MuseScreen.CHAT)
                    }
                    DrawerItem(Icons.Rounded.Search, "Search", screen == MuseScreen.SEARCH) { go(MuseScreen.SEARCH) }
                    DrawerItem(Icons.Rounded.DynamicFeed, "Feed", screen == MuseScreen.FEED) { go(MuseScreen.FEED) }
                    DrawerItem(Icons.Rounded.Lightbulb, "Ideas", screen == MuseScreen.IDEAS) { go(MuseScreen.IDEAS) }
                    DrawerItem(Icons.Rounded.Flag, if (openCommitmentsCount > 0) "Goals ($openCommitmentsCount)" else "Goals", screen == MuseScreen.GOALS) { go(MuseScreen.GOALS) }
                    DrawerItem(Icons.Rounded.FolderOpen, "Library", screen == MuseScreen.LIBRARY) { go(MuseScreen.LIBRARY) }
                    DrawerItem(Icons.Rounded.Add, "Create Space", false) {
                        showCreateSpace = true
                        scope.launch { drawerState.close() }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

                    // Side Chats section
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Side chats", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { showNewSideChat = true; scope.launch { drawerState.close() } }) {
                            Text("+ New", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    sideChats.forEach { room ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f)) {
                                DrawerItem(Icons.Rounded.AddComment, room, screen == MuseScreen.CHAT && activeRoomTitle == room) {
                                    activeRoomTitle = room
                                    onNewSession()
                                    go(MuseScreen.CHAT)
                                }
                            }
                            IconButton(
                                onClick = {
                                    sideChats = sideChats - room
                                    if (activeRoomTitle == room) activeRoomTitle = "Main chat"
                                },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Archive side chat", modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Spaces section
                    if (spaces.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            "Spaces",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                        spaces.forEach { sp ->
                            DrawerItem(Icons.Rounded.AutoAwesome, sp.title, screen == MuseScreen.SPACES && selectedSpace?.id == sp.id) {
                                selectedSpace = sp
                                go(MuseScreen.SPACES)
                            }
                        }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    DrawerItem(Icons.Rounded.Settings, "Models & hardware", false) { onOpenModels(); scope.launch { drawerState.close() } }
                    DrawerItem(Icons.Rounded.Settings, "Connectors & bridge", false) { onOpenConnections(); scope.launch { drawerState.close() } }
                    DrawerItem(Icons.Rounded.Settings, "Approvals & safety", screen == MuseScreen.APPROVALS) { go(MuseScreen.APPROVALS) }
                    DrawerItem(Icons.Rounded.Settings, "Settings & diagnostics", false) { onOpenSettings(); scope.launch { drawerState.close() } }
                }
            }
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            modifier = Modifier.clickable { showStageSheet = true },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AgentAvatar(agentName, Modifier.size(32.dp))
                            Column {
                                Text(
                                    if (screen == MuseScreen.CHAT) {
                                        if (activeRoomTitle == "Main chat") agentName else "$agentName · $activeRoomTitle"
                                    } else {
                                        screen.title()
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (busy) "Working on your request…" else "Ready · $activeModelLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (busy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.semantics { contentDescription = "Open Muse navigation" },
                        ) {
                            Icon(Icons.Rounded.Menu, contentDescription = "Open menu")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            showNewSideChat = true
                        }) {
                            Icon(Icons.Rounded.AddComment, contentDescription = "New side chat")
                        }
                        IconButton(onClick = { go(MuseScreen.ACTIVITY) }) {
                            Icon(Icons.Rounded.MoreHoriz, contentDescription = "Activity and stage")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    BottomItem(Icons.Rounded.ChatBubbleOutline, "Chat", screen == MuseScreen.CHAT) { go(MuseScreen.CHAT) }
                    BottomItem(Icons.Rounded.DynamicFeed, "Feed", screen == MuseScreen.FEED) { go(MuseScreen.FEED) }
                    BottomItem(Icons.Rounded.Lightbulb, "Ideas", screen == MuseScreen.IDEAS) { go(MuseScreen.IDEAS) }
                    BottomItem(Icons.Rounded.Flag, "Goals", screen == MuseScreen.GOALS) { go(MuseScreen.GOALS) }
                    BottomItem(Icons.Rounded.FolderOpen, "Library", screen == MuseScreen.LIBRARY) { go(MuseScreen.LIBRARY) }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (screen) {
                    MuseScreen.CHAT -> ChatHome(
                        agentName = agentName,
                        priorTurns = priorTurns,
                        priorTurnMeta = priorTurnMeta,
                        activePrompt = activePrompt,
                        response = response,
                        citations = activeCitationsLabel,
                        action = activeActionPreview,
                        busy = busy,
                        openCommitments = openCommitmentsCount,
                        status = status,
                        activeModelLabel = activeModelLabel,
                        speechReady = speechOutputReady,
                        speechPreparing = speechOutputInitializing,
                        prompt = prompt,
                        hasAttachment = hasAttachment,
                        onPromptChange = onPromptChange,
                        onSend = onSend,
                        onStop = onStop,
                        onVoice = onVoice,
                        onAttach = onAttach,
                        onSpeak = onSpeakResponse,
                        onStopSpeech = onStopSpeech,
                        onOpenAction = onOpenActionPreview,
                        onOpenToday = onOpenToday,
                        onOpenKnowledge = onOpenKnowledge,
                        onOpenModels = onOpenModels,
                        onCreateSpace = { showCreateSpace = true },
                    )
                    MuseScreen.SEARCH -> SearchScreen(
                        facts = liveFacts,
                        commitments = liveCommitments,
                        priorTurns = priorTurns,
                        onOpenInChat = { q -> onPromptChange(q); go(MuseScreen.CHAT) },
                    )
                    MuseScreen.FEED -> FeedScreen(
                        commitments = liveCommitments,
                        status = status,
                        onOpenToday = onOpenToday,
                        onIdea = { onPromptChange(it); go(MuseScreen.CHAT) },
                    )
                    MuseScreen.IDEAS -> IdeasScreen(onIdea = { onPromptChange(it); go(MuseScreen.CHAT) })
                    MuseScreen.GOALS -> GoalsScreen(
                        commitments = liveCommitments,
                        onOpenToday = onOpenToday,
                        onIdea = { onPromptChange(it); go(MuseScreen.CHAT) },
                    )
                    MuseScreen.LIBRARY -> LibraryScreen(
                        spaces = spaces,
                        factsCount = liveFacts.size,
                        onOpenSpace = { sp -> selectedSpace = sp; go(MuseScreen.SPACES) },
                        onOpenKnowledge = onOpenKnowledge,
                        onOpenResearch = onOpenResearch,
                        onCreateSpace = { showCreateSpace = true },
                    )
                    MuseScreen.SPACES -> SpacesScreen(
                        spaces = spaces,
                        selectedSpace = selectedSpace,
                        onSelectSpace = { selectedSpace = it },
                        onCreate = { showCreateSpace = true },
                        onAddSpaceItem = { sp, entry ->
                            spaces = spaces.map {
                                if (it.id == sp.id) it.copy(items = it.items + entry) else it
                            }
                            selectedSpace = spaces.firstOrNull { it.id == sp.id }
                            saveSpaces(musePrefs, spaces)
                        },
                        onDeleteSpace = { sp ->
                            spaces = spaces.filterNot { it.id == sp.id }
                            if (selectedSpace?.id == sp.id) selectedSpace = null
                            saveSpaces(musePrefs, spaces)
                        },
                        onOpenInChat = { onPromptChange(it); go(MuseScreen.CHAT) },
                    )
                    MuseScreen.ACTIVITY -> ActivityScreen(
                        agentName = agentName,
                        busy = busy,
                        status = status,
                        activePrompt = activePrompt,
                        response = response,
                        onStop = onStop,
                        onOpenStage = { showStageSheet = true },
                    )
                    MuseScreen.APPROVALS -> ApprovalsScreen(
                        active = activeActionPreview,
                        onOpen = onOpenActionPreview,
                        onOpenSafety = onOpenWorkspace,
                    )
                    MuseScreen.IDENTITY -> IdentityScreen(
                        agentName = agentName,
                        factsCount = liveFacts.size,
                        onCustomize = {
                            agentNameDraft = agentName
                            showCustomizeAgent = true
                        },
                        onOpenKnowledge = onOpenKnowledge,
                    )
                }
            }
        }
    }

    if (showStageSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showStageSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AgentAvatar(agentName, Modifier.size(40.dp))
                    Column(Modifier.weight(1f)) {
                        Text("$agentName · Live Stage", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (busy) "Executing on-device" else "Idle · Local-first runtime",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (busy) {
                        Button(onClick = { onStop(); showStageSheet = false }) { Text("Stop") }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DetailCard(
                    title = if (busy) "Active step" else "Last activity",
                    detail = status.ifBlank { "Ready when you are." },
                    label = "$activeModelLabel · $activePersonaLabel",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            showStageSheet = false
                            onOpenModelPersonaSheet()
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Model & Persona") }
                    Button(
                        onClick = {
                            showStageSheet = false
                            go(MuseScreen.APPROVALS)
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Approvals") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = {
                            showStageSheet = false
                            go(MuseScreen.IDENTITY)
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Identity & Memory") }
                    TextButton(
                        onClick = {
                            showStageSheet = false
                            onOpenWorkspace()
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Safety & Audit") }
                }
            }
        }
    }

    if (showCreateSpace) {
        AlertDialog(
            onDismissRequest = { showCreateSpace = false },
            title = { Text("Create a Space") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = spaceTitleDraft,
                        onValueChange = { spaceTitleDraft = it.take(60) },
                        label = { Text("Space name") },
                        placeholder = { Text("e.g. Trip budget tracker") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = spaceDescDraft,
                        onValueChange = { spaceDescDraft = it.take(240) },
                        label = { Text("What should this Space do?") },
                        placeholder = { Text("Track expenses, dates, and action items") },
                        minLines = 2,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val title = spaceTitleDraft.trim()
                        if (title.isNotEmpty()) {
                            val newSpace = MuseSpaceItem(
                                id = "space-${System.currentTimeMillis()}",
                                title = title,
                                description = spaceDescDraft.trim().ifBlank { "Personal Space workspace" },
                            )
                            spaces = spaces + newSpace
                            selectedSpace = newSpace
                            saveSpaces(musePrefs, spaces)
                        }
                        spaceTitleDraft = ""
                        spaceDescDraft = ""
                        showCreateSpace = false
                        go(MuseScreen.SPACES)
                    },
                    enabled = spaceTitleDraft.isNotBlank(),
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateSpace = false }) { Text("Cancel") } },
        )
    }

    if (showNewSideChat) {
        AlertDialog(
            onDismissRequest = { showNewSideChat = false },
            title = { Text("Start a Side Chat") },
            text = {
                OutlinedTextField(
                    value = sideChatDraft,
                    onValueChange = { sideChatDraft = it.take(48) },
                    label = { Text("Room topic") },
                    placeholder = { Text("e.g. Research, Trip planning, Mail room") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = sideChatDraft.trim().ifBlank { "Side chat ${sideChats.size + 1}" }
                        if (name !in sideChats) sideChats = sideChats + name
                        activeRoomTitle = name
                        sideChatDraft = ""
                        showNewSideChat = false
                        onNewSession()
                        go(MuseScreen.CHAT)
                    },
                ) { Text("Open room") }
            },
            dismissButton = { TextButton(onClick = { showNewSideChat = false }) { Text("Cancel") } },
        )
    }

    if (showCustomizeAgent) {
        AlertDialog(
            onDismissRequest = { showCustomizeAgent = false },
            title = { Text("Customize your agent") },
            text = {
                OutlinedTextField(
                    value = agentNameDraft,
                    onValueChange = { agentNameDraft = it.take(32) },
                    label = { Text("Agent name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = agentNameDraft.trim().ifBlank { "Zalmoxis" }
                        agentName = clean
                        musePrefs.edit().putString("agent_name", clean).apply()
                        showCustomizeAgent = false
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCustomizeAgent = false }) { Text("Cancel") } },
        )
    }
}

private fun MuseScreen.title(): String = when (this) {
    MuseScreen.CHAT -> "Chat"
    MuseScreen.SEARCH -> "Search"
    MuseScreen.FEED -> "Feed"
    MuseScreen.IDEAS -> "Ideas"
    MuseScreen.GOALS -> "Goals"
    MuseScreen.LIBRARY -> "Library"
    MuseScreen.SPACES -> "Spaces"
    MuseScreen.ACTIVITY -> "Activity"
    MuseScreen.APPROVALS -> "Approvals"
    MuseScreen.IDENTITY -> "Identity"
}

@Composable
private fun AgentAvatar(name: String, modifier: Modifier = Modifier) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Z"
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
        Box(contentAlignment = Alignment.Center) {
            Text(initial, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DrawerItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RowScope.BottomItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

@Composable
private fun ChatHome(
    agentName: String,
    priorTurns: List<Pair<String, String>>,
    priorTurnMeta: Map<Int, com.zalmoxis.app.ui.ChatTurnMeta>,
    activePrompt: String,
    response: String,
    citations: String?,
    action: ActionPreviewRequest?,
    busy: Boolean,
    openCommitments: Int,
    status: String,
    activeModelLabel: String,
    speechReady: Boolean,
    speechPreparing: Boolean,
    prompt: String,
    hasAttachment: Boolean,
    onPromptChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onVoice: () -> Unit,
    onAttach: () -> Unit,
    onSpeak: () -> Unit,
    onStopSpeech: () -> Unit,
    onOpenAction: (ActionPreviewRequest) -> Unit,
    onOpenToday: () -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenModels: () -> Unit,
    onCreateSpace: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        if (status.isNotBlank()) {
            val modelUnavailable = activeModelLabel == "No model" ||
                status.contains("local model", ignoreCase = true) ||
                status.contains("model first", ignoreCase = true)
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = if (modelUnavailable) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        status,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (modelUnavailable) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (modelUnavailable) {
                        TextButton(onClick = onOpenModels) { Text("Models") }
                    }
                }
            }
        }
        if (priorTurns.isEmpty() && activePrompt.isBlank() && response.isBlank()) {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("What can $agentName take care of?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Think, remember, research, or run local actions on this device.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                item { QuickPrompt("Plan my day", "Turn local commitments into a focused schedule") { onPromptChange("Plan my day") } }
                item { QuickPrompt("Search my knowledge", "Find facts in your local documents and memory") { onOpenKnowledge() } }
                item { QuickPrompt("Create a Space", "Build a personal tracker or board") { onCreateSpace() } }
                item { QuickPrompt("Talk with $agentName", "Start a live on-device voice conversation") { onVoice() } }
                item {
                    Card(
                        onClick = onOpenToday,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Today", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(
                                if (openCommitments == 0) "Nothing needs your attention yet."
                                else "$openCommitments commitment${if (openCommitments == 1) "" else "s"} waiting for review.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        } else {
            Column(Modifier.weight(1f)) {
                com.zalmoxis.app.ui.ChatCanvas(
                    priorTurns = priorTurns,
                    priorTurnMeta = priorTurnMeta,
                    activePrompt = activePrompt,
                    response = response,
                    activeCitationsLabel = citations,
                    activeActionPreview = action,
                    busy = busy,
                    openCommitmentsCount = openCommitments,
                    speechOutputReady = speechReady,
                    speechOutputInitializing = speechPreparing,
                    onToday = onOpenToday,
                    onKnowledge = onOpenKnowledge,
                    onModels = onOpenModels,
                    onVoice = onVoice,
                    onSpeakResponse = onSpeak,
                    onStopSpeech = onStopSpeech,
                    onOpenActionPreview = onOpenAction,
                    modifier = Modifier.weight(1f),
                )
                if (!busy && response.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AssistChip(
                            onClick = { onPromptChange("Remind me to follow up on this tomorrow") },
                            label = { Text("Create reminder", style = MaterialTheme.typography.labelSmall) },
                        )
                        AssistChip(
                            onClick = onCreateSpace,
                            label = { Text("Turn into a Space", style = MaterialTheme.typography.labelSmall) },
                        )
                        AssistChip(
                            onClick = { onPromptChange("Summarize this into 3 next steps") },
                            label = { Text("Next steps", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        }
        AgentComposer(prompt, hasAttachment, onPromptChange, busy, onSend, onStop, onAttach, onVoice)
    }
}

@Composable
private fun AgentComposer(
    prompt: String,
    hasAttachment: Boolean,
    onPromptChange: (String) -> Unit,
    busy: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttach: () -> Unit,
    onVoice: () -> Unit,
) {
    Surface(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (hasAttachment) {
                Text(
                    "Media attached — ready to send",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 18.dp, top = 8.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onAttach, enabled = !busy) {
                    Icon(Icons.Rounded.Add, contentDescription = "Attach or ingest")
                }
                TextField(
                    value = prompt,
                    onValueChange = onPromptChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Message…", maxLines = 1) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (!busy && (prompt.isNotBlank() || hasAttachment)) onSend()
                        },
                    ),
                    colors = TextFieldDefaults.colors(
                        unfocusedContainerColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                )
                val mode = when {
                    busy -> 2
                    prompt.isNotBlank() || hasAttachment -> 1
                    else -> 0
                }
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "muse-composer-btn",
                ) { m ->
                    when (m) {
                        2 -> IconButton(onClick = onStop) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop", tint = MaterialTheme.colorScheme.error)
                        }
                        1 -> Surface(
                            onClick = onSend,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(end = 4.dp).size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Send", modifier = Modifier.size(20.dp))
                            }
                        }
                        else -> IconButton(onClick = onVoice) {
                            Icon(Icons.Rounded.MicNone, contentDescription = "Voice")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPrompt(title: String, detail: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SearchScreen(
    facts: List<MemoryFact>,
    commitments: List<CommitmentRecord>,
    priorTurns: List<Pair<String, String>>,
    onOpenInChat: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val matchingFacts = remember(q, facts) {
        if (q.isBlank()) facts.take(5) else facts.filter { it.text.contains(q, ignoreCase = true) }
    }
    val matchingCommitments = remember(q, commitments) {
        if (q.isBlank()) commitments.take(5) else commitments.filter { it.title.contains(q, ignoreCase = true) }
    }
    val matchingTurns = remember(q, priorTurns) {
        if (q.isBlank()) emptyList() else priorTurns.filter {
            it.first.contains(q, ignoreCase = true) || it.second.contains(q, ignoreCase = true)
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Search", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search memory, goals, or chat…") },
                shape = RoundedCornerShape(24.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (matchingCommitments.isNotEmpty()) {
            item { Text("Goals & commitments", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(matchingCommitments) { c ->
                QuickPrompt(c.title, c.dueLabel ?: c.status.label) { onOpenInChat("Update commitment: ${c.title}") }
            }
        }
        if (matchingFacts.isNotEmpty()) {
            item { Text("Confirmed memory", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(matchingFacts) { f ->
                DetailCard("Memory fact", f.text, f.sourceType)
            }
        }
        if (matchingTurns.isNotEmpty()) {
            item { Text("Chat matches", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(matchingTurns) { (u, a) ->
                QuickPrompt(u, a.take(120)) { onOpenInChat(u) }
            }
        }
    }
}

@Composable
private fun FeedScreen(
    commitments: List<CommitmentRecord>,
    status: String,
    onOpenToday: () -> Unit,
    onIdea: (String) -> Unit,
) {
    val ranked = remember(commitments) { CommitmentEngine.rankForToday(commitments) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Feed", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text("Proactive updates, surfaced commitments, and daily briefs.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            QuickPrompt("Run Daily Brief", "Generate a deterministic zero-LLM summary of your queue") { onIdea("run daily brief") }
        }
        if (ranked.isEmpty()) {
            item { DetailCard("All caught up", status.ifBlank { "No pending commitments in Today." }, "Today") }
        } else {
            items(ranked.take(6)) { item ->
                QuickPrompt(item.record.title, item.whySurfaced) { onOpenToday() }
            }
        }
    }
}

@Composable
private fun IdeasScreen(onIdea: (String) -> Unit) {
    val ideas = listOf(
        "Build a weekly planning board" to "Turn open commitments into a focused weekly schedule",
        "Summarize my latest documents" to "Search and synthesize your local Knowledge vault",
        "Research a topic on GitHub" to "Find repositories and save verified findings locally",
        "Create a reminder for tomorrow" to "Capture a local commitment with due date tracking",
    )
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Ideas", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text("Pick an outcome and let Zalmoxis choose the right local tools.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(ideas) { (title, detail) ->
            QuickPrompt(title, detail) { onIdea(title) }
        }
    }
}

@Composable
private fun GoalsScreen(
    commitments: List<CommitmentRecord>,
    onOpenToday: () -> Unit,
    onIdea: (String) -> Unit,
) {
    val categories = listOf("All", "Productivity", "Finance", "Health", "Career", "Other")
    var selectedCategory by rememberSaveable { mutableStateOf("All") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Goals", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text("Long-running commitments and plans stay organized here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { cat ->
                    FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat) })
                }
            }
        }
        item {
            QuickPrompt(
                "Today & Commitments (${commitments.size} open)",
                "Review, complete, snooze, or edit your local commitments",
            ) { onOpenToday() }
        }
        items(commitments.take(8)) { c ->
            QuickPrompt(c.title, "${c.status.label}${c.dueLabel?.let { " · Due $it" } ?: ""}") { onOpenToday() }
        }
        item {
            QuickPrompt("Plan my day", "Create a focus time-block schedule from open goals") { onIdea("plan my day") }
        }
    }
}

@Composable
private fun LibraryScreen(
    spaces: List<MuseSpaceItem>,
    factsCount: Int,
    onOpenSpace: (MuseSpaceItem) -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenResearch: () -> Unit,
    onCreateSpace: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Library", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    Text("Spaces, local documents, memory files, and research.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = onCreateSpace) { Text("New Space") }
            }
        }
        item { QuickPrompt("Knowledge & Memory ($factsCount facts)", "Browse PDFs, notes, wiki pages, and confirmed facts") { onOpenKnowledge() } }
        item { QuickPrompt("Research workspace", "Inspect GitHub & public web findings and citations") { onOpenResearch() } }
        if (spaces.isNotEmpty()) {
            item { Text("Your Spaces (${spaces.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(spaces) { sp ->
                QuickPrompt(sp.title, "${sp.description} · ${sp.items.size} item(s)") { onOpenSpace(sp) }
            }
        }
    }
}

@Composable
private fun SpacesScreen(
    spaces: List<MuseSpaceItem>,
    selectedSpace: MuseSpaceItem?,
    onSelectSpace: (MuseSpaceItem?) -> Unit,
    onCreate: () -> Unit,
    onAddSpaceItem: (MuseSpaceItem, String) -> Unit,
    onDeleteSpace: (MuseSpaceItem) -> Unit,
    onOpenInChat: (String) -> Unit,
) {
    var itemDraft by rememberSaveable { mutableStateOf("") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (selectedSpace != null) {
            item {
                TextButton(onClick = { onSelectSpace(null) }) { Text("← All Spaces") }
                Text(selectedSpace.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                Text(selectedSpace.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = itemDraft,
                        onValueChange = { itemDraft = it },
                        placeholder = { Text("Add entry to ${selectedSpace.title}…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            if (itemDraft.isNotBlank()) {
                                onAddSpaceItem(selectedSpace, itemDraft.trim())
                                itemDraft = ""
                            }
                        },
                        enabled = itemDraft.isNotBlank(),
                    ) { Text("Add") }
                }
            }
            items(selectedSpace.items) { entry ->
                DetailCard(entry, "Saved in ${selectedSpace.title}", "Space item")
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onOpenInChat("Help me update my '${selectedSpace.title}' Space") }) { Text("Ask in Chat") }
                    TextButton(onClick = { onDeleteSpace(selectedSpace) }) { Text("Delete Space") }
                }
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Spaces", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        Text("Personal mini-apps & boards shaped around your routines.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = onCreate) { Text("Create") }
                }
            }
            items(spaces) { sp ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        QuickPrompt(sp.title, "${sp.description} · ${sp.items.size} entry(s)") { onSelectSpace(sp) }
                    }
                    IconButton(onClick = { onDeleteSpace(sp) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete space")
                    }
                }
            }
            if (spaces.isEmpty()) {
                item {
                    DetailCard("No Spaces yet", "Tap Create to build a tracker, checklist, or project board.", "Spaces")
                }
            }
        }
    }
}

@Composable
private fun ActivityScreen(
    agentName: String,
    busy: Boolean,
    status: String,
    activePrompt: String,
    response: String,
    onStop: () -> Unit,
    onOpenStage: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Activity", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    Text("A transparent record of what $agentName is doing.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (busy) Button(onClick = onStop) { Text("Stop") } else TextButton(onClick = onOpenStage) { Text("Stage") }
            }
        }
        item {
            DetailCard(
                if (busy) "Working now" else "Last known state",
                if (busy) activePrompt.ifBlank { "Processing your request" } else status.ifBlank { "Ready" },
                if (busy) "In progress" else "Complete",
            )
        }
        if (response.isNotBlank()) item { DetailCard("Latest result", response.take(240), "Chat") }
        item { DetailCard("Local-first runtime", "Conversation, memory, and offline tools remain on this device unless you explicitly choose a remote route.", "Protected") }
    }
}

@Composable
private fun ApprovalsScreen(
    active: ActionPreviewRequest?,
    onOpen: (ActionPreviewRequest) -> Unit,
    onOpenSafety: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Approvals", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text("Review consequential actions and autonomy permissions before they run.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (active == null) {
            item { DetailCard("No pending approvals", "Zalmoxis has not requested a consequential action.", "Clear") }
        } else {
            item {
                Card(onClick = { onOpen(active) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(active.title, fontWeight = FontWeight.SemiBold)
                        Text(active.expectedEffect, style = MaterialTheme.typography.bodySmall)
                        Text("Review action", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        item { QuickPrompt("Safety, Autonomy & Audit Controls", "Manage emergency panic stop, autonomy tiers, and audit ledger") { onOpenSafety() } }
    }
}

@Composable
private fun IdentityScreen(
    agentName: String,
    factsCount: Int,
    onCustomize: () -> Unit,
    onOpenKnowledge: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Identity & memory", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text("Make $agentName consistent, inspectable, and yours.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { QuickPrompt("Agent name & avatar: $agentName", "Tap to rename your personal agent") { onCustomize() } }
        item { DetailCard("Privacy boundary", "All memory, facts, and local workflows remain in private on-device SQLite storage.", "Local-first") }
        item { QuickPrompt("Memory facts ($factsCount confirmed)", "Review, edit, import, or export confirmed memory facts") { onOpenKnowledge() } }
    }
}

@Composable
private fun DetailCard(title: String, detail: String, label: String) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun loadSavedSpaces(raw: String?): List<MuseSpaceItem> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            val itemsArr = obj.optJSONArray("items") ?: JSONArray()
            MuseSpaceItem(
                id = obj.getString("id"),
                title = obj.getString("title"),
                description = obj.optString("description", ""),
                items = (0 until itemsArr.length()).map { j -> itemsArr.getString(j) },
            )
        }
    }.getOrDefault(emptyList())
}

private fun saveSpaces(prefs: android.content.SharedPreferences, spaces: List<MuseSpaceItem>) {
    val arr = JSONArray()
    spaces.forEach { sp ->
        arr.put(
            JSONObject().apply {
                put("id", sp.id)
                put("title", sp.title)
                put("description", sp.description)
                put("items", JSONArray(sp.items))
            }
        )
    }
    prefs.edit().putString("spaces_json", arr.toString()).apply()
}
