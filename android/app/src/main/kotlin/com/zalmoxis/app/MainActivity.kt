package com.zalmoxis.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.zalmoxis.app.ui.AssistantActivity
import com.zalmoxis.app.ui.ChatConversationScreen
import com.zalmoxis.app.ui.ChatScreenMessage
import com.zalmoxis.app.ui.ConversationHistoryScreen
import com.zalmoxis.app.ui.ImmersiveVoiceScreen
import com.zalmoxis.app.ui.assistantActivityForRuntime
import com.zalmoxis.app.ui.toChatScreenMessage
import com.zalmoxis.app.ui.voiceSessionStateFromRuntime

class MainActivity : ComponentActivity() {
    private val incomingShare = mutableStateOf<String?>(null)
    private val incomingQuickAction = mutableStateOf<String?>(null)
    private val memoryTrimNotice = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingShare.value = AgentBridgeHandoff.extractIncoming(intent)
        incomingQuickAction.value = intent.getStringExtra("zalmoxis_quick_action")
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when (AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.handleTrimMemory(level)) {
            AdaptiveModelLoadPolicy.TrimAction.RELEASE_ALL_RUNTIMES -> {
                memoryTrimNotice.value =
                    "Android reported severe memory pressure; unloaded cached runtime weights while preserving local memory."
            }
            AdaptiveModelLoadPolicy.TrimAction.RELEASE_AUXILIARY_CACHES -> {
                memoryTrimNotice.value =
                    "Android reported moderate memory pressure; released cached voice and verification buffers."
            }
            AdaptiveModelLoadPolicy.TrimAction.NONE -> Unit
        }
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.handleTrimMemory(AdaptiveModelLoadPolicy.TRIM_COMPLETE)
        memoryTrimNotice.value =
            "Android reported low memory; unloaded cached runtime weights while preserving local memory."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.zalmoxis.app.proactive.BackgroundCommitmentWorker.ensureScheduled(this)
        incomingShare.value = AgentBridgeHandoff.extractIncoming(intent)
        incomingQuickAction.value = intent?.getStringExtra("zalmoxis_quick_action")
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = ZalmoxisDarkColors.background.toArgb()
            window.navigationBarColor = ZalmoxisDarkColors.background.toArgb()
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent {
            val appearance = remember { ZalmoxisAppearancePreferences.get(this) }
            val themeMode by appearance.themeMode
            val isDarkTheme = when (themeMode) {
                ZalmoxisThemeMode.SYSTEM -> isSystemInDarkTheme()
                ZalmoxisThemeMode.LIGHT -> false
                ZalmoxisThemeMode.DARK -> true
            }
            ZalmoxisTheme(themeMode = themeMode) {
                val barsColor = MaterialTheme.colorScheme.background.toArgb()
                SideEffect {
                    window.statusBarColor = barsColor
                    window.navigationBarColor = barsColor
                    WindowInsetsControllerCompat(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDarkTheme
                        isAppearanceLightNavigationBars = !isDarkTheme
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) { ZalmoxisHome(
                    incomingSharedText = incomingShare.value,
                    onSharedTextHandled = { incomingShare.value = null },
                    incomingQuickAction = incomingQuickAction.value,
                    onQuickActionHandled = { incomingQuickAction.value = null },
                    memoryTrimNotice = memoryTrimNotice.value,
                    onMemoryTrimHandled = { memoryTrimNotice.value = null },
                ) }
            }
        }
    }
}

/** Explicit user research commands route to scoped research; ordinary chat stays local. */
private val RESEARCH_SAVE_DIRECTIVE = Regex(
    "\\s+and\\s+(?:save|add|store)\\s+(?:the\\s+)?(?:findings|results|sources|relevant\\s+information)" +
        "(?:\\s+(?:to|in|into)\\s+(?:my\\s+)?(?:knowledge|database))?[.!]?\\s*$",
    RegexOption.IGNORE_CASE,
)

private val CHAT_WEB_LINK = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
private val CHAT_LINK_INSPECTION_INTENT = Regex(
    "\\b(?:look\\s+(?:at|over)|take\\s+a\\s+look(?:\\s+at)?|check(?:\\s+out)?|review|inspect|open|read|analy[sz]e|summari[sz]e|explain|describe|investigate|research|fetch|visit|go\\s+through|walk\\s+me\\s+through|tell\\s+me\\s+about|use\\s+this\\s+(?:link|url)|what(?:'s|\\s+is)\\s+(?:this|the\\s+(?:page|link|repository|repo)))\\b",
    RegexOption.IGNORE_CASE,
)

private fun explicitWebLinkFromChat(message: String): String? {
    val match = CHAT_WEB_LINK.find(message) ?: return null
    val url = match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}').substringBefore('#')
    val surroundingText = message.removeRange(match.range).trim()
    if (surroundingText.isNotEmpty() && !CHAT_LINK_INSPECTION_INTENT.containsMatchIn(surroundingText)) {
        return null
    }
    return url.takeIf { it.length <= 2048 }
}

internal fun researchTopicFromChat(message: String): String? {
    explicitWebLinkFromChat(message)?.let { return it }
    val normalized = message.trim().trimEnd('.', '?', '!').trim()
    val patterns = listOf(
        Regex(
            "^(?:please\\s+)?(?:research|search(?:(?:\\s+the)?\\s+(?:web|internet)|\\s+online)?\\s+for|find (?:github )?repositories (?:for|about)|look up)\\s+(.{3,160})$",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            "^(?:can|could|would) you (?:please\\s+)?(?:search|research|look up)\\s+(?:the\\s+)?(?:web|internet|online)\\s+for\\s+(.{3,160})$",
            RegexOption.IGNORE_CASE,
        ),
    )
    val topic = patterns.firstNotNullOfOrNull { it.matchEntire(normalized)?.groupValues?.get(1) } ?: return null
    return topic.replace(RESEARCH_SAVE_DIRECTIVE, "").trim()
        .takeIf { it.length in 3..160 }
}

internal fun isWebSearchCapabilityQuestion(message: String): Boolean {
    val normalized = message.trim().trimEnd('.', '?', '!').trim()
    return Regex(
        "^(?:(?:can|could|would) you|are you able to) (?:please )?(?:search|research|look up) (?:the )?(?:internet|web|online)$",
        RegexOption.IGNORE_CASE,
    ).matches(normalized)
}

internal fun hasResearchSaveDirective(message: String): Boolean =
    researchTopicFromChat(message) != null && RESEARCH_SAVE_DIRECTIVE.containsMatchIn(message)


private enum class HomeTab(val title: String) {
    TODAY("Today"),
    CHAT("Chat"),
    VOICE("Voice"),
    KNOWLEDGE("Knowledge"),
    DOWNLOADS("Models"),
    WORKSPACE("Workspace"),
    RESEARCH("Research"),
    AGENT_BRIDGE("Agent Bridge"),
    SETTINGS("Settings"),
}

