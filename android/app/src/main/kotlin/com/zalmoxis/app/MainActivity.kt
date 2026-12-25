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
import androidx.compose.runtime.collectAsState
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
        setContent {
            ZalmoxisTheme {
                val isLight = !androidx.compose.foundation.isSystemInDarkTheme()
                val bgArgb = MaterialTheme.colorScheme.background.toArgb()
                androidx.compose.runtime.SideEffect {
                    @Suppress("DEPRECATION")
                    run {
                        window.statusBarColor = bgArgb
                        window.navigationBarColor = bgArgb
                    }
                    WindowInsetsControllerCompat(window, window.decorView).apply {
                        isAppearanceLightStatusBars = isLight
                        isAppearanceLightNavigationBars = isLight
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
        Regex(
            "^(?:please\\s+)?(?:search|research|look up|browse|find(?:\\s+information)?|look at|check out)\\s+(.{3,160})\\s+(?:on|over)\\s+(?:the\\s+)?(?:web|internet|online)$",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            "^(?:can|could|would) you (?:please\\s+)?(?:search|research|look up|browse|find)\\s+(.{3,160})\\s+(?:on|over)\\s+(?:the\\s+)?(?:web|internet|online)$",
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
        "^(?:(?:can|could|would) you|are you able to) (?:please )?(?:search|research|look up|browse|access|look at things on) (?:the )?(?:internet|web|online)$|^(?:can|could|would) you (?:please )?(?:search or look at things on|search and look at) (?:the )?(?:internet|web|online)$",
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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
    var session by remember { mutableStateOf<OnDeviceInferenceRuntime?>(null) }
    var models by remember { mutableStateOf(emptyList<LocalModel>()) }
    var modelName by remember { mutableStateOf<String?>(null) }
    var modelSha256 by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Choose a compatible .litertlm or .gguf file stored on this device.") }
    var prompt by rememberSaveable { mutableStateOf("") }
    val pendingGalleryMobileAction by GalleryTaskEventStore.mobileAction.collectAsState()
    val cameraPermissionRequest = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = GalleryTaskEventStore.mobileAction.value
        if (action != null) {
            if (granted) {
                runCatching { GalleryMobileActionExecutor.execute(context, action) }
                    .onSuccess { status = "Android action opened for your review." }
                    .onFailure { error -> status = error.message ?: "Could not perform the Android action." }
            } else {
                status = "Camera permission was denied; the flashlight action was not run."
            }
            GalleryTaskEventStore.clearAction()
        }
    }
    var imageFile by remember { mutableStateOf<File?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    var galleryWorkbenchOpen by rememberSaveable { mutableStateOf(false) }
    var speechInput by remember { mutableStateOf<OnDeviceSpeechInput?>(null) }
    var speechActive by remember { mutableStateOf(false) }
    var liveVoice by remember { mutableStateOf(false) }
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
    val voiceController = remember { com.zalmoxis.app.voice.VoiceSessionLifecycleController() }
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
    var pendingToolProposal by remember { mutableStateOf<com.zalmoxis.app.execution.ProposedToolAction?>(null) }
    var pendingSkillProposal by remember { mutableStateOf<com.zalmoxis.app.skills.SkillActionProposal?>(null) }
    var busy by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.CHAT) }
    val drawerState = androidx.compose.material3.rememberDrawerState(initialValue = androidx.compose.material3.DrawerValue.Closed)
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    var showModelPersonaSheet by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showDeviceDiagnosticsSheet by remember { mutableStateOf(false) }
    val customPersonaRegistry = remember { com.zalmoxis.app.expansion.CustomPersonaRegistry() }
    val securityPrefs = remember(context) { context.getSharedPreferences("zalmoxis_security", Context.MODE_PRIVATE) }
    var activePersonaName by remember {
        mutableStateOf(securityPrefs.getString("active_persona", com.zalmoxis.app.skills.SkillPersona.FRIDAY.name) ?: com.zalmoxis.app.skills.SkillPersona.FRIDAY.name)
    }
    var priorTurnMeta by remember { mutableStateOf<Map<Int, com.zalmoxis.app.ui.ChatTurnMeta>>(emptyMap()) }
    var activeCitationsLabel by remember { mutableStateOf<String?>(null) }
    var activeActionPreview by remember { mutableStateOf<com.zalmoxis.app.security.ActionPreviewRequest?>(null) }
    val deviceSnapshot = remember(selectedTab, busy) {
        runCatching { DeviceQualificationInspector.capture(context) }.getOrElse {
            DeviceSnapshot(0.0, 0L, false, null, false, false, ThermalTier.NOMINAL)
        }
    }
    val inferenceBudget = remember(deviceSnapshot) { DeviceQualificationPolicy.evaluateBudget(deviceSnapshot) }
    var confirmExit by remember { mutableStateOf(false) }

    LaunchedEffect(status) {
        if (status != "Choose a compatible .litertlm or .gguf file stored on this device." && status.isNotBlank()) {
            snackbarHostState.showSnackbar(
                message = status,
                duration = androidx.compose.material3.SnackbarDuration.Short,
            )
        }
    }

    // Android's back gesture is triggered by swiping inward from either screen edge.
    // The app uses Compose tabs rather than navigation destinations, so without
    // this handler Android finishes the Activity even when another tab is visible.
    BackHandler(enabled = true) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
            return@BackHandler
        }
        selectedTab = when (selectedTab) {
            HomeTab.CHAT -> {
                confirmExit = true
                HomeTab.CHAT
            }
            HomeTab.RESEARCH, HomeTab.AGENT_BRIDGE, HomeTab.SETTINGS -> HomeTab.WORKSPACE
            else -> HomeTab.CHAT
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
        val wasRunning = liveVoice || liveJob != null || liveTurnJob != null || LiveVoiceService.running.value
        liveEpoch++
        liveVoice = false
        voiceController.stopAll()
        liveTurnJob?.cancel()
        liveTurnJob = null
        liveJob?.cancel()
        liveJob = null
        LiveVoiceService.stop(context)
        liveListenResult?.cancel()
        liveListenResult = null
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
        if (wasRunning) busy = false
        livePhase = "Idle"
    }

    fun beginLiveVoice() {
        if (emergencyStopActive) {
            status = "Emergency Stop is active. Reset it in Workspace → Safety & Audit Controls first."
            return
        }
        if (busy || session == null || liveVoice || liveJob?.isCompleted == false) return
        speechInput?.close()
        speechInput = null
        speechActive = false
        speechOutput?.close()
        speechOutput = null
        speechOutputReady = false
        speechOutputInitializing = false
        if(liveBackgroundEnabled) {
            try { LiveVoiceService.start(context) } catch(e:Exception) { status = "Cannot start background microphone: "+e.message; return }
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
        voiceController.beginSession(
            onCancelCapture = {
                speechInput?.cancel()
                liveBargeInput?.cancel()
                liveListenResult?.cancel()
            },
            onStopPlayback = { speechOutput?.stop() },
            onCancelInference = {
                liveTurnJob?.cancel()
                liveJob?.cancel()
            },
            onCloseAudioRoute = {
                liveAudioRoute?.close()
                liveAudioRoute = null
            },
            onStopForegroundService = { LiveVoiceService.stop(context) },
        )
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
                kotlinx.coroutines.withTimeout(120_000) {
                    while (!speechOutputReady) kotlinx.coroutines.delay(100)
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
                                val baseSpokenPrompt = VoiceInteractionPolicy.prompt(heard, dictationLanguage)
                                val recentContext = priorTurns.takeLast(3).joinToString("\n") { (u, a) ->
                                    "User: ${u.take(180)}\nAssistant: ${a.take(220)}"
                                }
                                val spokenPrompt = if (recentContext.isNotBlank()) {
                                    "Recent conversation:\n$recentContext\n\n$baseSpokenPrompt"
                                } else {
                                    baseSpokenPrompt
                                }
                                val toolAnswer = if (liveToolsAllowed) VoiceTools.execute(context, heard) else null
                                if (toolAnswer != null) commitmentsVersion += 1
                                val stream = if (toolAnswer != null) kotlinx.coroutines.flow.flowOf(toolAnswer) else checkNotNull(session).stream(spokenPrompt).flowOn(Dispatchers.Default)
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
                    } finally { busy = false }
                    liveMetrics = "First text: ${firstText ?: 0} ms · Speech queued: ${firstSpeech ?: 0} ms · Turn: ${android.os.SystemClock.elapsedRealtime() - turnStarted} ms"
                    kotlinx.coroutines.delay(150)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { status = error.message ?: "Voice conversation failed." }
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
        else status = "Microphone permission is required for live voice."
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
        if (!ModelCatalog.isChatModelFile(file.name)) {
            status = "This is a task-specific Gallery model. Open its matching task to use it."
            return
        }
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
                // Release prior session and competing voice/verification caches BEFORE assessing memory & loading.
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
        val savedFile = savedName?.let { name -> models.firstOrNull { it.name == name && ModelCatalog.isChatModelFile(name) }?.file }
            ?: if (savedName == null && inferenceBudget.allowHeavyInference) {
                ModelCatalog.chatModels.filter { DeviceQualificationPolicy.isModelCompatible(it, deviceSnapshot) }
                    .sortedBy { it.minimumMemoryGb }
                    .firstNotNullOfOrNull { entry -> models.firstOrNull { ModelProvisioningManager.isVerifiedInstall(entry, it) }?.file }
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
                    val newFile: File = withContext(Dispatchers.IO) {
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
                            destination
                        } catch (error: Throwable) {
                            destination.delete()
                            throw error
                        }
                    }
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

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                status = "Preparing a local WAV audio clip…"
                try {
                    val pcmFile = withContext(Dispatchers.IO) { GalleryAudioUtils.copyWavToPcm(context, uri) }
                    audioFile?.let { old -> withContext(Dispatchers.IO) { old.delete() } }
                    audioFile = pcmFile
                    status = "Audio attached. It will be sent only to a compatible local audio model."
                } catch (error: Exception) {
                    status = error.message ?: "Could not prepare this WAV audio clip."
                } finally {
                    busy = false
                }
            }
        }
    }


    fun archiveCurrentTurn() {
        if (activePrompt.isNotBlank()) {
            val nextTurns = (priorTurns + (activePrompt to response)).takeLast(20)
            val newIndex = nextTurns.lastIndex
            val shiftedMeta = if (priorTurns.size >= 20) {
                priorTurnMeta.entries
                    .filter { it.key > 0 }
                    .associate { (k, v) -> (k - 1) to v }
            } else {
                priorTurnMeta
            }
            priorTurns = nextTurns
            priorTurnMeta = shiftedMeta + (newIndex to com.zalmoxis.app.ui.ChatTurnMeta(
                citationsLabel = activeCitationsLabel,
                actionPreviewRequest = activeActionPreview,
            ))
        }
        activeCitationsLabel = null
        activeActionPreview = null
    }

    fun startFreshSession() {
        activeInferenceJob?.cancel()
        activeInferenceJob = null
        busy = false
        speechOutput?.stop()
        activePrompt = ""
        response = ""
        metrics = ""
        priorTurns = emptyList()
        priorTurnMeta = emptyMap()
        activeCitationsLabel = null
        activeActionPreview = null
        val pendingImg = imageFile
        imageFile = null
        if (pendingImg != null) {
            scope.launch { withContext(Dispatchers.IO) { pendingImg.delete() } }
        }
        selectedTab = HomeTab.CHAT
    }

    fun submitChatPrompt() {
        if (busy) return
        val selectedImage = imageFile
        val selectedAudio = audioFile
        val selectedHasAttachment = selectedImage != null || selectedAudio != null
        val submitted = prompt.trim().ifEmpty {
            if (selectedHasAttachment) "Describe the attached media." else ""
        }
        if (submitted.isEmpty()) return

        if (emergencyStopActive) {
            status = "Emergency Stop is active. Reset it in Workspace → Safety & Audit Controls before executing requests."
            return
        }

        if (isWebSearchCapabilityQuestion(submitted)) {
            archiveCurrentTurn()
            activePrompt = submitted
            prompt = ""
            response = "Yes. I can search public web sources and inspect public HTTPS pages. Ask me, for example, ‘Search the web for the latest Android on-device models’ or paste a public link and say ‘Look at this page’. Results are treated as unverified evidence and include source links."
            metrics = "Web research capability · 0 tokens"
            status = "Public web research is available for explicit requests."
            busy = false
            return
        }

        val researchRequest = if (!selectedHasAttachment) ReachPolicy.topic(context, submitted) else null
        if (researchRequest != null && !ReachChannels.explicitRepositoryRequest(submitted) && !hasResearchSaveDirective(submitted)) {
            archiveCurrentTurn()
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
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    response = e.message ?: "Web research unavailable."
                    status = "Research failed."
                } finally {
                    busy = false
                    activeInferenceJob = null
                }
            }
            return
        }
        if (researchRequest != null) {
            researchTopic = researchRequest
            researchSaveRequested = hasResearchSaveDirective(submitted)
            researchGithubOnly = ReachChannels.explicitRepositoryRequest(submitted)
            prompt = ""
            selectedTab = HomeTab.RESEARCH
            return
        }

        // 1. Tier 1 Instant Skills Check (D.U.M.-E)
        val instant = if (!selectedHasAttachment) com.zalmoxis.app.execution.InstantSkills.tryExecute(submitted) else null
        if (instant != null) {
            com.zalmoxis.app.air.AirTelemetryStore.recordDeterministicHit(instant.skillName, instant.executionTimeMs)
            archiveCurrentTurn()
            activePrompt = submitted
            prompt = ""
            imageFile = null
            response = instant.resultText
            metrics = "Instant Skill: ${instant.skillName} · Execution: ${instant.executionTimeMs} ms · 0 tokens"
            status = "Executed deterministically via Tier 1 Instant Skill."
            busy = false
            return
        }

        // 2. Tier 2 Deterministic Workflows (zero LLM, audited)
        val workflowIntent = if (!selectedHasAttachment) {
            com.zalmoxis.app.execution.DeterministicWorkflowCatalog.matchIntent(submitted)
        } else null
        if (workflowIntent != null) {
            archiveCurrentTurn()
            activePrompt = submitted
            prompt = ""
            imageFile = null
            busy = true
            activeInferenceJob = scope.launch {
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
                            if (commitments.isNotEmpty()) {
                                activeCitationsLabel = "Today · ${commitments.size} commitment${if (commitments.size == 1) "" else "s"}"
                            }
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
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    status = error.message ?: "Deterministic workflow failed."
                } finally {
                    activeInferenceJob = null
                    busy = false
                }
            }
            return
        }

        // 2a. Phase 2.5 Scoped Delegation Workflows ("summarize folder", "organize notes")
        val submittedLower = submitted.trim().lowercase(Locale.US)
        if (selectedImage == null && (submittedLower.startsWith("brain dump:") || submittedLower.startsWith("tasks:") || submittedLower.startsWith("todo:"))) {
            val proposals = CommitmentEngine.parseBrainDump(submitted)
            if (proposals.isNotEmpty()) {
                archiveCurrentTurn()
                activePrompt = submitted
                prompt = ""
                busy = true
                activeInferenceJob = scope.launch {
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
                    } catch (error: kotlinx.coroutines.CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        status = error.message ?: "Could not save brain-dump tasks."
                    } finally {
                        activeInferenceJob = null
                        busy = false
                    }
                }
                return
            }
        }
        if (selectedImage == null && (submittedLower == "plan my day" || submittedLower == "focus schedule")) {
            archiveCurrentTurn()
            activePrompt = submitted
            prompt = ""
            busy = true
            activeInferenceJob = scope.launch {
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
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    status = error.message ?: "Could not generate the focus schedule."
                } finally {
                    activeInferenceJob = null
                    busy = false
                }
            }
            return
        }
        if (selectedImage == null && (submittedLower.startsWith("meeting note:") || submittedLower.startsWith("transcript:"))) {
            val rawTranscript = submitted.substringAfter(":").trim()
            if (rawTranscript.isNotBlank()) {
                archiveCurrentTurn()
                activePrompt = submitted
                prompt = ""
                busy = true
                activeInferenceJob = scope.launch {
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
                    } catch (error: kotlinx.coroutines.CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        status = error.message ?: "Could not parse the meeting transcript."
                    } finally {
                        activeInferenceJob = null
                        busy = false
                    }
                }
                return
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
                archiveCurrentTurn()
                activePrompt = submitted
                prompt = ""
                response = "$resultText\n[Verified outcome sha ${outcome.verificationSha256.take(12)}]"
                metrics = "Scoped Grant ${check.grantId} · 0 tokens"
                status = "Executed under active scoped delegation grant."
            }
            return
        }

        // 2b. Native Device Skills Routing & Scoped Personas
        val activePersona = when (activePersonaName) {
            com.zalmoxis.app.skills.SkillPersona.KAREN.name -> com.zalmoxis.app.skills.SkillPersona.KAREN
            com.zalmoxis.app.skills.SkillPersona.DUME.name -> com.zalmoxis.app.skills.SkillPersona.DUME
            else -> com.zalmoxis.app.skills.SkillPersona.FRIDAY
        }
        val skillProposal = if (!selectedHasAttachment) {
            com.zalmoxis.app.skills.NativeDeviceSkillsBridge.parseSkillIntent(submitted, activePersona)
        } else null
        if (skillProposal != null) {
            if (!com.zalmoxis.app.skills.NativeDeviceSkillsBridge.isPersonaAllowed(activePersona, skillProposal.requiredCapability)) {
                status = "Blocked by active persona '${activePersona.name}': capability '${skillProposal.requiredCapability}' is not allowed."
                return
            }
            archiveCurrentTurn()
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
                activeActionPreview = skillProposal.previewRequest
                response = "Prepared ${skillProposal.title}. Review and confirm in the approval dialog."
                metrics = "Native Skill (${activePersona.name}) · awaiting approval"
                status = "Review required before executing '${skillProposal.title}'."
            }
            return
        }

        // 3. Offline Commitment Capture (works without any model loaded)
        val capturedCommitment = if (!selectedHasAttachment) CommitmentEngine.parseFromChat(submitted) else null
        if (capturedCommitment != null) {
            archiveCurrentTurn()
            activePrompt = submitted
            prompt = ""
            imageFile = null
            busy = true
            activeInferenceJob = scope.launch {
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
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    status = error.message ?: "Could not save commitment."
                } finally {
                    activeInferenceJob = null
                    busy = false
                }
            }
            return
        }

        if (emergencyStopActive) {
            status = "Emergency Stop is active. Reset it in Workspace → Safety & Audit Controls before running model inference."
            return
        }

        if (session == null) {
            val cloudSettings = com.zalmoxis.app.cloud.CloudProviderSettingsStore.load(context)
            busy = true
            status = "Checking local model availability…"
            activeInferenceJob = scope.launch {
                try {
                    val confirmedFacts = if (!selectedHasAttachment) {
                        withContext(Dispatchers.IO) {
                            memoryCore.listFacts(
                                MemoryScopePolicy.PERSONAL_USER,
                                MemoryScopePolicy.PERSONAL_CLIENT,
                            )
                        }
                    } else emptyList()
                    val preModel = com.zalmoxis.app.runtime.UnifiedInferenceOrchestrator.tryResolveBeforeModel(
                        query = submitted,
                        confirmedFacts = confirmedFacts,
                        memoryCore = memoryCore,
                        hasImage = selectedHasAttachment,
                    )
                    if (preModel != null) {
                        archiveCurrentTurn()
                        activePrompt = submitted
                        prompt = ""
                        imageFile = null
                        audioFile = null
                        response = preModel.responseText
                        metrics = preModel.metricsLabel
                        if (confirmedFacts.isNotEmpty() && preModel.metricsLabel.contains("Memory", ignoreCase = true)) {
                            activeCitationsLabel = "Memory · ${confirmedFacts.size} fact${if (confirmedFacts.size == 1) "" else "s"}"
                        }
                        status = preModel.statusLabel
                        return@launch
                    }
                    if (!cloudSettings.enabled) {
                        status = "No local model is loaded. Choose or import one in Models, or enable an opt-in Cloud Provider in Workspace → Safety & Audit Controls."
                        return@launch
                    }
                    archiveCurrentTurn()
                    activePrompt = submitted
                    prompt = ""
                    imageFile = null
                    audioFile = null
                    response = ""
                    metrics = ""
                    val result = com.zalmoxis.app.runtime.UnifiedInferenceOrchestrator.executeCloudViaRouter(
                        context = context,
                        settings = cloudSettings,
                        systemPrompt = "You are Zalmoxis, a concise private assistant.",
                        userPrompt = submitted,
                    )
                    response = result.responseText
                    metrics = result.metricsLabel
                    status = result.statusLabel
                } catch (err: kotlinx.coroutines.CancellationException) {
                    throw err
                } catch (err: Exception) {
                    status = err.message ?: "Provider request blocked or failed."
                } finally {
                    withContext(Dispatchers.IO) {
                        selectedImage?.delete()
                        selectedAudio?.delete()
                    }
                    activeInferenceJob = null
                    busy = false
                }
            }
            return
        }

        val budgetSnapshot = inferenceBudget
        // 4. Unified Tiers 1–3 pre-SLM check + Prompt Injection Scanning (Pipelock) + Tier 4 Local SLM
        val scan = com.zalmoxis.app.security.PromptInjectionDefense.scanAndEncapsulate(submitted, "user_chat")
        busy = true
        status = "Thinking locally…"
        activeInferenceJob = scope.launch {
            var startedInference = false
            try {
                val confirmedFacts = if (!selectedHasAttachment) {
                    withContext(Dispatchers.IO) {
                        memoryCore.listFacts(
                            MemoryScopePolicy.PERSONAL_USER,
                            MemoryScopePolicy.PERSONAL_CLIENT,
                        )
                    }
                } else emptyList()
                val preModel = com.zalmoxis.app.runtime.UnifiedInferenceOrchestrator.tryResolveBeforeModel(
                    query = submitted,
                    confirmedFacts = confirmedFacts,
                    memoryCore = memoryCore,
                    hasImage = selectedHasAttachment,
                )
                if (preModel != null) {
                    archiveCurrentTurn()
                    activePrompt = submitted
                    prompt = ""
                    imageFile = null
                    audioFile = null
                    response = preModel.responseText
                    metrics = preModel.metricsLabel
                    if (confirmedFacts.isNotEmpty() && preModel.metricsLabel.contains("Memory", ignoreCase = true)) {
                        activeCitationsLabel = "Memory · ${confirmedFacts.size} fact${if (confirmedFacts.size == 1) "" else "s"}"
                    }
                    status = preModel.statusLabel
                    return@launch
                }

                if (!budgetSnapshot.allowHeavyInference) {
                    status = budgetSnapshot.warningReason
                        ?: "Device resource budget paused heavy inference. Instant Skills and Today remain active."
                    return@launch
                }

                archiveCurrentTurn()
                activePrompt = submitted
                prompt = ""
                imageFile = null
                response = ""
                metrics = ""
                startedInference = true
                val startedAt = System.nanoTime()
                var firstOutputMs: Long? = null
                var outputChunks = 0
                val memoryContext = memoryCore.buildInterferenceSafePromptContext(
                    MemoryScopePolicy.PERSONAL_USER,
                    MemoryScopePolicy.PERSONAL_CLIENT,
                    submitted,
                )
                val factLinesCount = memoryContext.lines().count { it.isNotBlank() }
                if (factLinesCount > 0) {
                    activeCitationsLabel = "Memory · $factLinesCount fact${if (factLinesCount == 1) "" else "s"}"
                }
                val contextualPrompt = if (memoryContext.isNotBlank()) {
                    "$memoryContext\n\nUser request:\n${scan.sanitizedText}"
                } else {
                    scan.sanitizedText
                }
                val activeSession = checkNotNull(session) { "Load a local model first." }
                val selectedModelSupportsNativeTools = ModelCatalog.chatModels.any {
                    it.fileName == modelName && "tools" in it.modalities
                }
                val inferenceStream = if (!selectedModelSupportsNativeTools && (!selectedHasAttachment || selectedAudio != null)) {
                    ModelAgnosticToolRouter.stream(
                        runtime = activeSession,
                        tools = ZalmoxisModelTools(context),
                        prompt = contextualPrompt,
                        userRequest = submitted,
                        imageFile = selectedImage,
                        audioFile = selectedAudio,
                    )
                } else if (selectedAudio != null) {
                    activeSession.stream(
                        prompt = contextualPrompt,
                        imageFile = selectedImage,
                        audioFile = selectedAudio,
                    )
                } else {
                    com.zalmoxis.app.runtime.UnifiedInferenceOrchestrator
                        .streamLocalModel(activeSession, contextualPrompt, selectedImage)
                }
                inferenceStream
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
                                val authorized = ReachPolicy.topic(context, submitted)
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
                        val previewReq = com.zalmoxis.app.security.ActionPreviewRequest(
                            actionType = actionType,
                            title = "Model proposed: ${proposal.toolName}",
                            destination = proposal.parameters["to"] ?: proposal.parameters["when"] ?: "Local Today",
                            payloadSummary = proposal.parameters.entries.joinToString(", ") { "${it.key}=${it.value}" },
                            scopeDescription = "${toolDef.tier.name} · ${proposal.toolName}",
                            expectedEffect = toolDef.description,
                            undoOrCompensatingAction = "Cancel or delete from Today / drafts",
                        )
                        pendingToolApproval = previewReq
                        activeActionPreview = previewReq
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
                status = "Inference cancelled."
                throw error
            } catch (error: Exception) {
                status = error.message ?: "Inference failed."
            } finally {
                if (startedInference) {
                    withContext(Dispatchers.IO) {
                        selectedImage?.delete()
                        selectedAudio?.delete()
                    }
                }
                activeInferenceJob = null
                busy = false
            }
        }
    }

    // The old shell remains below as a compatibility fallback while the new agent workspace
    // becomes the only rendered application surface. Keeping the state owner here preserves
    // inference, voice, attachment cleanup, approval, and share-intent behaviour.
    if (selectedTab == HomeTab.CHAT) {
    MuseInspiredShell(
        priorTurns = priorTurns,
        priorTurnMeta = priorTurnMeta,
        activePrompt = activePrompt,
        response = response,
        activeCitationsLabel = activeCitationsLabel,
        activeActionPreview = activeActionPreview,
        busy = busy,
        openCommitmentsCount = openCommitmentsCount,
        speechOutputReady = speechOutputReady,
        speechOutputInitializing = speechOutputInitializing,
        prompt = prompt,
        onPromptChange = { prompt = it },
        onSend = { submitChatPrompt() },
        onStop = {
            val runningJob = activeInferenceJob
            if (runningJob != null) {
                // Keep the job reference and busy state until its finally block runs. Clearing
                // them here allows a second request to race the cancelled coroutine, whose
                // cleanup could then clear the new request's state.
                runningJob.cancel()
                status = "Inference cancelled."
            } else {
                busy = false
                status = "Inference cancelled."
            }
        },
        onVoice = {
            if (emergencyStopActive) {
                status = "Emergency Stop is active. Reset Safety & Audit Controls first."
            } else {
                selectedTab = HomeTab.VOICE
            }
        },
        hasAttachment = imageFile != null || audioFile != null,
        activeModelLabel = modelName?.substringBeforeLast('.') ?: "No model",
        activePersonaLabel = activePersonaName,
        onAttach = { showAttachSheet = true },
        onOpenModelPersonaSheet = { showModelPersonaSheet = true },
        onNewSession = { startFreshSession() },
        onSpeakResponse = {
            val output = speechOutput
            if (output == null || !speechOutputReady) {
                output?.close()
                speechOutputReady = false
                speechOutputInitializing = true
                speechOutput = OfflineSpeechOutput(
                    context,
                    locale = dictationLanguage.takeUnless { it == "system" }?.let(Locale::forLanguageTag) ?: Locale.getDefault(),
                    preferKokoro = preferKokoro,
                    kokoroVoiceId = kokoroVoiceId,
                    mode = voiceMode,
                    preferredPack = preferredPack,
                ) { ready, message ->
                    val shouldStartPlayback = ready && speechOutputInitializing
                    speechOutputReady = ready
                    speechOutputInitializing = false
                    status = message
                    if (shouldStartPlayback) speechOutput?.speak(response)
                }
                status = "Preparing installed offline speech voices…"
            } else {
                output.speak(response)
                status = "Speaking with an installed offline voice."
            }
        },
        onStopSpeech = {
            speechOutput?.stop()
            status = "Speech stopped."
        },
        onOpenActionPreview = { request ->
            pendingToolApproval = request
            activeActionPreview = request
        },
        onOpenKnowledge = { selectedTab = HomeTab.KNOWLEDGE },
        onOpenModels = { selectedTab = HomeTab.DOWNLOADS },
        onOpenResearch = { selectedTab = HomeTab.RESEARCH },
        onOpenConnections = { selectedTab = HomeTab.AGENT_BRIDGE },
        onOpenSettings = { selectedTab = HomeTab.SETTINGS },
        onOpenWorkspace = { selectedTab = HomeTab.WORKSPACE },
        onOpenToday = { selectedTab = HomeTab.TODAY },
        status = status,
    )
    }

    // Kept temporarily for rollback during staged validation; the Muse-inspired shell above
    // is the active surface. All stateful dialogs below remain active for attachments,
    // approvals, share-in, device actions, and exit handling.
    val renderLegacyShell = selectedTab != HomeTab.CHAT
    if (renderLegacyShell) {
    val drawerNavItems = listOf(
        HomeTab.CHAT to "Chat",
        HomeTab.TODAY to if (openCommitmentsCount > 0) "Today ($openCommitmentsCount)" else "Today",
        HomeTab.KNOWLEDGE to "Knowledge",
        HomeTab.DOWNLOADS to "Models",
        HomeTab.WORKSPACE to "Workspace",
    )

    androidx.compose.material3.ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            androidx.compose.material3.ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ZalmoxisMark(Modifier.size(24.dp))
                    Text("Zalmoxis", style = MaterialTheme.typography.titleLarge)
                }
                androidx.compose.material3.HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                drawerNavItems.forEach { (tab, label) ->
                    val isSelected = selectedTab == tab ||
                        (tab == HomeTab.WORKSPACE && (selectedTab == HomeTab.RESEARCH || selectedTab == HomeTab.AGENT_BRIDGE))
                    androidx.compose.material3.NavigationDrawerItem(
                        label = { Text(label) },
                        selected = isSelected,
                        onClick = {
                            selectedTab = tab
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                androidx.compose.material3.HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                androidx.compose.material3.NavigationDrawerItem(
                    label = { Text("Settings & Diagnostics") },
                    selected = selectedTab == HomeTab.SETTINGS,
                    onClick = {
                        selectedTab = HomeTab.SETTINGS
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(12.dp))
            }
        },
    ) {
        androidx.compose.material3.Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) },
            topBar = {
                com.zalmoxis.app.ui.ZalmoxisTopBar(
                    activeModelLabel = modelName?.substringBeforeLast('.') ?: "No model",
                    activePersonaLabel = activePersonaName,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenModelPersonaSheet = { showModelPersonaSheet = true },
                    onNewSession = { startFreshSession() },
                )
            },
            bottomBar = {
                if (selectedTab == HomeTab.CHAT) {
                    com.zalmoxis.app.ui.FloatingPromptComposer(
                        prompt = prompt,
                        onPromptChange = { prompt = it },
                        hasAttachedImage = imageFile != null,
                        onRemoveImage = {
                            val pending = imageFile
                            imageFile = null
                    audioFile = null
                            scope.launch { withContext(Dispatchers.IO) { pending?.delete() } }
                        },
                        busy = busy,
                        speechActive = speechActive,
                        onOpenAttachSheet = { showAttachSheet = true },
                        onVoiceAction = {
                            if (emergencyStopActive) {
                                status = "Emergency Stop is active. Reset Safety & Audit Controls first."
                            } else if (speechActive) {
                                speechInput?.cancel()
                                speechInput = null
                                speechActive = false
                                status = "Dictation stopped."
                            } else {
                                selectedTab = HomeTab.VOICE
                            }
                        },
                        onSend = { submitChatPrompt() },
                        onCancelInference = {
                            val runningJob = activeInferenceJob
                            if (runningJob != null) {
                                runningJob.cancel()
                            } else {
                                busy = false
                            }
                            status = "Inference cancelled."
                        },
                    )
                }
            },
        ) { innerPadding ->
            if (selectedTab == HomeTab.CHAT) {
                com.zalmoxis.app.ui.ChatCanvas(
                    priorTurns = priorTurns,
                    priorTurnMeta = priorTurnMeta,
                    activePrompt = activePrompt,
                    response = response,
                    activeCitationsLabel = activeCitationsLabel,
                    activeActionPreview = activeActionPreview,
                    busy = busy,
                    openCommitmentsCount = openCommitmentsCount,
                    speechOutputReady = speechOutputReady,
                    speechOutputInitializing = speechOutputInitializing,
                    onToday = { selectedTab = HomeTab.TODAY },
                    onKnowledge = { selectedTab = HomeTab.KNOWLEDGE },
                    onModels = { selectedTab = HomeTab.DOWNLOADS },
                    onVoice = { selectedTab = HomeTab.VOICE },
                    onSpeakResponse = {
                        val output = speechOutput
                        if (output == null || !speechOutputReady) {
                            output?.close()
                            speechOutputReady = false
                            speechOutputInitializing = true
                            speechOutput = OfflineSpeechOutput(
                                context,
                                locale = dictationLanguage.takeUnless { it == "system" }?.let(Locale::forLanguageTag) ?: Locale.getDefault(),
                                preferKokoro = preferKokoro,
                                kokoroVoiceId = kokoroVoiceId,
                                mode = voiceMode,
                                preferredPack = preferredPack,
                            ) { ready, message ->
                                val shouldStartPlayback = ready && speechOutputInitializing
                                speechOutputReady = ready
                                speechOutputInitializing = false
                                status = message
                                if (shouldStartPlayback) speechOutput?.speak(response)
                            }
                            status = "Preparing installed offline speech voices…"
                        } else {
                            output.speak(response)
                            status = "Speaking with an installed offline voice."
                        }
                    },
                    onStopSpeech = {
                        speechOutput?.stop()
                        status = "Speech stopped."
                    },
                    onOpenActionPreview = { req -> pendingToolApproval = req },
                    modifier = Modifier.padding(innerPadding),
                )
            } else {
                val activeScroll = when (selectedTab) {
                    HomeTab.TODAY -> todayScrollState
                    HomeTab.KNOWLEDGE -> knowledgeScrollState
                    HomeTab.DOWNLOADS -> downloadsScrollState
                    else -> settingsScrollState
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(activeScroll)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (availableAppUpdate != null && selectedTab != HomeTab.SETTINGS) {
                        TextButton(
                            onClick = { selectedTab = HomeTab.SETTINGS },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "New signed Zalmoxis build available — review update",
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    when (selectedTab) {
                        HomeTab.CHAT -> Unit
                        HomeTab.TODAY -> {
                            com.zalmoxis.app.ui.TodayScreen(
                                refreshSignal = commitmentsVersion,
                                onStatus = { status = it; commitmentsVersion += 1 },
                                onOpenKnowledge = { selectedTab = HomeTab.KNOWLEDGE },
                            )
                            if (modelName == null) {
                                val recommendedEntry = inferenceBudget.recommendedCatalogEntryId?.let { ModelCatalog.find(it) }
                                if (recommendedEntry != null) {
                                    val installedModel = models.firstOrNull {
                                        ModelProvisioningManager.isVerifiedInstall(recommendedEntry, it)
                                    }
                                    TextButton(
                                        enabled = !busy && inferenceBudget.allowHeavyInference,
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
                                        Text(
                                            if (installedModel == null) "Set up optional local chat (" + formatBytes(recommendedEntry.sizeBytes) + ")"
                                            else "Activate recommended local model"
                                        )
                                    }
                                }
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
                            androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                androidx.compose.material3.Switch(checked = liveBargeEnabled, onCheckedChange = { liveBargeEnabled = it }, enabled = !liveVoice)
                                Text("Automatic voice interruption", style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                androidx.compose.material3.Switch(checked = liveBackgroundEnabled, onCheckedChange = { liveBackgroundEnabled = it }, enabled = !liveVoice)
                                Text("Continue with screen locked (visible microphone notification)", style = MaterialTheme.typography.bodyMedium)
                            }
                            VoiceExperienceSettings(
                                enabled = !liveVoice && !busy,
                                mode = voiceMode,
                                onMode = { voiceMode = it; speechPreferences.edit().putString("voice_mode", it.name).apply() },
                                locale = dictationLanguage.takeUnless { it == "system" }?.let(Locale::forLanguageTag) ?: Locale.getDefault(),
                                preferred = preferredPack,
                                onPreferred = { preferredPack = it; speechPreferences.edit().putString("voice_pack", it).apply() },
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
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    androidx.compose.material3.Switch(checked = liveToolsAllowed, onCheckedChange = { liveToolsAllowed = it })
                                    Text("Allow explicit spoken research and memory commands", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            if (liveVoice) {
                                Text("Voice session · $livePhase", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { stopLiveVoice() }) { Text("End conversation") }
                                    TextButton(onClick = {
                                        liveMuted = !liveMuted
                                        if (liveMuted) {
                                            speechInput?.close(); liveListenResult?.complete(""); liveBargeInput?.close()
                                            liveInterrupted = true; speechOutput?.stop(); liveTurnJob?.cancel()
                                            livePhase = "Microphone muted"
                                        } else livePhase = "Listening"
                                    }) { Text(if (liveMuted) "Unmute" else "Mute") }
                                    TextButton(onClick = { liveCaptions = !liveCaptions }) { Text(if (liveCaptions) "Hide text" else "Show text") }
                                }
                                if (livePhase == "Speaking") {
                                    Button(onClick = { liveInterrupted = true; speechOutput?.stop(); liveTurnJob?.cancel(); livePhase = "Listening to interruption" }) {
                                        Text("Interrupt speech")
                                    }
                                }
                            }
                            if (liveMetrics.isNotBlank()) Text(liveMetrics, style = MaterialTheme.typography.bodySmall)
                            if (liveCaptions && liveTranscript.isNotBlank()) {
                                Text("You: $liveTranscript", style = MaterialTheme.typography.bodyMedium)
                                Text(response, style = MaterialTheme.typography.bodyLarge)
                            }
                            if (prompt.isNotBlank()) {
                                Text("Transcript", style = MaterialTheme.typography.titleMedium)
                                Text(prompt, style = MaterialTheme.typography.bodyLarge)
                                Button(onClick = { selectedTab = HomeTab.CHAT }) { Text("Use in chat") }
                            }
                        }

                        HomeTab.KNOWLEDGE -> {
                            if (galleryWorkbenchOpen) {
                                TextButton(onClick = { galleryWorkbenchOpen = false }) {
                                    Text("← Back to Knowledge")
                                }
                                GalleryTaskWorkbench(
                                    models = models,
                                    activeModelName = modelName,
                                    localRuntime = session,
                                    onOpenModels = {
                                        galleryWorkbenchOpen = false
                                        selectedTab = HomeTab.DOWNLOADS
                                    },
                                    onStatus = { status = it },
                                )
                            } else {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { galleryWorkbenchOpen = true },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("On-device Gallery tasks") }
                                KnowledgeWorkspace(
                                    busy = busy,
                                    onBusyChange = { busy = it },
                                    onStatus = { status = it },
                                    onCommitmentsUpdated = { commitmentsVersion += 1 },
                                )
                            }
                        }

                        HomeTab.DOWNLOADS -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            ) {
                                Text("Models", style = MaterialTheme.typography.headlineMedium)
                                TextButton(onClick = { showDeviceDiagnosticsSheet = true }) {
                                    Text("Device specs")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Button(
                                    onClick = { modelPicker.launch(arrayOf("*/*")) },
                                    enabled = !busy,
                                ) { Text("Import model") }
                                modelName?.let {
                                    Text("Active: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            if (models.isNotEmpty()) {
                                Text("On this device", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                                androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                models.forEach { model ->
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(model.name, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "${formatBytes(model.sizeBytes)} · " +
                                                        if (model.provenanceValid) "Verified local digest" else "Needs reimport",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (model.provenanceValid)
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    else MaterialTheme.colorScheme.error,
                                                )
                                            }
                                            if (model.name == modelName) {
                                                Text("ACTIVE", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        if (expandedModel == model.name) {
                                            Text(
                                                "SHA-256 ${model.sha256.take(16)}…\n" +
                                                    "${model.sourceDescription} · Imported ${formatTimestamp(model.importedAtEpochMs)}\n" +
                                                    "License: ${model.licenseStatus}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { loadModel(model.file) },
                                                enabled = !busy && model.name != modelName && model.provenanceValid,
                                            ) { Text(if (model.name == modelName) "Loaded" else "Load") }
                                            TextButton(onClick = {
                                                expandedModel = if (expandedModel == model.name) null else model.name
                                            }) { Text(if (expandedModel == model.name) "Hide details" else "Details") }
                                            TextButton(
                                                onClick = { pendingDeleteModel = model },
                                                enabled = !busy,
                                            ) { Text("Delete") }
                                        }
                                    }
                                    androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }

                            val provisioningStatus = remember(models) {
                                ModelProvisioningManager.inspectStatus(models)
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "Required Models Bundle (${provisioningStatus.installedIds.size}/${provisioningStatus.requiredEntries.size} installed)",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Button(
                                    enabled = !provisioningStatus.allRequiredInstalled,
                                    onClick = {
                                        val res = ModelProvisioningManager.installRequiredModels(
                                            context = context,
                                            deviceSnapshot = deviceSnapshot,
                                            includeIncompatible = false,
                                        )
                                        status = when {
                                            res.startedIds.isNotEmpty() ->
                                                "Downloading & installing required models: ${res.startedIds.joinToString(", ")}"
                                            res.skippedIncompatibleIds.isNotEmpty() ->
                                                "Skipped ${res.skippedIncompatibleIds.joinToString(", ")} (device RAM below recommended minimum)."
                                            else -> "All compatible required models are already installed."
                                        }
                                    },
                                ) {
                                    Text(
                                        if (provisioningStatus.allRequiredInstalled) "All Required Models Installed"
                                        else "Download Required Models",
                                    )
                                }
                            }
                            androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            Text("Catalog", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                            Text(
                                "Downloads contact Hugging Face. Inference stays on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            ModelCatalog.entries.forEach { entry ->
                                CatalogDownloadCard(
                                    entry = entry,
                                    installed = models.any { ModelProvisioningManager.isVerifiedInstall(entry, it) },
                                    recommended = entry.id == inferenceBudget.recommendedCatalogEntryId,
                                    compatible = DeviceQualificationPolicy.isModelCompatible(entry, deviceSnapshot),
                                    onInstalled = {
                                        scope.launch {
                                            models = withContext(Dispatchers.IO) { LocalModelCatalog.list(context) }
                                            status = "${entry.displayName} downloaded and verified. Choose Load when ready."
                                        }
                                    },
                                )
                            }
                        }

                        HomeTab.WORKSPACE -> {
                            var showDashboard by rememberSaveable { mutableStateOf(false) }
                            if (showDashboard) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TextButton(onClick = { showDashboard = false }) {
                                        Text("← Back to Workspace")
                                    }
                                    com.zalmoxis.app.ui.TaskDashboardScreen(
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
                                }
                            } else {
                                val offlineReport = OfflineContractEvaluator.evaluate(
                                    networkConnected = OfflineContractInspector.isNetworkConnected(context),
                                    modelLoaded = session != null,
                                    loadedModelName = modelName,
                                    speechRecognitionAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                        runCatching { android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false),
                                    offlineTtsReady = speechOutputReady,
                                )
                                V2Workspace(
                                    onToday = { selectedTab = HomeTab.TODAY },
                                    onKnowledge = { selectedTab = HomeTab.KNOWLEDGE },
                                    onModels = { selectedTab = HomeTab.DOWNLOADS },
                                    onResearch = { selectedTab = HomeTab.RESEARCH },
                                    onAgentBridge = { selectedTab = HomeTab.AGENT_BRIDGE },
                                    onTaskDashboard = { showDashboard = true },
                                    onSettings = { selectedTab = HomeTab.SETTINGS },
                                    onStarterWorkflow = { cmd ->
                                        prompt = cmd
                                        selectedTab = HomeTab.CHAT
                                        status = "Starter workflow loaded. Tap Send to run locally."
                                    },
                                    offlineReport = offlineReport,
                                )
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
                            Text("Settings", style = MaterialTheme.typography.headlineMedium)
                            androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            AppUpdateSettings()
                            com.zalmoxis.app.proactive.BackgroundAssistanceSettings()
                            androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Text("Diagnostics", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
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
                                    "Runs a fixed prompt after one unreported warm-up. Reports latency and stream events.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    "Load a local model to run warm-up and latency benchmarks.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            Text(
                                "Models are stored in Zalmoxis private storage. Prompts, inference, and benchmark reports stay local.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    }

    if (showModelPersonaSheet) {
        val offlineReport = OfflineContractEvaluator.evaluate(
            networkConnected = OfflineContractInspector.isNetworkConnected(context),
            modelLoaded = session != null,
            loadedModelName = modelName,
            speechRecognitionAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                runCatching { android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false),
            offlineTtsReady = speechOutputReady,
        )
        com.zalmoxis.app.ui.ModelPersonaBottomSheet(
            models = models,
            activeModelName = modelName,
            activePersonaName = activePersonaName,
            customPersonas = customPersonaRegistry.list(),
            offlineReport = offlineReport,
            dictationLanguageLabel = dictationLanguageLabel,
            dictationOptions = dictationOptions,
            onSelectModel = { model -> loadModel(model.file) },
            onManageModels = { selectedTab = HomeTab.DOWNLOADS },
            onSelectPersona = { chosen ->
                activePersonaName = chosen
                securityPrefs.edit().putString("active_persona", chosen).apply()
                status = "Persona switched to $chosen."
            },
            onSelectDictationLanguage = { tag, label ->
                dictationLanguage = tag
                speechPreferences.edit().putString("dictation_language", tag).apply()
                status = "Dictation language set to $label."
            },
            onDismiss = { showModelPersonaSheet = false },
        )
    }

    if (showAttachSheet) {
        com.zalmoxis.app.ui.AttachIngestBottomSheet(
            modelLoaded = modelName != null && !busy,
            canCompact = priorTurns.isNotEmpty(),
            onAttachImage = { imagePicker.launch(arrayOf("image/*")) },
            onIngestKnowledge = { selectedTab = HomeTab.KNOWLEDGE },
            onCompactThread = {
                val compacted = com.zalmoxis.app.expansion.ThreadCompactor.compactForNewThread(priorTurns)
                priorTurns = emptyList()
                priorTurnMeta = emptyMap()
                activePrompt = ""
                response = ""
                activeCitationsLabel = null
                activeActionPreview = null
                prompt = compacted
                status = "Compacted thread into fresh context (ProjectContextFirewall active)."
            },
            onDismiss = { showAttachSheet = false },
        )
    }

    if (showDeviceDiagnosticsSheet) {
        @Suppress("OPT_IN_USAGE")
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showDeviceDiagnosticsSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Device Qualification", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${inferenceBudget.ramTier.label} (${"%.1f".format(deviceSnapshot.totalRamGb)} GB total · ${deviceSnapshot.availableRamMb} MB available)",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Thermal: ${deviceSnapshot.thermalTier.label} · Battery: ${deviceSnapshot.batteryPercent?.let { "$it%" } ?: "Unknown"}" +
                        (if (deviceSnapshot.isCharging) " (Charging)" else "") +
                        " · Max turn tokens: ${inferenceBudget.recommendedMaxTokens}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                inferenceBudget.warningReason?.let { warn ->
                    Text(warn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                lastInferenceRecord?.let { rec ->
                    Text(
                        "Last run (${rec.modelName}): first token ${rec.firstTokenMs ?: 0} ms · total ${rec.totalMs} ms · ${rec.outputChars} chars (${rec.thermalTier.label})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }


    pendingGalleryMobileAction?.let { action ->
        AlertDialog(
            onDismissRequest = { GalleryTaskEventStore.clearAction() },
            title = { Text("Review device action") },
            text = { Text(GalleryMobileActionExecutor.preview(action)) },
            confirmButton = {
                TextButton(onClick = {
                    if (GalleryMobileActionExecutor.needsCameraPermission(action) &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                    ) {
                        cameraPermissionRequest.launch(Manifest.permission.CAMERA)
                    } else {
                        runCatching { GalleryMobileActionExecutor.execute(context, action) }
                            .onSuccess { status = "Android action opened for your review." }
                            .onFailure { error -> status = error.message ?: "Could not perform the Android action." }
                        GalleryTaskEventStore.clearAction()
                    }
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { GalleryTaskEventStore.clearAction() }) { Text("Cancel") }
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

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(entry.displayName, style = MaterialTheme.typography.titleMedium)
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
    androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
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