@Composable
private fun ZalmoxisHome(
    incomingSharedText: String?,
    onSharedTextHandled: () -> Unit,
    incomingQuickAction: String? = null,
    onQuickActionHandled: () -> Unit = {},
    memoryTrimNotice: String? = null,
    onMemoryTrimHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appearance = remember(context) { ZalmoxisAppearancePreferences.get(context) }
    val themeMode by appearance.themeMode
    var session by remember { mutableStateOf<OnDeviceInferenceRuntime?>(null) }
    var models by remember { mutableStateOf(emptyList<LocalModel>()) }
    var modelName by remember { mutableStateOf<String?>(null) }
    var modelSha256 by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Choose a compatible .litertlm or .gguf file stored on this device.") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var imageFile by remember { mutableStateOf<File?>(null) }
    val conversationStore = remember(context) { ConversationStore(context) }
    var activeConversationId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeConversationTitle by rememberSaveable { mutableStateOf(ConversationStore.DEFAULT_TITLE) }
    var chatScreenMessages by remember { mutableStateOf(emptyList<ChatScreenMessage>()) }
    var availableConversations by remember { mutableStateOf(emptyList<StoredConversation>()) }
    var conversationHistoryQuery by rememberSaveable { mutableStateOf("") }
    var includeArchivedConversations by rememberSaveable { mutableStateOf(false) }
    var showConversationHistory by rememberSaveable { mutableStateOf(false) }
    var editingConversationMessageId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingAssistantMessageId by remember { mutableStateOf<String?>(null) }
    var pendingAssistantConversationId by remember { mutableStateOf<String?>(null) }
    var failedAssistantMessageId by remember { mutableStateOf<String?>(null) }
    var assistantResponseBaseline by remember { mutableStateOf("") }
    var returnToChatFromModels by rememberSaveable { mutableStateOf(false) }
    var settingsInitialCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var speechInput by remember { mutableStateOf<OnDeviceSpeechInput?>(null) }
    var speechActive by remember { mutableStateOf(false) }
    var liveVoice by remember { mutableStateOf(false) }
    var liveVoiceError by remember { mutableStateOf<String?>(null) }
    var livePhase by remember { mutableStateOf("Idle") }
    var liveTranscript by remember { mutableStateOf("") }
    var liveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var liveEpoch by remember { mutableStateOf(0L) }
    var liveInterrupted by remember { mutableStateOf(false) }
    var liveMuted by remember { mutableStateOf(false) }
    var liveDetectedLanguage by remember { mutableStateOf<String?>(null) }
    var liveListenResult by remember { mutableStateOf<kotlinx.coroutines.CompletableDeferred<String>?>(null) }
    var liveAudioRoute by remember { mutableStateOf<VoiceAudioRoute?>(null) }
    var liveCaptions by rememberSaveable { mutableStateOf(true) }
    var liveMetrics by remember { mutableStateOf("") }
    var liveToolsAllowed by rememberSaveable { mutableStateOf(false) }
    var liveTurnJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var liveBargeInput by remember { mutableStateOf<OnDeviceSpeechInput?>(null) }
    var liveBargeEnabled by rememberSaveable { mutableStateOf(true) }
    var liveBackgroundEnabled by rememberSaveable { mutableStateOf(false) }
    val speechPreferences = remember(context) {
        context.getSharedPreferences("zalmoxis_speech", Context.MODE_PRIVATE)
    }
    var voiceMode by remember { mutableStateOf(VoiceMode.read(speechPreferences.getString("voice_mode",null))) }
    var preferredPack by remember { mutableStateOf(speechPreferences.getString("voice_pack",null)) }
    var preferKokoro by remember { mutableStateOf(speechPreferences.getBoolean("prefer_kokoro", false)) }
    var kokoroVoiceId by remember { mutableStateOf(speechPreferences.getString("kokoro_voice_id", null)) }
    var dictationLanguage by rememberSaveable {
        mutableStateOf(speechPreferences.getString("dictation_language", "system") ?: "system")
    }
    var dictationMenuExpanded by remember { mutableStateOf(false) }
    val dictationOptions = listOf(
        "system" to "Device language",
        "en-US" to "English (US)",
        "en-GB" to "English (UK)",
        "fr-FR" to "Français",
        "ro-RO" to "Română",
        "es-ES" to "Español",
        "de-DE" to "Deutsch",
        "it-IT" to "Italiano",
        "pt-BR" to "Português (Brasil)",
        "hi-IN" to "हिन्दी",
        "zh-CN" to "中文",
        "ja-JP" to "日本語",
    )
    val dictationLanguageLabel = dictationOptions.firstOrNull { it.first == dictationLanguage }?.second
        ?: dictationLanguage
    var speechOutput by remember { mutableStateOf<OfflineSpeechOutput?>(null) }
    var speechOutputReady by remember { mutableStateOf(false) }
    var speechOutputInitializing by remember { mutableStateOf(false) }
    var response by remember { mutableStateOf("") }
    var activePrompt by remember { mutableStateOf("") }
    var priorTurns by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var pendingDeleteModel by remember { mutableStateOf<LocalModel?>(null) }
    var expandedModel by remember { mutableStateOf<String?>(null) }
    var metrics by remember { mutableStateOf("") }
    var benchmarkSummary by remember { mutableStateOf("") }
    var latestBenchmarkFile by remember { mutableStateOf<File?>(null) }
    var lastInferenceRecord by remember { mutableStateOf<InferenceBenchmarkRecord?>(null) }
    var pendingToolApproval by remember { mutableStateOf<com.zalmoxis.app.security.ActionPreviewRequest?>(null) }
    var pendingModelToolApproval by remember { mutableStateOf<PendingModelToolApproval?>(null) }
    var pendingToolProposal by remember { mutableStateOf<com.zalmoxis.app.execution.ProposedToolAction?>(null) }
    var pendingSkillProposal by remember { mutableStateOf<com.zalmoxis.app.skills.SkillActionProposal?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        ModelToolApprovalBroker.requests.collect { request ->
            pendingModelToolApproval = request
            pendingToolApproval = request.request
        }
    }
    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.TODAY) }
    var workspaceDestination by rememberSaveable { mutableStateOf("HUB") }
    var workspaceReturnFromKnowledge by rememberSaveable { mutableStateOf(false) }
    var previousSettingsTab by rememberSaveable { mutableStateOf(HomeTab.TODAY.name) }
    var showSettingsDiagnostics by rememberSaveable { mutableStateOf(false) }
    var settingsDestinationActive by rememberSaveable { mutableStateOf(false) }
    val openSettings = {
        if (selectedTab != HomeTab.SETTINGS) previousSettingsTab = selectedTab.name
        showSettingsDiagnostics = false
        settingsDestinationActive = false
        settingsInitialCategory = null
        selectedTab = HomeTab.SETTINGS
    }
    val deviceSnapshot = remember(selectedTab, busy) {
        runCatching { DeviceQualificationInspector.capture(context) }.getOrElse {
            DeviceSnapshot(0.0, 0L, false, null, false, false, ThermalTier.NOMINAL)
        }
    }
    val inferenceBudget = remember(deviceSnapshot) { DeviceQualificationPolicy.evaluateBudget(deviceSnapshot) }
    var confirmExit by remember { mutableStateOf(false) }

    // Android's back gesture is triggered by swiping inward from either screen edge.
    // The app uses Compose tabs rather than navigation destinations, so without
    // this handler Android finishes the Activity even when another tab is visible.
    BackHandler(enabled = true) {
        if (showConversationHistory) {
            showConversationHistory = false
        } else if (workspaceReturnFromKnowledge) {
            selectedTab = HomeTab.WORKSPACE
            workspaceReturnFromKnowledge = false
        } else if (selectedTab == HomeTab.WORKSPACE && workspaceDestination != "HUB") {
            workspaceDestination = "HUB"
        } else if (selectedTab == HomeTab.SETTINGS && showSettingsDiagnostics) {
            showSettingsDiagnostics = false
        } else if (settingsDestinationActive) {
            selectedTab = HomeTab.SETTINGS
            settingsDestinationActive = false
        } else if (returnToChatFromModels) {
            selectedTab = HomeTab.CHAT
            returnToChatFromModels = false
        } else if (selectedTab == HomeTab.TODAY) {
            confirmExit = true
        } else {
            selectedTab = runCatching {
                HomeTab.valueOf(
                    AppNavigationPolicy.backDestination(selectedTab.name, previousSettingsTab),
                )
            }.getOrDefault(HomeTab.TODAY)
        }
    }
    var researchTopic by rememberSaveable { mutableStateOf("") }
    var researchSaveRequested by rememberSaveable { mutableStateOf(false) }
    var researchGithubOnly by rememberSaveable { mutableStateOf(false) }
    var availableAppUpdate by remember { mutableStateOf<AppUpdate?>(null) }
    val memoryCore = remember(context) { LocalMemoryCore(context) }
    var autonomyTier by remember { mutableStateOf(com.zalmoxis.app.execution.AutonomyTier.ASSIST) }
    var emergencyStopActive by remember { mutableStateOf(false) }
    var commitmentsVersion by remember { mutableStateOf(0) }
    var openCommitmentsCount by remember { mutableStateOf(0) }
    var activeInferenceJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val todayScrollState = rememberScrollState()
    val chatScrollState = rememberScrollState()
    val knowledgeScrollState = rememberScrollState()
    val downloadsScrollState = rememberScrollState()
    val settingsScrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        runCatching { GitHubAppUpdates.check(context) }
            .onSuccess { availableAppUpdate = it }
        runCatching { memoryCore.getAutonomySettings() }
            .onSuccess { settings ->
                autonomyTier = settings.tier
                emergencyStopActive = settings.emergencyStopActive
                LocalMcpState.setEmergencyStop(settings.emergencyStopActive)
            }
    }
    LaunchedEffect(commitmentsVersion) {
        runCatching {
            memoryCore.listCommitments(
                MemoryScopePolicy.PERSONAL_USER,
                MemoryScopePolicy.PERSONAL_CLIENT,
                includeClosed = false,
            )
        }.onSuccess { openList ->
            openCommitmentsCount = CommitmentEngine.rankForToday(openList).size
        }
    }

    val currentSession by rememberUpdatedState(session)
    val currentSpeechInput by rememberUpdatedState(speechInput)
    val currentSpeechOutput by rememberUpdatedState(speechOutput)
    val currentImageFile by rememberUpdatedState(imageFile)
    DisposableEffect(Unit) {
        onDispose {
            currentSession?.close()
            currentSpeechInput?.close()
            currentSpeechOutput?.close()
            currentImageFile?.delete()
        }
    }

    fun startOnDeviceSpeech() {
        try {
            val input = OnDeviceSpeechInput(
                context = context,
                languageTag = dictationLanguage.takeUnless { it == "system" },
                onResult = { recognizedText ->
                    prompt = listOfNotNull(prompt.trim().takeIf { it.isNotEmpty() }, recognizedText)
                        .joinToString(" ")
                    status = "Dictation finished on device."
                    speechActive = false
                    speechInput = null
                },
                onError = { message ->
                    status = message
                    speechActive = false
                    speechInput = null
                },
            )
            speechInput = input
            speechActive = true
            status = "Listening offline · $dictationLanguageLabel."
            input.start()
        } catch (error: Exception) {
            speechInput?.close()
            speechInput = null
            speechActive = false
            status = error.message ?: "Could not start on-device speech recognition."
        }
    }

    fun stopLiveVoice() {
        liveVoiceError = null
        if (!liveVoice) return
        liveEpoch++
        liveVoice = false
        liveJob?.cancel()
        LiveVoiceService.stop(context)
        liveListenResult?.cancel()
        liveAudioRoute?.close()
        liveAudioRoute = null
        liveBargeInput?.close()
        liveBargeInput = null
        speechInput?.close()
        speechInput = null
        speechActive = false
        speechOutput?.close()
        speechOutput = null
        speechOutputReady = false
        livePhase = "Idle"
    }

    fun beginLiveVoice() {
        if (emergencyStopActive) {
            liveVoiceError = "Emergency Stop is active. Reset it in Workspace → Safety & Audit Controls first."
            status = liveVoiceError!!
            return
        }
        if (busy || session == null || liveVoice || liveJob?.isCompleted == false) return
        liveVoiceError = null
        speechInput?.close()
        speechInput = null
        speechActive = false
        speechOutput?.close()
        speechOutput = null
        speechOutputReady = false
        speechOutputInitializing = false
        if(liveBackgroundEnabled) {
            try { LiveVoiceService.start(context) } catch(e:Exception) {
                liveVoiceError = "Cannot start background microphone: " + e.message
                status = liveVoiceError!!
                return
            }
        }
        liveMuted = false
        liveDetectedLanguage = null
        liveAudioRoute = VoiceAudioRoute(
            context = context,
            onAudioInterrupted = {
                liveMuted = true
                speechOutput?.stop()
                livePhase = "Paused (audio interrupted)"
            },
        )
        liveMetrics = ""
        liveVoice = true
        val epoch = ++liveEpoch
        liveJob = scope.launch {
            try {
                livePhase = "Preparing voice"
                val output = OfflineSpeechOutput(context, dictationLanguage.takeUnless { it == "system" }?.let(Locale::forLanguageTag) ?: Locale.getDefault(), preferKokoro, kokoroVoiceId, voiceMode, preferredPack) { ready, message ->
                    if (liveEpoch == epoch) {
                        speechOutputReady = ready
                        status = message
                    }
                }
                speechOutput = output
                check(output.awaitReady()) {
                    "No compatible offline voice is ready. Install an offline voice or voice pack and try again."
                }
                var nextTurn: String? = null
                while (liveVoice && liveEpoch == epoch) {
                    while (liveMuted) kotlinx.coroutines.delay(100)
                    livePhase = "Listening"
                    speechActive = true
                    val heard = nextTurn?.also { nextTurn = null } ?: run {
                        val result = kotlinx.coroutines.CompletableDeferred<String>()
                        liveListenResult = result
                        val input = OnDeviceSpeechInput(context,
                            onResult = { result.complete(it) },
                            onError = { if(it.startsWith("No speech")) result.complete("") else result.completeExceptionally(IllegalStateException(it)) },
                            onPartial = { if (!liveMuted) liveTranscript = it },
                            onLanguage = { liveDetectedLanguage = it },
                            onActivity = { active -> if(!liveMuted) livePhase = if(active) "Listening to you" else "Listening" },
                            languageTag = dictationLanguage.takeUnless { it == "system" })
                        speechInput = input
                        try { input.start(); result.await() }
                        finally { input.close(); liveListenResult = null }
                    }
                    speechInput?.close()
                    speechInput = null
                    speechActive = false
                    if (heard.isBlank() || liveMuted) { kotlinx.coroutines.delay(350); continue }
                    if (dictationLanguage == "system") liveDetectedLanguage?.let { output.changeLanguage(Locale.forLanguageTag(it)) }
                    val turnStarted = android.os.SystemClock.elapsedRealtime()
                    var firstText: Long? = null
                    var firstSpeech: Long? = null
                    liveTranscript = heard
                    val voiceConversationId = activeConversationId ?: conversationStore.createConversation(
                        conversationTitleFromFirstMessage(heard),
                    ).let { created ->
                        activeConversationId = created.id
                        activeConversationTitle = created.title
                        created.id
                    }
                    val voiceUserMessage = conversationStore.appendMessage(voiceConversationId, "user", heard)
                    val initialHistory = conversationStore.getMessages(voiceConversationId)
                        .filterNot { it.id == voiceUserMessage.id }
                    if (activePrompt.isNotBlank()) priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                    activePrompt = heard
                    response = ""
                    busy = true
                    livePhase = "Thinking"
                    liveInterrupted = false
                    try {
                        kotlinx.coroutines.coroutineScope {
                            val phrases = kotlinx.coroutines.channels.Channel<String>(8)
                            val interruption = kotlinx.coroutines.CompletableDeferred<String>()
                            var bargeStarted = false
                            var acousticActivity = false
                            var partialCandidate = ""
                            var partialCount = 0
                            val firstDelta = kotlinx.coroutines.CompletableDeferred<Boolean>()
                            val speaker = launch {
                                if (!firstDelta.await()) return@launch
                                if (!liveInterrupted) {
                                    livePhase = "Speaking"
                                    if (firstSpeech == null) firstSpeech = android.os.SystemClock.elapsedRealtime() - turnStarted
                                    if (!liveMuted && liveBargeEnabled && !bargeStarted) {
                                        bargeStarted = true
                                        val listener = OnDeviceSpeechInput(context,
                                            languageTag = dictationLanguage.takeUnless { it == "system" },
                                            duplex = true,
                                            onActivity = { acousticActivity = it },
                                            onPartial = { partial ->
                                                if (VoiceInteractionPolicy.isInterruption(partial, response)) {
                                                    partialCount = if(partial.startsWith(partialCandidate) && partialCandidate.isNotBlank()) partialCount+1 else 1
                                                    partialCandidate=partial
                                                } else { partialCount=0; partialCandidate="" }
                                                if (acousticActivity && partialCount >= 2 && !liveInterrupted && !liveMuted) {
                                                    liveInterrupted = true
                                                    output.stop()
                                                    phrases.cancel()
                                                    liveTurnJob?.cancel()
                                                    livePhase = "Listening to interruption"
                                                }
                                            },
                                            onResult = { text ->
                                                if (VoiceInteractionPolicy.isInterruption(text, response) && !liveMuted) {
                                                    liveInterrupted = true
                                                    output.stop()
                                                    interruption.complete(text)
                                                    liveTurnJob?.cancel()
                                                }
                                            },
                                            onError = { status = "Automatic interruption unavailable; use the interrupt button." })
                                        liveBargeInput = listener
                                        listener.start()
                                    }
                                    if(!liveMuted) output.speakTurn(phrases)
                                }
                            }
                            val generation = launch {
                                val activeSession = checkNotNull(session) { "Load a local model first." }
                                val usesStatefulLiteRt = activeSession.runtimeName == "LiteRT-LM"
                                val spokenPrompt = if (usesStatefulLiteRt) heard else VoiceInteractionPolicy.prompt(heard, dictationLanguage)
                                val toolAnswer = if (liveToolsAllowed) VoiceTools.execute(context, heard) else null
                                if (toolAnswer != null) commitmentsVersion += 1
                                val stream = if (toolAnswer != null) kotlinx.coroutines.flow.flowOf(toolAnswer) else activeSession.stream(
                                    prompt = spokenPrompt,
                                    conversationId = voiceConversationId.takeIf { usesStatefulLiteRt },
                                    initialHistory = initialHistory,
                                ).flowOn(Dispatchers.Default)
                                stream.collect { piece ->
                                    if (firstText == null && piece.isNotBlank()) {
                                        firstText = android.os.SystemClock.elapsedRealtime() - turnStarted
                                        firstDelta.complete(true)
                                    }
                                    response += piece
                                    if (!liveInterrupted && (firstText != null || piece.isNotBlank())) {
                                        phrases.send(piece)
                                    }
                                }
                            }
                            liveTurnJob = generation
                            try {
                                generation.join()
                                firstDelta.complete(false)
                                phrases.close()
                                if (liveInterrupted) speaker.cancel()
                                speaker.join()
                                if (liveInterrupted && bargeStarted && !interruption.isCompleted) {
                                    kotlinx.coroutines.withTimeoutOrNull(2500) { interruption.await() }?.let { nextTurn = it }
                                } else if (interruption.isCompleted) nextTurn = interruption.await()
                            } finally {
                                liveTurnJob = null
                                liveBargeInput?.close()
                                liveBargeInput = null
                                phrases.cancel()
                                speaker.cancel()
                            }
                        }
                        if (response.isNotBlank()) {
                            conversationStore.appendMessage(voiceConversationId, "assistant", response)
                        }
                    } finally { busy = false }
                    liveMetrics = "First text: ${firstText ?: 0} ms · Speech queued: ${firstSpeech ?: 0} ms · Turn: ${android.os.SystemClock.elapsedRealtime() - turnStarted} ms"
                    kotlinx.coroutines.delay(150)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) {
                liveVoiceError = error.message ?: "Voice conversation failed."
                status = liveVoiceError!!
            }
            finally {
                if (liveEpoch == epoch) {
                    speechInput?.close()
                    speechInput = null
                    speechActive = false
                    liveBargeInput?.close()
                    liveBargeInput = null
                    speechOutput?.close()
                    speechOutput = null
                    speechOutputReady = false
                    liveAudioRoute?.close()
                    liveAudioRoute = null
                    liveVoice = false
                    LiveVoiceService.stop(context)
                    livePhase = "Idle"
                }
            }
        }
    }

    LaunchedEffect(selectedTab) { if (selectedTab != HomeTab.VOICE && liveVoice) stopLiveVoice() }
    LaunchedEffect(Unit) {
        var observed=LiveVoiceService.stopSignal.value
        LiveVoiceService.stopSignal.collect { signal ->
            if(signal!=observed && liveVoice && liveBackgroundEnabled) stopLiveVoice()
            observed=signal
        }
    }
    LaunchedEffect(memoryTrimNotice) {
        val notice = memoryTrimNotice ?: return@LaunchedEffect
        status = notice
        onMemoryTrimHandled()
    }

    DisposableEffect(context, liveBackgroundEnabled) {
        val owner = context as? LifecycleOwner
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && (!liveBackgroundEnabled || !LiveVoiceService.running.value)) stopLiveVoice()
            if (event == androidx.lifecycle.Lifecycle.Event.ON_DESTROY) stopLiveVoice()
        }
        owner?.lifecycle?.addObserver(observer)
        val unregisterAux = AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.registerAuxiliaryReleaser {
            if (!liveVoice) {
                speechInput?.close()
                speechInput = null
                speechActive = false
                speechOutput?.close()
                speechOutput = null
                speechOutputReady = false
            }
        }
        val unregisterRuntime = AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.registerRuntimeReleaser {
            stopLiveVoice()
            activeInferenceJob?.cancel()
            activeInferenceJob = null
            val active = session
            session = null
            modelName = null
            modelSha256 = null
            if (active != null) {
                scope.launch(Dispatchers.IO) { runCatching { active.close() } }
            }
        }
        onDispose {
            owner?.lifecycle?.removeObserver(observer)
            unregisterAux()
            unregisterRuntime()
        }
    }

    val livePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && selectedTab == HomeTab.VOICE) beginLiveVoice()
        else {
            liveVoiceError = "Microphone permission is required for live voice."
            status = liveVoiceError!!
        }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startOnDeviceSpeech()
        else status = "Microphone permission was declined. You can still type."
    }

    fun releaseCompetingBuffersBeforeModelLoad() {
        stopLiveVoice()
        speechInput?.close()
        speechInput = null
        speechActive = false
        speechOutput?.close()
        speechOutput = null
        speechOutputReady = false
        AdaptiveModelLoadPolicy.CompetingMemoryCoordinator.releaseAuxiliaryCaches()
    }

    fun loadModel(file: File) {
        if (busy) return
        busy = true
        scope.launch {
            val newRuntime = try {
                LocalInferenceRuntimeFactory.createFor(file)
            } catch (error: Exception) {
                status = error.message ?: "Unsupported model format."
                busy = false
                return@launch
            }
            status = "Verifying model integrity and releasing cached buffers before loading…"
            try {
                val verifiedSha256 = withContext(Dispatchers.IO) {
                    LocalModelCatalog.verify(context, file)
                }
                // Release prior session and competing voice/verification caches BEFORE loading.
                val previousRuntime = session
                session = null
                modelName = null
                modelSha256 = null
                context.getSharedPreferences("model_state", Context.MODE_PRIVATE)
                    .edit().remove("last_model_name").apply()
                releaseCompetingBuffersBeforeModelLoad()
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { previousRuntime?.close() }
                newRuntime.load(context, file)
                session = newRuntime
                modelName = file.name
                modelSha256 = verifiedSha256
                context.getSharedPreferences("model_state", Context.MODE_PRIVATE)
                    .edit().putString("last_model_name", file.name).apply()
                response = ""
                activePrompt = ""
                priorTurns = emptyList()
                metrics = ""
                benchmarkSummary = ""
                latestBenchmarkFile = null
                status = "Ready (${newRuntime.backendName}). Inference stays on this device."
            } catch (error: Exception) {
                if (session === newRuntime) {
                    session = null
                    modelName = null
                    modelSha256 = null
                }
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { runCatching { newRuntime.close() } }
                if (error is kotlinx.coroutines.CancellationException) throw error
                status = error.message ?: "Could not load this model. Choose a compatible model to retry."
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            File(context.cacheDir, "zalmoxis-attachments").deleteRecursively()
        }
        models = withContext(Dispatchers.IO) { runCatching { LocalModelCatalog.list(context) }.getOrDefault(emptyList()) }
        val savedName = context.getSharedPreferences("model_state", Context.MODE_PRIVATE)
            .getString("last_model_name", null)
        val savedFile = savedName?.let { name -> models.firstOrNull { it.name == name }?.file }
            ?: if (savedName == null) {
                ModelCatalog.entries
                    .firstOrNull { DeviceQualificationPolicy.isModelCompatible(it, deviceSnapshot) }
                    ?.let { entry -> models.firstOrNull { ModelProvisioningManager.isVerifiedInstall(entry, it) }?.file }
            } else null
        if (savedFile != null) {
            busy = true
            status = "Restoring the last local model…"
            var restoringRuntime: OnDeviceInferenceRuntime? = null
            try {
                releaseCompetingBuffersBeforeModelLoad()
                val restoredRuntime = LocalInferenceRuntimeFactory.createFor(savedFile)
                restoringRuntime = restoredRuntime
                modelSha256 = withContext(Dispatchers.IO) {
                    LocalModelCatalog.verify(context, savedFile)
                }
                restoredRuntime.load(context, savedFile)
                session = restoredRuntime
                restoringRuntime = null
                modelName = savedFile.name
                context.getSharedPreferences("model_state", Context.MODE_PRIVATE)
                    .edit().putString("last_model_name", savedFile.name).apply()
                status = "Ready (${restoredRuntime.backendName}). Inference stays on this device."
            } catch (error: Exception) {
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                    runCatching { restoringRuntime?.close() }
                }
                session = null
                modelName = null
                modelSha256 = null
                // Clear saved model pointer if restoration failed so process recreation does not enter an allocation crash loop.
                context.getSharedPreferences("model_state", Context.MODE_PRIVATE)
                    .edit().remove("last_model_name").apply()
                if (error is kotlinx.coroutines.CancellationException) throw error
                status = error.message ?: "Could not restore the local model."
            } finally {
                busy = false
            }
        } else if (savedName != null) {
            status = "The saved model file is no longer available. Choose or import a model."
        }
    }

    val benchmarkExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val report = latestBenchmarkFile
        if (uri != null && report != null) {
            scope.launch {
                busy = true
                status = "Exporting the local benchmark report…"
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "wt").use { output ->
                            requireNotNull(output) { "Could not open the selected export destination." }
                            report.inputStream().use { input -> input.copyTo(output) }
                        }
                    }
                    status = "Benchmark report exported through the selected document provider."
                } catch (error: Exception) {
                    status = error.message ?: "Could not export benchmark report."
                } finally {
                    busy = false
                }
            }
        }
    }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                status = "Importing model into private app storage…"
                try {
                    val file = withContext(Dispatchers.IO) { LocalModelCatalog.importFile(context, uri) }
                    models = withContext(Dispatchers.IO) { LocalModelCatalog.list(context) }
                    busy = false
                    loadModel(file)
                } catch (error: Exception) {
                    status = error.message ?: "Could not import this model."
                    busy = false
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                status = "Copying selected image into temporary private storage…"
                try {
                    val newFile = withContext(Dispatchers.IO) { copyImage(context, uri) }
                    imageFile?.let { old ->
                        withContext(Dispatchers.IO) { old.delete() }
                    }
                    imageFile = newFile
                    status = "Image attached. It will be removed after this request."
                } catch (error: Exception) {
                    status = error.message ?: "Could not attach this image."
                } finally {
                    busy = false
                }
            }
        }
    }


    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        V2Header(
            onSettings = openSettings,
            onVoice = {
                if (emergencyStopActive) {
                    status = "Emergency Stop is active. Reset Safety & Audit Controls first."
                } else {
                    selectedTab = HomeTab.VOICE
                }
            },
        )
        if (availableAppUpdate != null && selectedTab != HomeTab.SETTINGS) {
            androidx.compose.material3.TextButton(
                onClick = openSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "New signed Zalmoxis build available — review update",
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (busy || status != "Choose a compatible .litertlm or .gguf file stored on this device.") {
            Text(
                status,
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
            )
        }
        val submitPrompt: (String, File?, String, String?) -> Unit = submitPrompt@{ rawText, selectedImage, conversationIdForPrompt, currentUserMessageId ->
            val submitted = rawText.trim().ifEmpty {
                                            if (selectedImage != null) "Describe this image." else ""
                                        }
                                        if (submitted.isNotEmpty()) {
                                            if (emergencyStopActive) {
                                                status = "Emergency Stop is active. Reset it in Workspace → Safety & Audit Controls before executing requests."
                                                return@submitPrompt
                                            }
                                            if (selectedImage == null && isWebSearchCapabilityQuestion(submitted)) {
                                                if (activePrompt.isNotBlank()) priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                activePrompt = submitted
                                                prompt = ""
                                                response = if (ReachPolicy.publicEnabled(context)) {
                                                    "Yes. I can search public web sources and summarize the results with source links. What topic should I search for?"
                                                } else {
                                                    "Public web research is turned off in Research settings. Enable it there, then ask me to search a topic."
                                                }
                                                status = if (ReachPolicy.publicEnabled(context)) "Ready for a public web search." else "Public web research is disabled."
                                                metrics = ""
                                                return@submitPrompt
                                            }
                                            val selectedModelSupportsNativeTools = ModelCatalog.entries.any {
                                                it.fileName == modelName && it.supportsToolCalling
                                            }
                                            val researchRequest = if (selectedImage == null)
                                                ReachPolicy.topic(context,submitted) else null
                                            if (researchRequest != null && !selectedModelSupportsNativeTools && !ReachChannels.explicitRepositoryRequest(submitted) && !hasResearchSaveDirective(submitted)) {
                                                if (activePrompt.isNotBlank()) priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                activePrompt = submitted
                                                prompt = ""
                                                response = ""
                                                busy = true
                                                status = "Searching public web sources…"
                                                val runtime = session
                                                activeInferenceJob = scope.launch {
                                                    val reqStartMs = System.currentTimeMillis()
                                                    try {
                                                        response = GeneralWebResearch.brief(researchRequest, runtime, context)
                                                        com.zalmoxis.app.air.AirTelemetryStore.recordRemoteCall("public-web-research", System.currentTimeMillis() - reqStartMs)
                                                        status = "Research complete. Review sources."
                                                        metrics = "Public web research"
                                                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                                    catch (e: Exception) {
                                                        response = e.message ?: "Web research unavailable."
                                                        status = "Research failed."
                                                    } finally {
                                                        busy = false
                                                        activeInferenceJob = null
                                                    }
                                                }
                                            } else if (researchRequest != null) {
                                                researchTopic = researchRequest
                                                researchSaveRequested = hasResearchSaveDirective(submitted)
                                                researchGithubOnly = ReachChannels.explicitRepositoryRequest(submitted)
                                                prompt = ""
                                                selectedTab = HomeTab.RESEARCH
                                            } else {
                                                // 1. Tier 1 Instant Skills Check (D.U.M.-E)
                                                val instant = if (selectedImage == null) com.zalmoxis.app.execution.InstantSkills.tryExecute(submitted) else null
                                                if (instant != null) {
                                                    com.zalmoxis.app.air.AirTelemetryStore.recordDeterministicHit(instant.skillName, instant.executionTimeMs)
                                                    if (activePrompt.isNotBlank()) {
                                                        priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                    }
                                                    activePrompt = submitted
                                                    prompt = ""
                                                    imageFile = null
                                                    response = instant.resultText
                                                    metrics = "Instant Skill: ${instant.skillName} · Execution: ${instant.executionTimeMs} ms · 0 tokens"
                                                    status = "Executed deterministically via Tier 1 Instant Skill."
                                                    busy = false
                                                    return@submitPrompt
                                                }

                                                 // 2. Tier 2 Deterministic Workflows (zero LLM, audited)
                                                 val workflowIntent = if (selectedImage == null)
                                                     com.zalmoxis.app.execution.DeterministicWorkflowCatalog.matchIntent(submitted) else null
                                                 if (workflowIntent != null) {
                                                     if (activePrompt.isNotBlank()) {
                                                         priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                     }
                                                     activePrompt = submitted
                                                     prompt = ""
                                                     imageFile = null
                                                     busy = true
                                                     scope.launch {
                                                         val wfStartMs = System.currentTimeMillis()
                                                         try {
                                                             val runner = com.zalmoxis.app.execution.DeterministicWorkflowRunner()
                                                             when (workflowIntent) {
                                                                 is com.zalmoxis.app.execution.DeterministicWorkflowIntent.DailyBriefDigest -> {
                                                                     val wf = com.zalmoxis.app.execution.DeterministicWorkflowCatalog.buildDailyBriefWorkflow()
                                                                     val commitments = memoryCore.listCommitments(
                                                                         MemoryScopePolicy.PERSONAL_USER,
                                                                         MemoryScopePolicy.PERSONAL_CLIENT,
                                                                         includeClosed = false,
                                                                     )
                                                                     val report = runner.execute(wf) { step ->
                                                                         when (step.stepId) {
                                                                             "load-commitments" -> com.zalmoxis.app.execution.StepExecutionResult.Success(
                                                                                 step.stepId, "${commitments.size} open commitments"
                                                                             )
                                                                             else -> com.zalmoxis.app.execution.StepExecutionResult.Success(
                                                                                 step.stepId,
                                                                                 if (commitments.isEmpty()) "No open commitments in Today."
                                                                                 else commitments.joinToString("\n") { "• ${it.title}${it.dueLabel?.let { d -> " ($d)" } ?: ""}" }
                                                                             )
                                                                         }
                                                                     }
                                                                     val digest = (report.stepResults.lastOrNull() as? com.zalmoxis.app.execution.StepExecutionResult.Success)?.output ?: ""
                                                                     com.zalmoxis.app.air.AirTelemetryStore.recordDeterministicHit("wf-daily-brief", System.currentTimeMillis() - wfStartMs)
                                                                     response = "Daily Brief Workflow (${report.status}):\n$digest"
                                                                     metrics = "Tier 2 Workflow: ${report.workflowId} · audit ${report.auditHash.take(12)} · 0 tokens"
                                                                     status = "Executed deterministically via Tier 2 Workflow."
                                                                 }
                                                                 is com.zalmoxis.app.execution.DeterministicWorkflowIntent.OfflineContractCheck -> {
                                                                     val speechAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                                                         runCatching { android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
                                                                     val report = OfflineContractEvaluator.evaluate(
                                                                         networkConnected = OfflineContractInspector.isNetworkConnected(context),
                                                                         modelLoaded = session != null,
                                                                         loadedModelName = modelName,
                                                                         speechRecognitionAvailable = speechAvailable,
                                                                         offlineTtsReady = speechOutputReady,
                                                                     )
                                                                     com.zalmoxis.app.air.AirTelemetryStore.recordDeterministicHit("offline-contract", System.currentTimeMillis() - wfStartMs)
                                                                     response = buildString {
                                                                         appendLine("Offline Contract Status (Telemetry: None · Crash logs: Local-only)")
                                                                         report.capabilities.forEach { cap ->
                                                                             appendLine("• ${cap.name}: ${cap.status.label}")
                                                                         }
                                                                     }.trim()
                                                                     metrics = "Offline Contract Inspector · 0 tokens"
                                                                     status = "Offline capability matrix inspected."
                                                                 }
                                                                 is com.zalmoxis.app.execution.DeterministicWorkflowIntent.MemoryBackupExport -> {
                                                                     val wf = com.zalmoxis.app.execution.DeterministicWorkflowCatalog.buildMemoryBackupWorkflow()
                                                                     val report = runner.execute(wf, userApprovedSteps = emptySet()) { step ->
                                                                         com.zalmoxis.app.execution.StepExecutionResult.Success(step.stepId, "Exported")
                                                                     }
                                                                     response = "Memory export workflow is gated (${report.status}). Approve in Memory → Export JSON or confirm below."
                                                                     metrics = "Tier 2 Workflow: ${report.workflowId} · audit ${report.auditHash.take(12)} · gated"
                                                                     status = "Approval required before exporting portable memory."
                                                                 }
                                                             }
                                                         } finally {
                                                             busy = false
                                                         }
                                                     }
                                                     return@submitPrompt
                                                 }

                                                 // 2a. Phase 2.5 Scoped Delegation Workflows ("summarize folder", "organize notes")
                                                 val submittedLower = submitted.trim().lowercase(Locale.US)
                                                 if (selectedImage == null && (submittedLower.startsWith("brain dump:") || submittedLower.startsWith("tasks:") || submittedLower.startsWith("todo:"))) {
                                                     val proposals = CommitmentEngine.parseBrainDump(submitted)
                                                     if (proposals.isNotEmpty()) {
                                                         if (activePrompt.isNotBlank()) {
                                                             priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                         }
                                                         activePrompt = submitted
                                                         prompt = ""
                                                         busy = true
                                                         scope.launch {
                                                             try {
                                                                 proposals.forEach { prop ->
                                                                     memoryCore.saveCommitment(
                                                                         MemoryScopePolicy.PERSONAL_USER,
                                                                         MemoryScopePolicy.PERSONAL_CLIENT,
                                                                         proposal = prop,
                                                                     )
                                                                 }
                                                                 commitmentsVersion += 1
                                                                 response = "Captured ${proposals.size} commitment(s) into Today:\n" +
                                                                     proposals.joinToString("\n") { "• ${it.title}${it.dueLabel?.let { d -> " ($d)" } ?: ""}" }
                                                                 metrics = "Brain Dump Parser · ${proposals.size} tasks · 0 tokens"
                                                                 status = "Saved ${proposals.size} brain-dump tasks to Today."
                                                             } finally {
                                                                 busy = false
                                                             }
                                                         }
                                                         return@submitPrompt
                                                     }
                                                 }
                                                 if (selectedImage == null && (submittedLower == "plan my day" || submittedLower == "focus schedule")) {
                                                     if (activePrompt.isNotBlank()) {
                                                         priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                     }
                                                     activePrompt = submitted
                                                     prompt = ""
                                                     busy = true
                                                     scope.launch {
                                                         try {
                                                             val open = memoryCore.listCommitments(
                                                                 MemoryScopePolicy.PERSONAL_USER,
                                                                 MemoryScopePolicy.PERSONAL_CLIENT,
                                                                 includeClosed = false,
                                                             )
                                                             val ranked = CommitmentEngine.rankForToday(open)
                                                             val blocks = FocusTimePlanner.planDay(ranked)
                                                             response = if (blocks.isEmpty()) {
                                                                 "No open commitments to schedule. Add a task or try \"brain dump: ...\" first."
                                                             } else {
                                                                 "Today Focus Time-Block Plan:\n" + blocks.joinToString("\n") {
                                                                     "• ${it.timeRangeLabel} — ${it.title} (${it.priority.name})"
                                                                 }
                                                             }
                                                             metrics = "FocusTimePlanner · ${blocks.size} blocks · 0 tokens"
                                                             status = "Generated focus time-block schedule."
                                                         } finally {
                                                             busy = false
                                                         }
                                                     }
                                                     return@submitPrompt
                                                 }
                                                 if (selectedImage == null && (submittedLower.startsWith("meeting note:") || submittedLower.startsWith("transcript:"))) {
                                                     val rawTranscript = submitted.substringAfter(":").trim()
                                                     if (rawTranscript.isNotBlank()) {
                                                         if (activePrompt.isNotBlank()) {
                                                             priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                         }
                                                         activePrompt = submitted
                                                         prompt = ""
                                                         busy = true
                                                         scope.launch {
                                                             try {
                                                                 val capture = MeetingCaptureEngine.summarizeAndExtract(rawTranscript)
                                                                 var queued = 0
                                                                 for (prop in capture.extractedCommitments) {
                                                                     memoryCore.saveCommitment(
                                                                         MemoryScopePolicy.PERSONAL_USER,
                                                                         MemoryScopePolicy.PERSONAL_CLIENT,
                                                                         proposal = prop,
                                                                     )
                                                                     queued += 1
                                                                 }
                                                                 if (queued > 0) commitmentsVersion += 1
                                                                 response = "${capture.markdownTranscript}\n\nExtracted $queued commitment(s) into Today for review."
                                                                 metrics = "Meeting Capture · ${capture.speakerCount} speaker(s) · 0 tokens"
                                                                 status = "Meeting transcript parsed locally."
                                                             } finally {
                                                                 busy = false
                                                             }
                                                         }
                                                         return@submitPrompt
                                                     }
                                                 }
                                                 if (selectedImage == null && (submittedLower == "summarize folder" || submittedLower == "organize notes")) {
                                                     val delegationStore = com.zalmoxis.app.security.ScopedDelegationStore(context)
                                                     val grants = delegationStore.listGrants()
                                                     val cap = if (submittedLower == "summarize folder") {
                                                         com.zalmoxis.app.security.DelegationCapability.SUMMARIZE_APPROVED_FOLDERS
                                                     } else {
                                                         com.zalmoxis.app.security.DelegationCapability.ORGANIZE_LOCAL_NOTES
                                                     }
                                                     val check = com.zalmoxis.app.security.ScopedDelegationPolicy.check(
                                                         capability = cap,
                                                         grants = grants,
                                                         emergencyStopActive = emergencyStopActive,
                                                     )
                                                     if (!check.allowed) {
                                                         status = "${check.reason} Grant a 1h scoped permission in Workspace → Safety & Audit Controls."
                                                     } else {
                                                         val dir = com.zalmoxis.app.skills.NativeDeviceSkillsBridge.workspaceFilesDir(context)
                                                         val resultText = if (cap == com.zalmoxis.app.security.DelegationCapability.SUMMARIZE_APPROVED_FOLDERS) {
                                                             com.zalmoxis.app.execution.DeviceWorkflows.summarizeFolder(dir)
                                                         } else {
                                                             val moved = com.zalmoxis.app.execution.DeviceWorkflows.organizeNotes(
                                                                 dir,
                                                                 mapOf("finance" to listOf("invoice", "tax", "pay"), "work" to listOf("meeting", "project", "deadline")),
                                                             )
                                                             "Organized $moved local note(s) in workspace_files."
                                                         }
                                                         val outcome = com.zalmoxis.app.security.ScopedDelegationPolicy.recordOutcome(
                                                             grantId = check.grantId,
                                                             capability = cap,
                                                             authorized = true,
                                                             executionSucceeded = true,
                                                             outcomeSummary = resultText,
                                                         )
                                                         if (activePrompt.isNotBlank()) {
                                                             priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                         }
                                                         activePrompt = submitted
                                                         prompt = ""
                                                         response = "$resultText\n[Verified outcome sha ${outcome.verificationSha256.take(12)}]"
                                                         metrics = "Scoped Grant ${check.grantId} · 0 tokens"
                                                         status = "Executed under active scoped delegation grant."
                                                     }
                                                     return@submitPrompt
                                                 }

                                                 // 2b. Native Device Skills Routing & Scoped Personas
                                                 val secPrefs = context.getSharedPreferences("zalmoxis_security", Context.MODE_PRIVATE)
                                                 val activePersona = when (secPrefs.getString("active_persona", com.zalmoxis.app.skills.SkillPersona.FRIDAY.name)) {
                                                     com.zalmoxis.app.skills.SkillPersona.KAREN.name -> com.zalmoxis.app.skills.SkillPersona.KAREN
                                                     com.zalmoxis.app.skills.SkillPersona.DUME.name -> com.zalmoxis.app.skills.SkillPersona.DUME
                                                     else -> com.zalmoxis.app.skills.SkillPersona.FRIDAY
                                                 }
                                                 val skillProposal = if (selectedImage == null)
                                                     com.zalmoxis.app.skills.NativeDeviceSkillsBridge.parseSkillIntent(submitted, activePersona) else null
                                                 if (skillProposal != null) {
                                                     if (!com.zalmoxis.app.skills.NativeDeviceSkillsBridge.isPersonaAllowed(activePersona, skillProposal.requiredCapability)) {
                                                         status = "Blocked by active persona '${activePersona.name}': capability '${skillProposal.requiredCapability}' is not allowed."
                                                         return@submitPrompt
                                                     }
                                                     if (activePrompt.isNotBlank()) {
                                                         priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                     }
                                                     activePrompt = submitted
                                                     prompt = ""
                                                     imageFile = null
                                                     if (skillProposal.previewRequest == null) {
                                                         val res = runCatching {
                                                             com.zalmoxis.app.skills.NativeDeviceSkillsBridge.executeApproved(context, skillProposal)
                                                         }.getOrElse { err ->
                                                             com.zalmoxis.app.skills.ActionResult(false, err.message ?: "Skill failed.", "error")
                                                         }
                                                         response = res.message
                                                         metrics = "Native Skill (${activePersona.name}) · 0 tokens"
                                                         status = if (res.success) "Executed locally." else res.message
                                                     } else {
                                                         pendingSkillProposal = skillProposal
                                                         response = "Prepared ${skillProposal.title}. Review and confirm in the approval dialog."
                                                         metrics = "Native Skill (${activePersona.name}) · awaiting approval"
                                                         status = "Review required before executing '${skillProposal.title}'."
                                                     }
                                                     return@submitPrompt
                                                 }

                                                 // 3. Offline Commitment Capture (works without any model loaded)
                                                 val capturedCommitment = if (selectedImage == null)
                                                     CommitmentEngine.parseFromChat(submitted) else null
                                                 if (capturedCommitment != null) {
                                                     if (activePrompt.isNotBlank()) {
                                                         priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                     }
                                                     activePrompt = submitted
                                                     prompt = ""
                                                     imageFile = null
                                                     busy = true
                                                     scope.launch {
                                                         try {
                                                             val existing = memoryCore.listCommitments(
                                                                 MemoryScopePolicy.PERSONAL_USER,
                                                                 MemoryScopePolicy.PERSONAL_CLIENT,
                                                                 includeClosed = false,
                                                             )
                                                             val conflict = CommitmentEngine.detectDuplicateOrConflict(capturedCommitment, existing)
                                                             val saved = memoryCore.saveCommitment(
                                                                 MemoryScopePolicy.PERSONAL_USER,
                                                                 MemoryScopePolicy.PERSONAL_CLIENT,
                                                                 proposal = if (conflict != null) {
                                                                     capturedCommitment.copy(uncertaintyNote = conflict.reason)
                                                                 } else capturedCommitment,
                                                                 conflictWithId = conflict?.existingId,
                                                             )
                                                             commitmentsVersion += 1
                                                             val duePart = saved.dueLabel?.let { "\nDue: $it" } ?: ""
                                                             val notePart = saved.uncertaintyNote?.let { "\nNote: $it" } ?: ""
                                                             val stateLabel = if (saved.userConfirmed) "Saved to Today (Active)" else "Queued in Today for review"
                                                             response = "$stateLabel: ${saved.title}$duePart$notePart"
                                                             metrics = "Local commitment store · SQLite v4 · 0 tokens · id ${saved.id.take(8)}"
                                                             status = if (conflict != null) {
                                                                 "Saved for review in Today — conflict detected."
                                                             } else {
                                                                 "Commitment saved locally. Open Today to manage it."
                                                             }
                                                         } catch (error: Exception) {
                                                             status = error.message ?: "Could not save commitment."
                                                         } finally {
                                                             busy = false
                                                         }
                                                     }
                                                     return@submitPrompt
                                                 }

                                                 if (emergencyStopActive) {
                                                     status = "Emergency Stop is active. Reset it in Workspace → Safety & Audit Controls before running model inference."
                                                     return@submitPrompt
                                                 }

                                                 if (session == null) {
                                                     val cloudSettings = com.zalmoxis.app.cloud.CloudProviderSettingsStore.load(context)
                                                     busy = true
                                                     scope.launch {
                                                         try {
                                                             if (selectedImage == null) {
                                                                 val confirmedFacts = withContext(Dispatchers.IO) {
                                                                     memoryCore.listFacts(
                                                                         MemoryScopePolicy.PERSONAL_USER,
                                                                         MemoryScopePolicy.PERSONAL_CLIENT,
                                                                     )
                                                                 }
                                                                 when (val airOutcome = com.zalmoxis.app.air.AirRuntimeOrchestrator.trySolveFromConfirmedMemory(
                                                                     query = submitted,
                                                                     facts = confirmedFacts,
                                                                 )) {
                                                                     is com.zalmoxis.app.air.AirSolveOutcome.Solved -> {
                                                                         com.zalmoxis.app.air.AirTelemetryStore.recordAirHit(
                                                                             airOutcome.solverTier,
                                                                             airOutcome.latencyMs,
                                                                         )
                                                                         if (activePrompt.isNotBlank()) {
                                                                             priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                                         }
                                                                         activePrompt = submitted
                                                                         prompt = ""
                                                                         imageFile = null
                                                                         response = airOutcome.answerText
                                                                         metrics = "Tier 2 AIR (${airOutcome.solverTier.name}) · 0 LLM tokens · ${airOutcome.latencyMs} ms"
                                                                         status = "Solved locally via AIR reasoning."
                                                                         return@launch
                                                                     }
                                                                     is com.zalmoxis.app.air.AirSolveOutcome.Abstained -> {
                                                                         com.zalmoxis.app.air.AirTelemetryStore.recordAbstention(
                                                                             airOutcome.reason,
                                                                             airOutcome.latencyMs,
                                                                         )
                                                                     }
                                                                 }
                                                             }
                                                             if (!cloudSettings.enabled) {
                                                                 status = "This request needs a local model (or enable an opt-in Cloud Provider in Workspace → Dashboard). Try a calculation, conversion, date question, \"run daily brief\", or \"Remind me to…\" here."
                                                                 return@launch
                                                             }
                                                             val privacyTags = buildSet {
                                                                 if (submitted.contains("Confidential", ignoreCase = true) ||
                                                                     submitted.contains("Private", ignoreCase = true) ||
                                                                     submitted.contains("Secret", ignoreCase = true)
                                                                 ) {
                                                                     add("Confidential")
                                                                 }
                                                             }
                                                             if (!com.zalmoxis.app.expansion.ConfidentialContactGuard().allowCloudRouting(privacyTags, contactIdentifier = null)) {
                                                                 status = "Blocked by ConfidentialContactGuard: prompts marked Confidential stay local-only."
                                                                 return@launch
                                                             }
                                                             val (egressOk, egressReason) = com.zalmoxis.app.security.EgressGuardPolicy.validateOutboundUrl(
                                                                 cloudSettings.resolvedEndpointUrl()
                                                             )
                                                             if (!egressOk) {
                                                                 status = "Blocked by EgressGuardPolicy: $egressReason"
                                                                 return@launch
                                                             }
                                                             if (activePrompt.isNotBlank()) {
                                                                 priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                             }
                                                             activePrompt = submitted
                                                             prompt = ""
                                                             imageFile = null
                                                             response = ""
                                                             metrics = ""
                                                             val cloudStartNs = System.nanoTime()
                                                             val result = com.zalmoxis.app.cloud.CloudLlmProviderClient.complete(
                                                                 context = context,
                                                                 settings = cloudSettings,
                                                                 systemPrompt = "You are Zalmoxis, a concise private assistant.",
                                                                 userPrompt = submitted,
                                                             )
                                                             val cloudElapsedMs = ((System.nanoTime() - cloudStartNs) / 1_000_000L).coerceAtLeast(0L)
                                                             com.zalmoxis.app.air.AirTelemetryStore.recordRemoteCall(
                                                                 result.provider.displayName,
                                                                 cloudElapsedMs,
                                                             )
                                                             response = result.text
                                                             metrics = "Cloud: ${result.provider.displayName} (${result.modelName}) · ${cloudElapsedMs} ms"
                                                             status = "Answered via ${result.provider.displayName}."
                                                         } catch (err: Exception) {
                                                             status = err.message ?: "Cloud provider request failed."
                                                         } finally {
                                                             busy = false
                                                         }
                                                     }
                                                     return@submitPrompt
                                                 }

                                                 // 4. Tier 2 AIR pre-SLM check + Prompt Injection Scanning (Pipelock) + Local SLM
                                                 val scan = com.zalmoxis.app.security.PromptInjectionDefense.scanAndEncapsulate(submitted, "user_chat")
                                                 busy = true
                                                 activeInferenceJob = scope.launch {
                                                     var startedInference = false
                                                     try {
                                                         if (selectedImage == null) {
                                                             val confirmedFacts = withContext(Dispatchers.IO) {
                                                                 memoryCore.listFacts(
                                                                     MemoryScopePolicy.PERSONAL_USER,
                                                                     MemoryScopePolicy.PERSONAL_CLIENT,
                                                                 )
                                                             }
                                                             when (val airOutcome = com.zalmoxis.app.air.AirRuntimeOrchestrator.trySolveFromConfirmedMemory(
                                                                 query = submitted,
                                                                 facts = confirmedFacts,
                                                             )) {
                                                                 is com.zalmoxis.app.air.AirSolveOutcome.Solved -> {
                                                                     com.zalmoxis.app.air.AirTelemetryStore.recordAirHit(
                                                                         airOutcome.solverTier,
                                                                         airOutcome.latencyMs,
                                                                     )
                                                                     if (activePrompt.isNotBlank()) {
                                                                         priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                                     }
                                                                     activePrompt = submitted
                                                                     prompt = ""
                                                                     imageFile = null
                                                                     response = airOutcome.answerText
                                                                     metrics = "Tier 2 AIR (${airOutcome.solverTier.name}) · 0 LLM tokens · ${airOutcome.latencyMs} ms"
                                                                     status = "Solved locally via AIR reasoning."
                                                                     return@launch
                                                                 }
                                                                 is com.zalmoxis.app.air.AirSolveOutcome.Abstained -> {
                                                                     com.zalmoxis.app.air.AirTelemetryStore.recordAbstention(
                                                                         airOutcome.reason,
                                                                         airOutcome.latencyMs,
                                                                     )
                                                                 }
                                                             }
                                                         }

                                                         if (session?.runtimeName != "LiteRT-LM" && !inferenceBudget.allowHeavyInference) {
                                                             status = inferenceBudget.warningReason
                                                                 ?: "Device resource budget paused heavy inference. Instant Skills and Today remain active."
                                                             return@launch
                                                         }

                                                         if (activePrompt.isNotBlank()) {
                                                             priorTurns = (priorTurns + (activePrompt to response)).takeLast(20)
                                                         }
                                                         activePrompt = submitted
                                                         prompt = ""
                                                         imageFile = null
                                                         response = ""
                                                         metrics = ""
                                                         startedInference = true
                                                         val startedAt = System.nanoTime()
                                                         var firstOutputMs: Long? = null
                                                         var outputChunks = 0
                                                         val activeSession = checkNotNull(session) { "Load a local model first." }
                                                         val usesStatefulLiteRt = activeSession.runtimeName == "LiteRT-LM"
                                                         val memoryContext = if (usesStatefulLiteRt) "" else memoryCore.buildInterferenceSafePromptContext(
                                                             MemoryScopePolicy.PERSONAL_USER,
                                                             MemoryScopePolicy.PERSONAL_CLIENT,
                                                             submitted,
                                                         )
                                                         val storedMessages = conversationStore.getMessages(conversationIdForPrompt)
                                                         val initialHistory = if (usesStatefulLiteRt) {
                                                             storedMessages.filterNot { message ->
                                                                 message.role.equals("user", ignoreCase = true) &&
                                                                     message.id == currentUserMessageId
                                                             }
                                                         } else emptyList()
                                                         val historyContext = if (usesStatefulLiteRt) "" else ConversationContextProjection.render(
                                                             messages = storedMessages,
                                                             currentUserMessageId = currentUserMessageId,
                                                         )
                                                         val contextualPrompt = if (usesStatefulLiteRt) {
                                                             scan.sanitizedText
                                                         } else {
                                                             ConversationPromptBudget.compose(
                                                                 currentRequest = scan.sanitizedText,
                                                                 additionalContext = memoryContext,
                                                                 historyContext = historyContext,
                                                                 maxUtf8Bytes = activeSession.promptByteBudget,
                                                             )
                                                         }
                                                         activeSession
                                                             .stream(
                                                                 prompt = contextualPrompt,
                                                                 imageFile = selectedImage,
                                                                 conversationId = conversationIdForPrompt.takeIf { usesStatefulLiteRt },
                                                                 initialHistory = initialHistory,
                                                             )
                                                             .flowOn(Dispatchers.Default)
                                                             .collect { piece ->
                                                                 if (firstOutputMs == null) {
                                                                     firstOutputMs = (System.nanoTime() - startedAt) / 1_000_000L
                                                                 }
                                                                 outputChunks += 1
                                                                 response += piece
                                                             }
                                                         val totalMs = ((System.nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(0L)
                                                         com.zalmoxis.app.air.AirTelemetryStore.recordLocalSlmCall(
                                                             activeSession.runtimeName,
                                                             totalMs,
                                                         )
                                                         lastInferenceRecord = InferenceBenchmarkRecord(
                                                             modelName = modelName ?: "local-model",
                                                             firstTokenMs = firstOutputMs,
                                                             totalMs = totalMs,
                                                             outputChars = response.length,
                                                             thermalTier = deviceSnapshot.thermalTier,
                                                             recordedAtEpochMs = System.currentTimeMillis(),
                                                         )
                                                         metrics = "First text: ${firstOutputMs ?: 0} ms · Total: ${totalMs} ms · Stream events: $outputChunks · ${deviceSnapshot.thermalTier.label}" +
                                                             if (memoryContext.isNotBlank()) {
                                                                 val truth = com.zalmoxis.app.security.AletheiaTruthCompiler.compileAndVerifyTruth(
                                                                     candidateText = response,
                                                                     groundTruthFacts = memoryContext.lines().filter { it.isNotBlank() },
                                                                 )
                                                                 " · Grounded: ${"%.0f".format(truth.groundedScore * 100)}%"
                                                             } else ""

                                                         // 5. Tier 3 Tool Call Parsing (never self-authorizing)
                                                         val parsedCalls = com.zalmoxis.app.execution.FunctionGemmaToolParser.parse(response)
                                                         val firstToolPair = parsedCalls.asSequence()
                                                             .filter { it.valid }
                                                             .mapNotNull { call ->
                                                                 com.zalmoxis.app.execution.FunctionGemmaToolParser.defaultTools
                                                                     .firstOrNull { it.name == call.toolName }
                                                                     ?.let { call to it }
                                                             }
                                                             .firstOrNull()
                                                         val firstValidCall = firstToolPair?.first
                                                         if (firstValidCall != null) {
                                                             val toolDef = firstToolPair.second
                                                             val proposal = com.zalmoxis.app.execution.ProposedToolAction(
                                                                 toolName = firstValidCall.toolName,
                                                                 tier = toolDef.tier,
                                                                 parameters = firstValidCall.parameters,
                                                                 explanation = "Model proposed tool '${firstValidCall.toolName}'",
                                                             )
                                                             val loop = com.zalmoxis.app.execution.AgentReasoningLoop { emergencyStopActive }
                                                             val granted = when (autonomyTier) {
                                                                 com.zalmoxis.app.execution.AutonomyTier.ASSIST -> setOf(com.zalmoxis.app.execution.AutonomyTier.ASSIST)
                                                                 com.zalmoxis.app.execution.AutonomyTier.ACT -> setOf(com.zalmoxis.app.execution.AutonomyTier.ASSIST, com.zalmoxis.app.execution.AutonomyTier.ACT)
                                                                 com.zalmoxis.app.execution.AutonomyTier.DELEGATE -> com.zalmoxis.app.execution.AutonomyTier.entries.toSet()
                                                             }
                                                             if (scan.isSafe &&
                                                                 toolDef.tier == com.zalmoxis.app.execution.AutonomyTier.ASSIST &&
                                                                 loop.authorizeAction(proposal, granted) is com.zalmoxis.app.execution.AuthorizationDecision.Allowed
                                                             ) {
                                                                 val toolOutput = when (proposal.toolName) {
                                                                     "search_web" -> {
                                                                         val authorized = ReachPolicy.topic(context,submitted)
                                                                         if (authorized == null) "Web access requires an explicit research request; ask Search the web for a topic."
                                                                         else GeneralWebResearch.brief(authorized, context = context)
                                                                     }
                                                                     "search_memory" -> memoryCore.buildInterferenceSafePromptContext(
                                                                         MemoryScopePolicy.PERSONAL_USER,
                                                                         MemoryScopePolicy.PERSONAL_CLIENT,
                                                                         proposal.parameters["query"].orEmpty(),
                                                                     ).ifBlank { "No matching local memory found." }
                                                                     "run_instant_skill" -> com.zalmoxis.app.execution.InstantSkills.tryExecute(
                                                                         proposal.parameters["expression"].orEmpty()
                                                                     )?.resultText ?: "Expression not supported by Instant Skills."
                                                                     else -> ""
                                                                 }
                                                                 if (toolOutput.isNotBlank()) {
                                                                     response += "\n\n[Local Tool: ${proposal.toolName}]\n$toolOutput"
                                                                 }
                                                                 status = "Response complete. Executed read-only ASSIST tool '${proposal.toolName}'."
                                                             } else {
                                                                 pendingToolProposal = proposal
                                                                 val actionType = when (proposal.toolName) {
                                                                     "create_calendar_event" -> com.zalmoxis.app.security.ConsequentialActionType.SCHEDULE_CALENDAR
                                                                     "draft_email" -> com.zalmoxis.app.security.ConsequentialActionType.CREATE_EMAIL_DRAFT
                                                                     else -> com.zalmoxis.app.security.ConsequentialActionType.SET_REMINDER
                                                                 }
                                                                 pendingToolApproval = com.zalmoxis.app.security.ActionPreviewRequest(
                                                                     actionType = actionType,
                                                                     title = "Model proposed: ${proposal.toolName}",
                                                                     destination = proposal.parameters["to"] ?: proposal.parameters["when"] ?: "Local Today",
                                                                     payloadSummary = proposal.parameters.entries.joinToString(", ") { "${it.key}=${it.value}" },
                                                                     scopeDescription = "${toolDef.tier.name} · ${proposal.toolName}",
                                                                     expectedEffect = toolDef.description,
                                                                     undoOrCompensatingAction = "Cancel or delete from Today / drafts",
                                                                 )
                                                                 status = if (!scan.isSafe) {
                                                                     "Suspicious prompt content detected; explicit approval required for '${proposal.toolName}'."
                                                                 } else {
                                                                     "Model proposed '${proposal.toolName}'. Explicit user approval required before execution."
                                                                 }
                                                             }
                                                         } else {
                                                             status = "Response complete."
                                                         }
                                                     } catch (error: kotlinx.coroutines.CancellationException) {
                                                         failedAssistantMessageId = currentUserMessageId
                                                         status = "Inference cancelled."
                                                         throw error
                                                     } catch (error: Exception) {
                                                         failedAssistantMessageId = currentUserMessageId
                                                         status = error.message ?: "Inference failed."
                                                     } finally {
                                                        if (startedInference) {
                                                            withContext(Dispatchers.IO) { selectedImage?.delete() }
                                                        }
                                                        activeInferenceJob = null
                                                        busy = false
                                                    }
                                                }
                                            }
                                        }
                                    
        }

        fun sourceUrlsFrom(text: String): List<String> =
            Regex("""https://[^\s<>()]+""").findAll(text)
                .map { it.value.trimEnd('.', ',', ';', ':', ')', ']', '"') }
                .filter { GeneralWebResearch.validUrl(it) }
                .distinct()
                .take(8)
                .toList()

        fun shareText(title: String, text: String, mimeType: String = "text/plain") {
            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(android.content.Intent.EXTRA_SUBJECT, title)
                putExtra(android.content.Intent.EXTRA_TEXT, text)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(android.content.Intent.createChooser(sendIntent, title))
            }.onFailure { error ->
                status = error.message ?: "Could not open the Android share sheet."
            }
        }

        suspend fun refreshConversation(conversationId: String) {
            val storedConversation = conversationStore.listConversations(includeArchived = true)
                .firstOrNull { it.id == conversationId }
            val storedMessages = conversationStore.getMessages(conversationId)
            if (activeConversationId == conversationId) {
                storedConversation?.let { activeConversationTitle = it.title }
                chatScreenMessages = storedMessages.map { message ->
                    message.toChatScreenMessage().copy(citations = sourceUrlsFrom(message.content))
                }
            }
            if (showConversationHistory) {
                availableConversations = if (conversationHistoryQuery.isBlank()) {
                    conversationStore.listConversations(includeArchivedConversations)
                } else {
                    conversationStore.searchConversations(
                        conversationHistoryQuery,
                        includeArchived = includeArchivedConversations,
                    )
                }
            }
        }

        LaunchedEffect(conversationStore) {
            val restored = conversationStore.listConversations().firstOrNull()
            if (restored != null) {
                activeConversationId = restored.id
                activeConversationTitle = restored.title
                chatScreenMessages = conversationStore.getMessages(restored.id).map { message ->
                    message.toChatScreenMessage().copy(citations = sourceUrlsFrom(message.content))
                }
            }
        }

        LaunchedEffect(activeConversationId, selectedTab) {
            val conversationId = activeConversationId
            if (selectedTab == HomeTab.CHAT && conversationId != null) {
                refreshConversation(conversationId)
            }
        }

        LaunchedEffect(showConversationHistory, conversationHistoryQuery, includeArchivedConversations) {
            if (showConversationHistory) {
                availableConversations = if (conversationHistoryQuery.isBlank()) {
                    conversationStore.listConversations(includeArchivedConversations)
                } else {
                    conversationStore.searchConversations(
                        conversationHistoryQuery,
                        includeArchived = includeArchivedConversations,
                    )
                }
            }
        }

        LaunchedEffect(busy, response, pendingAssistantMessageId) {
            val messageId = pendingAssistantMessageId ?: return@LaunchedEffect
            if (busy) return@LaunchedEffect
            val conversationId = pendingAssistantConversationId
            val answer = response
            if (conversationId != null && messageId != failedAssistantMessageId && answer.isNotBlank() && answer != assistantResponseBaseline) {
                runCatching { conversationStore.appendMessage(conversationId, "assistant", answer) }
                    .onSuccess { refreshConversation(conversationId) }
                    .onFailure { error ->
                        status = error.message ?: "Could not save this response to conversation history."
                    }
            }
            if (pendingAssistantMessageId == messageId) {
                if (failedAssistantMessageId == messageId) failedAssistantMessageId = null
                pendingAssistantMessageId = null
                pendingAssistantConversationId = null
            }
        }

        val handleChatSend: (String, File?) -> Unit = { rawText, attachment ->
            val submittedText = rawText.trim().ifEmpty {
                if (attachment != null) "Describe this image." else ""
            }
            if (submittedText.isNotEmpty() && !busy) {
                scope.launch {
                    val conversationId = activeConversationId ?: conversationStore.createConversation(
                        conversationTitleFromFirstMessage(submittedText),
                    ).let { created ->
                        activeConversationId = created.id
                        activeConversationTitle = created.title
                        created.id
                    }
                    val editingId = editingConversationMessageId
                    val userMessage = if (editingId != null) {
                        val beforeEdit = conversationStore.getMessages(conversationId)
                        val editIndex = beforeEdit.indexOfFirst { it.id == editingId }
                        if (editIndex >= 0 && conversationStore.updateMessage(editingId, submittedText)) {
                            beforeEdit.drop(editIndex + 1).forEach { conversationStore.deleteMessage(it.id) }
                            editingConversationMessageId = null
                            conversationStore.getMessages(conversationId).firstOrNull { it.id == editingId }
                        } else {
                            editingConversationMessageId = null
                            conversationStore.appendMessage(conversationId, "user", submittedText)
                        }
                    } else {
                        conversationStore.appendMessage(conversationId, "user", submittedText)
                    }
                    refreshConversation(conversationId)
                    pendingAssistantConversationId = conversationId
                    failedAssistantMessageId = null
                    pendingAssistantMessageId = userMessage?.id
                    assistantResponseBaseline = response
                    submitPrompt(submittedText, attachment, conversationId, userMessage?.id)
                }
            }
        }

        val activeScroll = when (selectedTab) {
            HomeTab.TODAY -> todayScrollState
            HomeTab.CHAT, HomeTab.VOICE -> chatScrollState
            HomeTab.KNOWLEDGE -> knowledgeScrollState
            HomeTab.DOWNLOADS -> downloadsScrollState
            HomeTab.WORKSPACE, HomeTab.RESEARCH, HomeTab.AGENT_BRIDGE, HomeTab.SETTINGS -> settingsScrollState
        }
        if (selectedTab != HomeTab.CHAT &&
            selectedTab != HomeTab.VOICE &&
            (selectedTab != HomeTab.SETTINGS || showSettingsDiagnostics)
        ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(activeScroll)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (selectedTab) {
                HomeTab.TODAY -> {
                    com.zalmoxis.app.ui.TodayScreen(
                        refreshSignal = commitmentsVersion,
                        onStatus = { status = it; commitmentsVersion += 1 },
                        onOpenKnowledge = { selectedTab = HomeTab.KNOWLEDGE },
                    )
                    Button(onClick = { selectedTab = HomeTab.CHAT }, enabled = !busy) {
                        Text("Ask Zalmoxis")
                    }
                    if (modelName == null) {
                        val recommendedEntry = inferenceBudget.recommendedCatalogEntryId?.let { ModelCatalog.find(it) }
                        if (recommendedEntry != null) {
                            Text("Local chat is optional. Today, knowledge and offline skills work without setup.",
                                style = MaterialTheme.typography.bodySmall)
                            val installedModel = models.firstOrNull {
                                ModelProvisioningManager.isVerifiedInstall(recommendedEntry, it)
                            }
                            Button(
                                enabled = !busy,
                                onClick = {
                                    if (installedModel != null) loadModel(installedModel.file)
                                    else {
                                        status = if (ModelDownloadCoordinator.start(context, recommendedEntry.id))
                                            "Recommended model download started. Progress is available in Models."
                                        else "Could not start the download. Retry in Models."
                                        selectedTab = HomeTab.DOWNLOADS
                                    }
                                },
                            ) {
                                Text(if (installedModel == null) "Set up local chat (" + formatBytes(recommendedEntry.sizeBytes) + ")"
                                    else "Activate recommended local model")
                            }
                        }
                    }
                }
                HomeTab.CHAT -> {
                    if (activePrompt.isEmpty() && priorTurns.isEmpty()) {
                        V2Welcome(
                            openCommitmentsCount = openCommitmentsCount,
                            onToday = { selectedTab = HomeTab.TODAY },
                            onKnowledge = { selectedTab = HomeTab.KNOWLEDGE },
                            onModels = { selectedTab = HomeTab.DOWNLOADS },
                            onVoice = { selectedTab = HomeTab.VOICE },
                        )
                    }
                    Text(
                        modelName?.let { "Active model · $it" }
                            ?: "No model loaded · Offline calculations, conversions, dates, and commitment capture work now. Open Models for general chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
        if (imageFile != null) Text("Image attached to next request", style = MaterialTheme.typography.bodySmall)
        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        priorTurns.forEach { (question, answer) ->
            Text(question, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            if (answer.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(answer, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (activePrompt.isNotBlank()) {
            Text(activePrompt, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        if (metrics.isNotBlank()) Text(metrics, style = MaterialTheme.typography.bodySmall)
        if (response.isNotBlank()) {
            Text("Response", style = MaterialTheme.typography.titleMedium)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    response,
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        if (response.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val output = speechOutput
                        if (output == null || !speechOutputReady) {
                            output?.close()
                            speechOutputReady = false
                            speechOutputInitializing = true
                            speechOutput = OfflineSpeechOutput(context, locale = dictationLanguage.takeUnless { it == "system" }?.let(Locale::forLanguageTag) ?: Locale.getDefault(), preferKokoro = preferKokoro, kokoroVoiceId = kokoroVoiceId, mode = voiceMode, preferredPack = preferredPack) { ready, message ->
                                val shouldStartPlayback = ready && speechOutputInitializing
                                speechOutputReady = ready
                                speechOutputInitializing = false
                                status = message
                                if (shouldStartPlayback) speechOutput?.speak(response)
                            }
                            status = "Preparing installed offline speech voices…"
                        } else {
                            output.speak(response)
                            status = "Speaking with an installed voice that reports no network requirement."
                        }
                    },
                    enabled = !busy && !speechOutputInitializing,
                ) {
                    Text(
                        when {
                            speechOutputInitializing -> "Preparing offline speech…"
                            speechOutputReady -> "Speak response offline"
                            speechOutput == null -> "Prepare offline speech"
                            else -> "Retry offline speech setup"
                        }
                    )
                }
                if (speechOutputReady) {
                    Button(
                        onClick = {
                            speechOutput?.stop()
                            status = "Speech stopped."
                        },
                        enabled = !busy,
                    ) { Text("Stop speech") }
                }
            }
            Text(
                "Speech synthesis is user-triggered and selects an installed voice that reports no network requirement.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
                }
                HomeTab.VOICE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text("Dictation language:", style = MaterialTheme.typography.bodySmall)
                        androidx.compose.foundation.layout.Box {
                            TextButton(
                                enabled = !speechActive,
                                onClick = { dictationMenuExpanded = true },
                            ) { Text(dictationLanguageLabel) }
                            DropdownMenu(
                                expanded = dictationMenuExpanded,
                                onDismissRequest = { dictationMenuExpanded = false },
                            ) {
                                dictationOptions.forEach { (tag, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            dictationLanguage = tag
                                            speechPreferences.edit().putString("dictation_language", tag).apply()
                                            dictationMenuExpanded = false
                                            status = "Dictation language set to $label. Offline support depends on the installed Android recognizer."
                                        },
                                    )
                                }
                            }
                        }
                    }
                    V2VoicePanel(
                        isListening = liveVoice,
                        feedback = if (liveVoice) livePhase else status,
                        onToggle = {
                            if (liveVoice) stopLiveVoice()
                            else if (session == null || busy) status = "Load a local model before starting a conversation."
                            else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginLiveVoice()
                            else livePermission.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onBack = { stopLiveVoice(); selectedTab = HomeTab.CHAT },
                    )
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Switch(checked = liveBargeEnabled, onCheckedChange = { liveBargeEnabled = it }, enabled = !liveVoice)
                        Text("Automatic voice interruption")
                    }
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Switch(checked = liveBackgroundEnabled, onCheckedChange = { liveBackgroundEnabled = it }, enabled = !liveVoice)
                        Text("Continue with screen locked (visible microphone notification)")
                    }
                    VoiceExperienceSettings(
                        enabled = !liveVoice && !busy,
                        mode = voiceMode,
                        onMode = { voiceMode=it; speechPreferences.edit().putString("voice_mode",it.name).apply() },
                        locale = dictationLanguage.takeUnless { it == "system" }?.let(Locale::forLanguageTag) ?: Locale.getDefault(),
                        preferred = preferredPack,
                        onPreferred = { preferredPack=it; speechPreferences.edit().putString("voice_pack",it).apply() },
                    )
                    KokoroSettings(
                        enabled = !liveVoice && !busy,
                        preferred = preferKokoro,
                        locale = dictationLanguage.takeUnless { it == "system" }?.let(Locale::forLanguageTag) ?: Locale.getDefault(),
                        voiceId = kokoroVoiceId,
                        onVoice = { kokoroVoiceId = it; speechPreferences.edit().putString("kokoro_voice_id", it).apply() },
                        onPreferred = { preferKokoro = it; speechPreferences.edit().putBoolean("prefer_kokoro", it).apply() },
                    )
                    if (!liveVoice) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            androidx.compose.material3.Switch(checked = liveToolsAllowed, onCheckedChange = { liveToolsAllowed = it })
                            Text("Allow explicit spoken research and memory commands")
                        }
                    }
                    if (liveVoice) {
                        Text("Voice session · $livePhase", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { stopLiveVoice() }) { Text("End conversation") }
                            TextButton(onClick = {
                                liveMuted = !liveMuted
                                if (liveMuted) { speechInput?.close(); liveListenResult?.complete(""); liveBargeInput?.close(); liveInterrupted = true; speechOutput?.stop(); liveTurnJob?.cancel(); livePhase = "Microphone muted" } else livePhase = "Listening"
                            }) { Text(if(liveMuted) "Unmute" else "Mute") }
                            TextButton(onClick = { liveCaptions = !liveCaptions }) { Text(if (liveCaptions) "Hide text" else "Show text") }
                        }
                        if (livePhase == "Speaking") {
                            Button(onClick = { liveInterrupted = true; speechOutput?.stop(); liveTurnJob?.cancel(); livePhase = "Listening to interruption" }) { Text("Interrupt speech") }
                        }
                    }
                    if (liveMetrics.isNotBlank()) Text(liveMetrics, style = MaterialTheme.typography.bodySmall)
                    if (liveCaptions && liveTranscript.isNotBlank()) {
                        Text("You: $liveTranscript")
                        Text(response)
                    }
                    if (prompt.isNotBlank()) {
                        Text("Transcript", style = MaterialTheme.typography.titleMedium)
                        Text(prompt, style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = { selectedTab = HomeTab.CHAT }) { Text("Use in chat") }
                    }
                }
                HomeTab.KNOWLEDGE -> {
                    KnowledgeWorkspace(
                        busy = busy,
                        onBusyChange = { busy = it },
                        onStatus = { status = it },
                        onCommitmentsUpdated = { commitmentsVersion += 1 },
                    )
                }
                HomeTab.DOWNLOADS -> {
                    ModelsManagementScreen(
                        models = models,
                        activeModelName = modelName,
                        deviceSnapshot = deviceSnapshot,
                        onImportModel = {
                            if (!busy) modelPicker.launch(arrayOf("*/*"))
                        },
                        onLoadModel = { model -> loadModel(model.file) },
                        onDeleteModel = { model -> pendingDeleteModel = model },
                        onDownloadModel = { entry ->
                            status = if (ModelDownloadCoordinator.start(context, entry.id)) {
                                "Download queued for ${entry.displayName}."
                            } else {
                                "Could not start the download. Retry from Models."
                            }
                        },
                        onCancelDownload = { entry ->
                            ModelDownloadCoordinator.cancel(context, entry.id)
                            status = "Download cancelled for ${entry.displayName}."
                        },
                        onRetryDownload = { entry ->
                            status = if (ModelDownloadCoordinator.start(context, entry.id)) {
                                "Retry queued for ${entry.displayName}."
                            } else {
                                "Could not retry the download. Try again."
                            }
                        },
                        onDownloadCompleted = { entry ->
                            scope.launch {
                                models = withContext(Dispatchers.IO) { LocalModelCatalog.list(context) }
                                status = "${entry.displayName} downloaded and verified. Choose Load when ready."
                            }
                        },
                    )
                }
                HomeTab.WORKSPACE -> {
                    when (workspaceDestination) {
                        "PROJECTS" -> WorkspaceProjectsScreen(
                            onBackToWorkspace = { workspaceDestination = "HUB" },
                            onOpenTasks = { workspaceDestination = "TASKS" },
                            onOpenDocuments = {
                                workspaceDestination = "HUB"
                                workspaceReturnFromKnowledge = true
                                selectedTab = HomeTab.KNOWLEDGE
                            },
                            onOpenActivity = { workspaceDestination = "ACTIVITY" },
                            onStatus = { status = it },
                        )
                        "TASKS" -> WorkspaceTasksScreen(
                            onBackToWorkspace = { workspaceDestination = "HUB" },
                            onOpenToday = {
                                workspaceDestination = "HUB"
                                selectedTab = HomeTab.TODAY
                            },
                            onStatus = { status = it },
                        )
                        "AUTOMATIONS" -> WorkspaceAutomationsScreen(
                            onBackToWorkspace = { workspaceDestination = "HUB" },
                            onStatus = { status = it },
                        )
                        "ACTIVITY" -> WorkspaceActivityScreen(
                            onBackToWorkspace = { workspaceDestination = "HUB" },
                            onStatus = { status = it },
                        )
                        "SAFETY" -> com.zalmoxis.app.ui.TaskDashboardScreen(
                            emergencyStopActive = emergencyStopActive,
                            selectedTier = autonomyTier,
                            onTierSelected = { newTier ->
                                scope.launch {
                                    val updated = memoryCore.updateAutonomySettings(
                                        tier = newTier,
                                        emergencyStopActive = emergencyStopActive,
                                        auditReason = "User selected tier ${newTier.name}",
                                    )
                                    autonomyTier = updated.tier
                                    status = "Autonomy tier persisted locally: ${updated.tier.name}."
                                }
                            },
                            onEmergencyStopTriggered = {
                                val nextStop = !emergencyStopActive
                                if (nextStop) {
                                    activeInferenceJob?.cancel()
                                    activeInferenceJob = null
                                    busy = false
                                    if (liveVoice) stopLiveVoice()
                                    speechOutput?.stop()
                                }
                                scope.launch {
                                    val updated = memoryCore.updateAutonomySettings(
                                        tier = if (nextStop) com.zalmoxis.app.execution.AutonomyTier.ASSIST else autonomyTier,
                                        emergencyStopActive = nextStop,
                                        auditReason = if (nextStop) "User triggered emergency panic stop" else "User reset emergency panic stop",
                                    )
                                    autonomyTier = updated.tier
                                    emergencyStopActive = updated.emergencyStopActive
                                    LocalMcpState.setEmergencyStop(updated.emergencyStopActive)
                                    status = if (updated.emergencyStopActive)
                                        "EMERGENCY PANIC STOP ACTIVE: Active sessions halted, tier reset to ASSIST, logged to audit ledger."
                                    else
                                        "Emergency stop reset and recorded in audit ledger."
                                }
                            },
                            onStatus = { status = it },
                        )
                        else -> {
                            val offlineReport = OfflineContractEvaluator.evaluate(
                                networkConnected = OfflineContractInspector.isNetworkConnected(context),
                                modelLoaded = session != null,
                                loadedModelName = modelName,
                                speechRecognitionAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                    runCatching {
                                        android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
                                    }.getOrDefault(false),
                                offlineTtsReady = speechOutputReady,
                            )
                            WorkspaceHubScreen(
                                onToday = { selectedTab = HomeTab.TODAY },
                                onKnowledge = {
                                    workspaceReturnFromKnowledge = true
                                    selectedTab = HomeTab.KNOWLEDGE
                                },
                                onModels = { selectedTab = HomeTab.DOWNLOADS },
                                onResearch = { selectedTab = HomeTab.RESEARCH },
                                onConnections = { selectedTab = HomeTab.AGENT_BRIDGE },
                                onSafety = { workspaceDestination = "SAFETY" },
                                onProjects = { workspaceDestination = "PROJECTS" },
                                onTasks = { workspaceDestination = "TASKS" },
                                onAutomations = { workspaceDestination = "AUTOMATIONS" },
                                onDocuments = {
                                    workspaceReturnFromKnowledge = true
                                    selectedTab = HomeTab.KNOWLEDGE
                                },
                                onActivity = { workspaceDestination = "ACTIVITY" },
                                onDelegatedWork = { selectedTab = HomeTab.AGENT_BRIDGE },
                                onStarterWorkflow = { command ->
                                    prompt = command
                                    selectedTab = HomeTab.CHAT
                                    status = "Starter workflow loaded. Tap Send to run locally."
                                },
                            )
                        }
                    }
                }
                HomeTab.RESEARCH -> {
                    ResearchWorkspace(
                        onBack = { selectedTab = HomeTab.WORKSPACE },
                        onKnowledge = { selectedTab = HomeTab.KNOWLEDGE },
                        initialTopic = researchTopic,
                        onInitialTopicConsumed = { researchTopic = ""; researchSaveRequested = false },
                        initialSaveProposal = researchSaveRequested,
                        initialGithubOnly = researchGithubOnly,
                        localRuntime = session,
                    )
                }
                HomeTab.AGENT_BRIDGE -> {
                    AgentBridgeWorkspace(
                        onBack = { selectedTab = HomeTab.WORKSPACE },
                        localRuntime = session,
                        inferenceBusy = busy,
                    )
                }
                HomeTab.SETTINGS -> {
                    if (showSettingsDiagnostics) {
                        androidx.compose.material3.TextButton(
                            onClick = { showSettingsDiagnostics = false },
                        ) { Text("‹ Back to Settings") }
                    }
                    Text("Settings", style = MaterialTheme.typography.headlineMedium)
                    androidx.compose.material3.OutlinedButton(
                        onClick = { selectedTab = HomeTab.DOWNLOADS },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Models & Downloads") }
                    AppUpdateSettings()
                    LegalNoticesSettings()
                    com.zalmoxis.app.proactive.BackgroundAssistanceSettings()
                    Text("Diagnostics", style = MaterialTheme.typography.titleMedium)
        if (modelName != null && session != null) {
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        benchmarkSummary = ""
                        status = "Running one warm-up and three measured CPU runs…"
                        try {
                            val activeRuntime = checkNotNull(session)
                            val samples = activeRuntime.runWarmBenchmark(
                                prompt = "Reply with exactly OK.",
                                measuredRuns = 3,
                            )
                            val file = withContext(Dispatchers.IO) {
                                saveBenchmarkReport(
                                    context,
                                    modelName ?: "unknown",
                                    modelSha256 ?: "",
                                    activeRuntime.runtimeName,
                                    activeRuntime.backendName,
                                    samples,
                                )
                            }
                            latestBenchmarkFile = file
                            val averageTotal = samples.map { it.totalMs }.average().toLong()
                            val firstTextTimes = samples.mapNotNull { it.firstTextMs }
                            val averageFirstText =
                                if (firstTextTimes.isEmpty()) null else firstTextTimes.average().toLong()
                            benchmarkSummary =
                                "3 measured runs · average first text: " +
                                    (averageFirstText?.let { "$it ms" } ?: "unavailable") +
                                    " · average total: $averageTotal ms"
                            status = "Benchmark saved in private app storage: ${file.name}"
                        } catch (error: Exception) {
                            status = error.message ?: "Benchmark failed."
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
            ) { Text("Run 3-run benchmark") }
            Text(
                "Runs a fixed prompt after one unreported warm-up. Reports latency and stream events; " +
                    "it does not claim token throughput.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (benchmarkSummary.isNotBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    benchmarkSummary,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = {
                        latestBenchmarkFile?.let { report ->
                            benchmarkExporter.launch(report.name)
                        }
                    },
                    enabled = !busy && latestBenchmarkFile != null,
                ) { Text("Export JSON") }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Models are stored in Zalmoxis private storage. Catalog downloads contact Hugging Face; " +
                "prompts, inference, and benchmark reports stay local. No account, analytics, or " +
                "model-provided tool execution is enabled.",
            style = MaterialTheme.typography.bodySmall,
        )
                }
            }
        }
        if (selectedTab == HomeTab.CHAT) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val secPrefsBar = remember(context) { context.getSharedPreferences("zalmoxis_security", Context.MODE_PRIVATE) }
                    var barPersona by remember {
                        mutableStateOf(secPrefsBar.getString("active_persona", com.zalmoxis.app.skills.SkillPersona.FRIDAY.name) ?: com.zalmoxis.app.skills.SkillPersona.FRIDAY.name)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        androidx.compose.foundation.layout.Box {
                            TextButton(
                                enabled = !speechActive,
                                onClick = { dictationMenuExpanded = true },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) { Text("Mic: $dictationLanguageLabel", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            DropdownMenu(
                                expanded = dictationMenuExpanded,
                                onDismissRequest = { dictationMenuExpanded = false },
                            ) {
                                dictationOptions.forEach { (tag, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            dictationLanguage = tag
                                            speechPreferences.edit().putString("dictation_language", tag).apply()
                                            dictationMenuExpanded = false
                                            status = "Dictation language set to $label. Retry the microphone."
                                        },
                                    )
                                }
                            }
                        }
                        listOf(
                            com.zalmoxis.app.skills.SkillPersona.FRIDAY,
                            com.zalmoxis.app.skills.SkillPersona.DUME,
                            com.zalmoxis.app.skills.SkillPersona.KAREN,
                        ).forEach { p ->
                            val active = p.name == barPersona
                            TextButton(
                                onClick = {
                                    barPersona = p.name
                                    secPrefsBar.edit().putString("active_persona", p.name).apply()
                                    status = "Persona: ${p.name} (${p.roleDescription})"
                                },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    if (active) "● ${p.name}" else p.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (priorTurns.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    val compacted = com.zalmoxis.app.expansion.ThreadCompactor.compactForNewThread(priorTurns)
                                    priorTurns = emptyList()
                                    activePrompt = ""
                                    response = ""
                                    prompt = compacted
                                    status = "Compacted thread into fresh context (ProjectContextFirewall active)."
                                },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("Compact", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.IconButton(
                            onClick = { imagePicker.launch(arrayOf("image/*")) },
                            enabled = modelName != null && !busy,
                            modifier = Modifier.size(40.dp),
                        ) { V2Icon("Attach", modifier = Modifier.size(20.dp), tint = if (modelName != null && !busy) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) }
                        androidx.compose.material3.IconButton(
                            onClick = {
                                if (speechActive) {
                                    speechInput?.cancel()
                                    speechInput = null
                                    speechActive = false
                                    status = "Dictation stopped."
                                } else if (ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED) {
                                    startOnDeviceSpeech()
                                } else {
                                    microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.size(40.dp),
                        ) {
                            V2Icon(
                                if (speechActive) "Stop" else "Microphone",
                                modifier = Modifier.size(20.dp),
                                tint = if (speechActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            modifier = Modifier.weight(1f),
                            placeholder = {
                                Text(
                                    if (modelName == null) "Ask or capture a commitment…"
                                    else "Ask Zalmoxis…",
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            },
                            enabled = !busy && !speechActive,
                            maxLines = 3,
                            singleLine = false,
                        )
                                Button(
                                    modifier = Modifier.size(44.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                    onClick = { handleChatSend(prompt, imageFile) },
                                    enabled = (prompt.isNotBlank() || imageFile != null) && !busy,
                                ) {
                                    V2Icon("Send", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimary)
                                }
                        
                        
                    }
                    if (imageFile != null) {
                        TextButton(
                            onClick = {
                                val pending = imageFile
                                imageFile = null
                                scope.launch { withContext(Dispatchers.IO) { pending?.delete() } }
                            },
                        ) { Text("Remove attached image") }
                    }
                }
            }
        }
        }
        if (selectedTab == HomeTab.CHAT || selectedTab == HomeTab.VOICE) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                when (selectedTab) {
                    HomeTab.CHAT -> {
                        if (showConversationHistory) {
                            ConversationHistoryScreen(
                                conversations = availableConversations,
                                query = conversationHistoryQuery,
                                includeArchived = includeArchivedConversations,
                                onQueryChanged = { conversationHistoryQuery = it },
                                onIncludeArchivedChanged = { includeArchivedConversations = it },
                                onSelectConversation = { conversationId ->
                                    scope.launch {
                                        activeConversationId = conversationId
                                        refreshConversation(conversationId)
                                        showConversationHistory = false
                                    }
                                },
                                onNewConversation = {
                                    scope.launch {
                                        val created = conversationStore.createConversation()
                                        activeConversationId = created.id
                                        activeConversationTitle = created.title
                                        chatScreenMessages = emptyList()
                                        prompt = ""
                                        response = ""
                                        activePrompt = ""
                                        priorTurns = emptyList()
                                        editingConversationMessageId = null
                                        showConversationHistory = false
                                    }
                                },
                                onPinConversation = { conversation ->
                                    scope.launch {
                                        conversationStore.setPinned(conversation.id, !conversation.pinned)
                                        availableConversations = if (conversationHistoryQuery.isBlank()) {
                                            conversationStore.listConversations(includeArchivedConversations)
                                        } else {
                                            conversationStore.searchConversations(
                                                conversationHistoryQuery,
                                                includeArchived = includeArchivedConversations,
                                            )
                                        }
                                    }
                                },
                                onArchiveConversation = { conversation ->
                                    scope.launch {
                                        conversationStore.setArchived(conversation.id, !conversation.archived)
                                        availableConversations = if (conversationHistoryQuery.isBlank()) {
                                            conversationStore.listConversations(includeArchivedConversations)
                                        } else {
                                            conversationStore.searchConversations(
                                                conversationHistoryQuery,
                                                includeArchived = includeArchivedConversations,
                                            )
                                        }
                                    }
                                },
                                onRenameConversation = { conversation, title ->
                                    scope.launch {
                                        conversationStore.renameConversation(conversation.id, title)
                                        if (activeConversationId == conversation.id) activeConversationTitle = title
                                        availableConversations = if (conversationHistoryQuery.isBlank()) {
                                            conversationStore.listConversations(includeArchivedConversations)
                                        } else {
                                            conversationStore.searchConversations(
                                                conversationHistoryQuery,
                                                includeArchived = includeArchivedConversations,
                                            )
                                        }
                                    }
                                },
                                onDeleteConversation = { conversation ->
                                    scope.launch {
                                        conversationStore.deleteConversation(conversation.id)
                                        if (activeConversationId == conversation.id) {
                                            activeConversationId = null
                                            activeConversationTitle = ConversationStore.DEFAULT_TITLE
                                            chatScreenMessages = emptyList()
                                            response = ""
                                            activePrompt = ""
                                            priorTurns = emptyList()
                                        }
                                        availableConversations = conversationStore.listConversations(includeArchivedConversations)
                                    }
                                },
                                onExportConversation = { conversation ->
                                    scope.launch {
                                        val exported = conversationStore.exportConversation(conversation.id)
                                        if (exported == null) {
                                            status = "This conversation is no longer available to export."
                                        } else {
                                            val payload = JSONObject()
                                                .put("title", exported.conversation.title)
                                                .put(
                                                    "messages",
                                                    JSONArray().apply {
                                                        exported.messages.forEach { item ->
                                                            put(
                                                                JSONObject()
                                                                    .put("role", item.role)
                                                                    .put("content", item.content)
                                                                    .put("createdAtMillis", item.createdAtMillis),
                                                            )
                                                        }
                                                    },
                                                )
                                                .toString(2)
                                            shareText(exported.conversation.title, payload, "application/json")
                                        }
                                    }
                                },
                                onBack = { showConversationHistory = false },
                            )
                        } else {
                            ChatConversationScreen(
                                conversationTitle = activeConversationTitle,
                                messages = chatScreenMessages,
                                composerText = prompt,
                                activity = assistantActivityForRuntime(
                                    searching = busy && status.contains("search", ignoreCase = true),
                                    readingDocuments = busy && status.contains("reading", ignoreCase = true),
                                    retrievingMemory = busy && status.contains("memory", ignoreCase = true),
                                    waitingForApproval = pendingToolApproval != null ||
                                        pendingSkillProposal?.previewRequest != null,
                                    generating = busy,
                                    error = !busy && listOf("failed", "error", "could not").any {
                                        status.contains(it, ignoreCase = true)
                                    },
                                    cancelled = !busy && status.contains("cancelled", ignoreCase = true),
                                ),
                                modelLabel = modelName?.let { "Local model · $it" } ?: "No local model loaded",
                                busy = busy,
                                onComposerTextChanged = { prompt = it },
                                onSend = { handleChatSend(prompt, imageFile) },
                                onStop = {
                                    activeInferenceJob?.cancel()
                                    activeInferenceJob = null
                                    liveTurnJob?.cancel()
                                    busy = false
                                    status = "Inference cancelled."
                                },
                                onNewConversation = {
                                    if (busy) {
                                        status = "Stop the current response before starting a new conversation."
                                    } else {
                                        scope.launch {
                                            val created = conversationStore.createConversation()
                                            activeConversationId = created.id
                                            activeConversationTitle = created.title
                                            chatScreenMessages = emptyList()
                                            prompt = ""
                                            response = ""
                                            activePrompt = ""
                                            priorTurns = emptyList()
                                            editingConversationMessageId = null
                                            status = "New conversation ready."
                                        }
                                    }
                                },
                                onOpenHistory = {
                                    conversationHistoryQuery = ""
                                    includeArchivedConversations = false
                                    showConversationHistory = true
                                },
                                onOpenModelPicker = {
                                    returnToChatFromModels = true
                                    selectedTab = HomeTab.DOWNLOADS
                                },
                                onStartVoice = { selectedTab = HomeTab.VOICE },
                                onAttach = {
                                    if (modelName == null) {
                                        status = "Load a local model before attaching an image."
                                    } else if (!busy) {
                                        imagePicker.launch(arrayOf("image/*"))
                                    }
                                },
                                onCopyMessage = { message ->
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                        as? android.content.ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        android.content.ClipData.newPlainText("Zalmoxis message", message.content),
                                    )
                                    status = "Message copied."
                                },
                                onEditUserMessage = { message ->
                                    editingConversationMessageId = message.id
                                    prompt = message.content
                                },
                                onRegenerateMessage = { message ->
                                    scope.launch {
                                        val conversationId = activeConversationId ?: return@launch
                                        val persisted = conversationStore.getMessages(conversationId)
                                        val assistantIndex = persisted.indexOfFirst { it.id == message.id }
                                        val sourceQuestion = persisted.take(assistantIndex.coerceAtLeast(0))
                                            .lastOrNull { it.role == "user" }
                                        if (sourceQuestion == null) {
                                            status = "The source question for this response is no longer available."
                                        } else {
                                            editingConversationMessageId = sourceQuestion.id
                                            handleChatSend(sourceQuestion.content, null)
                                        }
                                    }
                                },
                                onShareMessage = { message -> shareText("Share Zalmoxis message", message.content) },
                                onSpeakMessage = { message ->
                                    val current = speechOutput
                                    if (current != null && speechOutputReady) {
                                        current.speak(message.content)
                                    } else if (!speechOutputInitializing) {
                                        speechOutputReady = false
                                        speechOutputInitializing = true
                                        speechOutput = OfflineSpeechOutput(
                                            context,
                                            locale = dictationLanguage.takeUnless { it == "system" }
                                                ?.let(Locale::forLanguageTag) ?: Locale.getDefault(),
                                            preferKokoro = preferKokoro,
                                            kokoroVoiceId = kokoroVoiceId,
                                            mode = voiceMode,
                                            preferredPack = preferredPack,
                                        ) { ready, messageText ->
                                            speechOutputReady = ready
                                            speechOutputInitializing = false
                                            status = messageText
                                            if (ready) speechOutput?.speak(message.content)
                                        }
                                    }
                                },
                                onSaveMessageToKnowledge = { message ->
                                    val citations = (message.citations + sourceUrlsFrom(message.content))
                                        .map { it.trimEnd('.', ',', ';', ':', ')', ']') }
                                        .filter { GeneralWebResearch.validUrl(it) }
                                        .distinct()
                                        .take(8)
                                    if (citations.isEmpty()) {
                                        status = "This response has no verifiable source URL to save as a provenance-backed research draft."
                                    } else {
                                        scope.launch {
                                            try {
                                                LocalKnowledgeVault.importResearchDraft(
                                                    context,
                                                    activeConversationTitle,
                                                    message.content,
                                                    citations,
                                                )
                                                status = "Saved as an unverified, source-linked research draft in Knowledge."
                                            } catch (error: Exception) {
                                                status = error.message ?: "Could not save this response to Knowledge."
                                            }
                                        }
                                    }
                                },
                                onCitationSelected = { citation ->
                                    val safeUrl = citation.trimEnd('.', ',', ';', ':', ')', ']')
                                    if (GeneralWebResearch.validUrl(safeUrl)) {
                                        runCatching {
                                            context.startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    Uri.parse(safeUrl),
                                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }.onFailure { error ->
                                            status = error.message ?: "Could not open this source."
                                        }
                                    } else {
                                        status = "This citation does not contain a valid HTTPS source URL."
                                    }
                                },
                            )
                        }
                    }
                    HomeTab.VOICE -> {
                        ImmersiveVoiceScreen(
                            state = voiceSessionStateFromRuntime(
                                active = liveVoice,
                                phase = livePhase,
                                muted = liveMuted,
                                permissionRequired = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) != PackageManager.PERMISSION_GRANTED,
                                hasError = liveVoiceError != null,
                            ),
                            transcript = liveTranscript,
                            assistantReply = response,
                            captionsVisible = liveCaptions,
                            outputRouteLabel = null,
                            errorMessage = liveVoiceError,
                            onStart = {
                                if (emergencyStopActive) {
                                    liveVoiceError = "Emergency Stop is active. Reset Safety & Audit Controls before starting Voice."
                                    status = liveVoiceError!!
                                } else if (session == null || busy) {
                                    liveVoiceError = "Load a local model before starting a conversation."
                                    status = liveVoiceError!!
                                } else if (ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED
                                ) {
                                    beginLiveVoice()
                                } else {
                                    livePermission.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onEnd = { stopLiveVoice() },
                            onToggleMute = {
                                liveMuted = !liveMuted
                                if (liveMuted) {
                                    speechInput?.close()
                                    liveListenResult?.complete("")
                                    liveBargeInput?.close()
                                    liveInterrupted = true
                                    speechOutput?.stop()
                                    liveTurnJob?.cancel()
                                    livePhase = "Microphone muted"
                                } else {
                                    livePhase = "Listening"
                                }
                            },
                            onInterrupt = {
                                liveInterrupted = true
                                speechOutput?.stop()
                                liveTurnJob?.cancel()
                                livePhase = "Listening to interruption"
                            },
                            onToggleCaptions = { liveCaptions = !liveCaptions },
                            onReturnToChat = {
                                stopLiveVoice()
                                selectedTab = HomeTab.CHAT
                            },
                            onOpenVoiceSettings = {
                                previousSettingsTab = HomeTab.VOICE.name
                                settingsInitialCategory = "voice"
                                showSettingsDiagnostics = false
                                settingsDestinationActive = false
                                selectedTab = HomeTab.SETTINGS
                            },
                        )
                    }
                    else -> Unit
                }
            }
        }
        if (selectedTab == HomeTab.SETTINGS && !showSettingsDiagnostics) {
            SettingsHubScreen(
                onBack = {
                    settingsInitialCategory = null
                    selectedTab = runCatching { HomeTab.valueOf(previousSettingsTab) }
                        .getOrDefault(HomeTab.TODAY)
                },
                onModels = { settingsDestinationActive = true; selectedTab = HomeTab.DOWNLOADS },
                onKnowledge = { settingsDestinationActive = true; selectedTab = HomeTab.KNOWLEDGE },
                onResearch = { settingsDestinationActive = true; selectedTab = HomeTab.RESEARCH },
                onConnections = { settingsDestinationActive = true; selectedTab = HomeTab.AGENT_BRIDGE },
                onDiagnostics = { showSettingsDiagnostics = true },
                onWorkspace = { settingsDestinationActive = true; selectedTab = HomeTab.WORKSPACE },
                themeMode = themeMode.name,
                initialCategory = settingsInitialCategory,
                onThemeChange = { value ->
                    appearance.setThemeMode(ZalmoxisThemeMode.fromStoredValue(value))
                },
                memoryCore = memoryCore,
                onVoiceSettingsChanged = { snapshot ->
                    voiceMode = VoiceMode.entries.firstOrNull { it.name.equals(snapshot.voiceMode, ignoreCase = true) } ?: voiceMode
                    preferredPack = snapshot.voicePack
                    preferKokoro = snapshot.preferKokoro
                    kokoroVoiceId = snapshot.kokoroVoiceId
                    dictationLanguage = snapshot.dictationLanguage
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
        V2Navigation(
            selected = selectedTab.name,
            onNavigate = { key ->
                settingsDestinationActive = false
                returnToChatFromModels = false
                workspaceReturnFromKnowledge = false
                showSettingsDiagnostics = false
                settingsInitialCategory = null
                selectedTab = runCatching { HomeTab.valueOf(key) }.getOrDefault(HomeTab.CHAT)
                if (selectedTab == HomeTab.WORKSPACE) workspaceDestination = "HUB"
            },
        )
    }


    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Leave Zalmoxis?") },
            text = { Text("Your current session will close. Cancel to stay in the app.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmExit = false
                    (context as? android.app.Activity)?.finish()
                }) { Text("Exit") }
            },
            dismissButton = {
                TextButton(onClick = { confirmExit = false }) { Text("Stay") }
            },
        )
    }

    if (incomingSharedText != null) {
        val sharedProposals = remember(incomingSharedText) {
            CommitmentEngine.extractFromSharedText(incomingSharedText)
        }
        AlertDialog(
            onDismissRequest = onSharedTextHandled,
            title = { Text("Receive shared message?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Source: Android share sheet (sender identity not verified).")
                    Text(
                        incomingSharedText.take(1200),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 10,
                    )
                    Text(
                        "Found ${sharedProposals.size} candidate commitment(s). Saving to Today marks them as unconfirmed suggestions until you review them.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (sharedProposals.isNotEmpty()) {
                        TextButton(onClick = {
                            val toSave = sharedProposals
                            onSharedTextHandled()
                            scope.launch {
                                val existing = memoryCore.listCommitments(
                                    MemoryScopePolicy.PERSONAL_USER,
                                    MemoryScopePolicy.PERSONAL_CLIENT,
                                    includeClosed = false,
                                ).toMutableList()
                                toSave.forEach { proposal ->
                                    val conflict = CommitmentEngine.detectDuplicateOrConflict(proposal, existing)
                                    val saved = memoryCore.saveCommitment(
                                        MemoryScopePolicy.PERSONAL_USER,
                                        MemoryScopePolicy.PERSONAL_CLIENT,
                                        proposal = if (conflict != null) {
                                            proposal.copy(uncertaintyNote = conflict.reason)
                                        } else proposal,
                                        conflictWithId = conflict?.existingId,
                                    )
                                    existing += saved
                                }
                                commitmentsVersion += 1
                                selectedTab = HomeTab.TODAY
                                status = "Saved ${toSave.size} unconfirmed commitment(s) from share-in to Today."
                            }
                        }) { Text("Save to Today (${sharedProposals.size})") }
                    }
                    TextButton(onClick = {
                        prompt = incomingSharedText.take(AgentBridgeHandoff.MAX_MESSAGE_LENGTH)
                        selectedTab = HomeTab.CHAT
                        onSharedTextHandled()
                    }) { Text("Chat draft") }
                }
            },
            dismissButton = {
                TextButton(onClick = onSharedTextHandled) { Text("Discard") }
            },
        )
    }

    pendingToolApproval?.let { req ->
        com.zalmoxis.app.ui.ActionPreviewDialog(
            request = req,
            onApproveAndExecute = { approval ->
                val modelRequest = pendingModelToolApproval
                if (modelRequest != null && modelRequest.request == req) {
                    pendingToolApproval = null
                    pendingModelToolApproval = null
                    if (emergencyStopActive) {
                        ModelToolApprovalBroker.resolve(modelRequest, null)
                        status = "Emergency Stop is active. Model tool execution is blocked."
                        return@ActionPreviewDialog
                    }
                    val (modelApprovalValid, modelApprovalReason) =
                        com.zalmoxis.app.security.ActionApprovalPolicy.verifyApproval(req, approval)
                    if (!modelApprovalValid) {
                        ModelToolApprovalBroker.resolve(modelRequest, null)
                        status = "Approval verification rejected: $modelApprovalReason"
                        return@ActionPreviewDialog
                    }
                    ModelToolApprovalBroker.resolve(modelRequest, approval)
                    status = "Approval verified. The model is continuing its tool call."
                    return@ActionPreviewDialog
                }
                val proposal = pendingToolProposal
                pendingToolApproval = null
                pendingToolProposal = null
                if (emergencyStopActive) {
                    status = "Emergency Stop is active. Reset Safety & Audit Controls before executing tools."
                    return@ActionPreviewDialog
                }
                val (verifiedOk, verifyReason) = com.zalmoxis.app.security.ActionApprovalPolicy.verifyApproval(req, approval)
                if (!verifiedOk) {
                    status = "Approval verification rejected: $verifyReason"
                    return@ActionPreviewDialog
                }
                if (proposal != null && proposal.toolName == "save_commitment") {
                    scope.launch {
                        val title = proposal.parameters["title"].orEmpty()
                        if (title.isNotBlank()) {
                            memoryCore.saveCommitment(
                                MemoryScopePolicy.PERSONAL_USER,
                                MemoryScopePolicy.PERSONAL_CLIENT,
                                proposal = CommitmentCaptureProposal(
                                    title = title,
                                    dueLabel = proposal.parameters["due"],
                                    sourceType = CommitmentSourceType.EXPLICIT_CHAT,
                                    explicitCapture = true,
                                ),
                            )
                            commitmentsVersion += 1
                            response += "\n\n[Approved Tool: save_commitment · digest ${approval.approvedPayloadHash.take(12)}]\nSaved to Today: $title"
                            status = "Approved and saved commitment to Today."
                        }
                    }
                } else if (proposal != null) {
                    response += "\n\n[Approved Tool: ${proposal.toolName} · digest ${approval.approvedPayloadHash.take(12)}]\nParameters: ${proposal.parameters}"
                    status = "Approved '${proposal.toolName}' with payload digest ${approval.approvedPayloadHash.take(12)}."
                }
            },
            onDismiss = {
                val modelRequest = pendingModelToolApproval
                if (modelRequest != null && modelRequest.request == req) {
                    ModelToolApprovalBroker.resolve(modelRequest, null)
                    pendingModelToolApproval = null
                }
                pendingToolApproval = null
                pendingToolProposal = null
                status = "Model tool proposal rejected by user."
            },
        )
    }

    pendingSkillProposal?.previewRequest?.let { req ->
        com.zalmoxis.app.ui.ActionPreviewDialog(
            request = req,
            onApproveAndExecute = { approval ->
                val proposal = pendingSkillProposal
                pendingSkillProposal = null
                if (emergencyStopActive) {
                    status = "Emergency Stop is active. Native skill execution blocked."
                    return@ActionPreviewDialog
                }
                val (verifiedOk, verifyReason) = com.zalmoxis.app.security.ActionApprovalPolicy.verifyApproval(req, approval)
                if (!verifiedOk) {
                    status = "Approval verification rejected: $verifyReason"
                    return@ActionPreviewDialog
                }
                if (proposal != null) {
                    val res = runCatching {
                        com.zalmoxis.app.skills.NativeDeviceSkillsBridge.executeApproved(context, proposal)
                    }.getOrElse { err ->
                        com.zalmoxis.app.skills.ActionResult(false, err.message ?: "Skill execution failed.", "error")
                    }
                    response = "${res.message}\n[Audit: ${res.auditHash.take(12)} · Payload: ${approval.approvedPayloadHash.take(12)}]"
                    status = if (res.success) "Approved and executed '${proposal.title}'." else res.message
                }
            },
            onDismiss = {
                pendingSkillProposal = null
                status = "Native skill action cancelled by user."
            },
        )
    }

    pendingDeleteModel?.let { model ->
        AlertDialog(
            onDismissRequest = { pendingDeleteModel = null },
            title = { Text("Delete local model?") },
            text = { Text("Remove ${model.name} from this device? You may need to import or download it again.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteModel = null
                        scope.launch {
                            busy = true
                            try {
                                val removed = withContext(Dispatchers.IO) { LocalModelCatalog.delete(model) }
                                if (removed) {
                                    if (model.name == modelName) {
                                        session?.close()
                                        session = null
                                        modelName = null
                                        modelSha256 = null
                                        response = ""
                                        activePrompt = ""
                                        priorTurns = emptyList()
                                        context.getSharedPreferences("model_state", Context.MODE_PRIVATE)
                                            .edit().remove("last_model_name").apply()
                                    }
                                    models = withContext(Dispatchers.IO) { LocalModelCatalog.list(context) }
                                }
                                status = if (removed) "Model deleted." else "Could not verify model deletion."
                            } catch (error: Exception) {
                                status = error.message ?: "Could not delete the model."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy,
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteModel = null }) { Text("Cancel") }
            },
        )
    }

}

@Composable
private fun CatalogDownloadCard(
    entry: ModelCatalogEntry,
    installed: Boolean,
    recommended: Boolean = false,
    compatible: Boolean = true,
    onInstalled: () -> Unit,
) {
    val context = LocalContext.current
    var downloadState by remember(entry.id) { mutableStateOf<ModelDownloadState?>(null) }
    var actionMessage by remember(entry.id) { mutableStateOf<String?>(null) }

    DisposableEffect(context, entry.id) {
        val owner = context as? LifecycleOwner ?: return@DisposableEffect onDispose {}
        val liveData = ModelDownloadCoordinator.observe(context, entry.id)
        val observer = Observer<ModelDownloadState> { state -> downloadState = state }
        liveData.observe(owner, observer)
        onDispose { liveData.removeObserver(observer) }
    }

    LaunchedEffect(downloadState?.status, installed) {
        if (downloadState?.status == ModelDownloadStatus.SUCCEEDED && !installed) onInstalled()
    }

    val transferStatus = downloadState?.status
    val downloaded = downloadState?.bytesDownloaded ?: 0L
    val total = downloadState?.totalBytes ?: entry.sizeBytes
    val progressPercent = if (total > 0L) ((downloaded * 100L) / total).toInt() else -1
    val active = transferStatus == ModelDownloadStatus.RUNNING ||
        transferStatus == ModelDownloadStatus.ENQUEUED
    val finished = installed && transferStatus != ModelDownloadStatus.RUNNING &&
        transferStatus != ModelDownloadStatus.ENQUEUED

    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(entry.displayName, style = MaterialTheme.typography.titleSmall)
                when {
                    recommended -> Text("RECOMMENDED", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                    !compatible -> Text("EXCEEDS RAM", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(
                "${entry.summary} ${formatBytes(entry.sizeBytes)} · ${entry.minimumMemoryGb} GB RAM guidance · " +
                    "${entry.modalities.joinToString().replaceFirstChar { it.uppercase() }} · ${entry.licenseName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Source: ${entry.repoId} at pinned revision ${entry.revision.take(10)}… · License: ${entry.licenseUrl}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (active) {
                LinearProgressIndicator(
                    progress = { (progressPercent.coerceIn(0, 100)) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (progressPercent >= 0) {
                        "Downloading: $progressPercent% (${formatBytes(downloaded)} / ${formatBytes(total)})"
                    } else {
                        "Download queued…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (transferStatus == ModelDownloadStatus.FAILED) {
                Text(
                    downloadState?.error ?: "Download failed. Retry to resume the verified partial transfer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (transferStatus == ModelDownloadStatus.CANCELLED) {
                Text(
                    "Download cancelled. A valid partial transfer may resume on retry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            actionMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    if (active) {
                        ModelDownloadCoordinator.cancel(context, entry.id)
                    } else if (!installed) {
                        actionMessage = if (ModelDownloadCoordinator.start(context, entry.id)) null
                        else "Download could not be started."
                    }
                },
                enabled = active || !installed,
            ) {
                Text(
                    when {
                        active -> "Cancel download"
                        installed -> "Installed"
                        transferStatus == ModelDownloadStatus.FAILED ||
                            transferStatus == ModelDownloadStatus.CANCELLED -> "Retry download"
                        else -> "Download"
                    }
                )
            }
        }
    }
}

private fun formatTimestamp(epochMs: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))

private fun formatBytes(size: Long): String = when {
    size >= (1L shl 30) -> String.format("%.1f GiB", size / (1L shl 30).toDouble())
    size >= (1L shl 20) -> String.format("%.0f MiB", size / (1L shl 20).toDouble())
    else -> String.format("%.0f KiB", size / 1024.0)
}

private suspend fun saveBenchmarkReport(
    context: Context,
    modelName: String,
    modelSha256: String,
    runtimeName: String,
    backendName: String,
    samples: List<InferenceSample>,
): File {
    val directory = File(context.filesDir, "benchmarks").apply { mkdirs() }
    val createdAt = System.currentTimeMillis()
    val runs = JSONArray()
    samples.forEach { sample ->
        runs.put(
            JSONObject()
                .put("run", sample.run)
                .put("first_text_ms", sample.firstTextMs ?: JSONObject.NULL)
                .put("total_ms", sample.totalMs)
                .put("stream_events", sample.streamEvents)
        )
    }
    val report = JSONObject()
        .put("schema_version", 1)
        .put("created_at_epoch_ms", createdAt)
        .put("model_file", modelName)
        .put("model_sha256", modelSha256)
        .put("runtime", runtimeName)
        .put("backend", backendName)
        .put("device_manufacturer", Build.MANUFACTURER)
        .put("device_model", Build.MODEL)
        .put("android_api", Build.VERSION.SDK_INT)
        .put("protocol", "one warm-up excluded; three fresh-conversation runs; fixed prompt")
        .put("prompt", "Reply with exactly OK.")
        .put("unit_note", "stream_events are runtime events, not token counts")
        .put("runs", runs)
    return File(directory, "benchmark-$createdAt.json").apply {
        writeText(report.toString(2))
    }
}

private fun copyImage(context: Context, uri: Uri): File {
    val mimeType = context.contentResolver.getType(uri)
    require(mimeType?.startsWith("image/", ignoreCase = true) == true) {
        "Choose an image file."
    }
    val directory = File(context.cacheDir, "zalmoxis-attachments").apply { mkdirs() }
    val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "img"
    val destination = File(directory, "image-${java.util.UUID.randomUUID()}.$extension")
    try {
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Could not open the selected image." }
            destination.outputStream().use { output -> input.copyTo(output) }
        }
        require(destination.length() > 0L) { "The selected image is empty." }
        return destination
    } catch (error: Throwable) {
        destination.delete()
        throw error
    }
}
