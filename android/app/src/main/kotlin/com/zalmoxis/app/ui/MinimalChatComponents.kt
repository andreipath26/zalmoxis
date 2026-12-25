package com.zalmoxis.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zalmoxis.app.LocalModel
import com.zalmoxis.app.OfflineContractReport
import com.zalmoxis.app.V2Welcome
import com.zalmoxis.app.expansion.CustomPersonaConfig
import com.zalmoxis.app.security.ActionPreviewRequest
import com.zalmoxis.app.skills.SkillPersona

internal data class ChatTurnMeta(
    val citationsLabel: String? = null,
    val actionPreviewRequest: ActionPreviewRequest? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ZalmoxisTopBar(
    activeModelLabel: String,
    activePersonaLabel: String,
    onOpenDrawer: () -> Unit,
    onOpenModelPersonaSheet: () -> Unit,
    onNewSession: () -> Unit,
) {
    CenterAlignedTopAppBar(
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = MaterialTheme.colorScheme.onBackground,
        ),
        navigationIcon = {
            IconButton(onClick = onOpenDrawer) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Open navigation menu",
                )
            }
        },
        title = {
            Surface(
                onClick = onOpenModelPersonaSheet,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = "$activeModelLabel · $activePersonaLabel",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        actions = {
            IconButton(onClick = onNewSession) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = "New session",
                )
            }
        },
    )
}

@Composable
internal fun ChatCanvas(
    priorTurns: List<Pair<String, String>>,
    priorTurnMeta: Map<Int, ChatTurnMeta>,
    activePrompt: String,
    response: String,
    activeCitationsLabel: String?,
    activeActionPreview: ActionPreviewRequest?,
    busy: Boolean,
    openCommitmentsCount: Int,
    speechOutputReady: Boolean,
    speechOutputInitializing: Boolean,
    onToday: () -> Unit,
    onKnowledge: () -> Unit,
    onModels: () -> Unit,
    onVoice: () -> Unit,
    onSpeakResponse: () -> Unit,
    onStopSpeech: () -> Unit,
    onOpenActionPreview: (ActionPreviewRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val isEmpty = priorTurns.isEmpty() && activePrompt.isBlank() && response.isBlank()

    LaunchedEffect(priorTurns.size, activePrompt, response.length, busy) {
        val lastIndex = listState.layoutInfo.totalItemsCount - 1
        if (lastIndex >= 0 && !isEmpty) {
            listState.animateScrollToItem(lastIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (isEmpty) {
            item(key = "welcome") {
                V2Welcome(
                    openCommitmentsCount = openCommitmentsCount,
                    onToday = onToday,
                    onKnowledge = onKnowledge,
                    onModels = onModels,
                    onVoice = onVoice,
                )
            }
        } else {
            itemsIndexed(priorTurns, key = { index, _ -> "turn-$index" }) { index, (question, answer) ->
                val meta = priorTurnMeta[index]
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    UserMessagePill(question)
                    if (answer.isNotBlank()) {
                        AssistantMessageCanvas(
                            text = answer,
                            citationsLabel = meta?.citationsLabel,
                            actionPreviewRequest = meta?.actionPreviewRequest,
                            onOpenActionPreview = onOpenActionPreview,
                        )
                    }
                }
            }
            if (activePrompt.isNotBlank() || response.isNotBlank() || busy) {
                item(key = "active-turn") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (activePrompt.isNotBlank()) {
                            UserMessagePill(activePrompt)
                        }
                        if (busy && response.isBlank()) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            )
                        }
                        if (response.isNotBlank()) {
                            AssistantMessageCanvas(
                                text = response,
                                citationsLabel = activeCitationsLabel,
                                actionPreviewRequest = activeActionPreview,
                                onOpenActionPreview = onOpenActionPreview,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = onSpeakResponse,
                                    enabled = !busy && !speechOutputInitializing,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        when {
                                            speechOutputInitializing -> "Preparing speech…"
                                            speechOutputReady -> "Speak"
                                            else -> "Read aloud"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (speechOutputReady) {
                                    TextButton(
                                        onClick = onStopSpeech,
                                        enabled = !busy,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            "Stop",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "bottom-spacer") {
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun UserMessagePill(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AssistantMessageCanvas(
    text: String,
    citationsLabel: String?,
    actionPreviewRequest: ActionPreviewRequest?,
    onOpenActionPreview: (ActionPreviewRequest) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (citationsLabel != null || actionPreviewRequest != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (citationsLabel != null) {
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                citationsLabel,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = Color.Transparent,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
                if (actionPreviewRequest != null) {
                    AssistChip(
                        onClick = { onOpenActionPreview(actionPreviewRequest) },
                        label = {
                            Text(
                                "Review action · ${actionPreviewRequest.title}",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = Color.Transparent,
                            labelColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun FloatingPromptComposer(
    prompt: String,
    onPromptChange: (String) -> Unit,
    hasAttachedImage: Boolean,
    onRemoveImage: () -> Unit,
    busy: Boolean,
    speechActive: Boolean,
    onOpenAttachSheet: () -> Unit,
    onVoiceAction: () -> Unit,
    onSend: () -> Unit,
    onCancelInference: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (hasAttachedImage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Image attached",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    IconButton(onClick = onRemoveImage, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove attached image",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onOpenAttachSheet,
                    enabled = !busy,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Attach or ingest",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                TextField(
                    value = prompt,
                    onValueChange = onPromptChange,
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            "Ask Zalmoxis…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    enabled = !busy && !speechActive,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (!busy && !speechActive && (prompt.isNotBlank() || hasAttachedImage)) onSend()
                        },
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )

                val actionMode = when {
                    busy -> 2
                    prompt.isNotBlank() || hasAttachedImage -> 1
                    else -> 0
                }
                AnimatedContent(
                    targetState = actionMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "composer-action",
                ) { mode ->
                    when (mode) {
                        2 -> IconButton(onClick = onCancelInference) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop generation",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        1 -> Box(modifier = Modifier.padding(end = 4.dp)) {
                            Surface(
                                onClick = onSend,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "Send prompt",
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        else -> IconButton(onClick = onVoiceAction) {
                            Icon(
                                imageVector = Icons.Rounded.MicNone,
                                contentDescription = "Start voice mode",
                                tint = if (speechActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelPersonaBottomSheet(
    models: List<LocalModel>,
    activeModelName: String?,
    activePersonaName: String,
    customPersonas: List<CustomPersonaConfig>,
    offlineReport: OfflineContractReport,
    dictationLanguageLabel: String,
    dictationOptions: List<Pair<String, String>>,
    onSelectModel: (LocalModel) -> Unit,
    onManageModels: () -> Unit,
    onSelectPersona: (String) -> Unit,
    onSelectDictationLanguage: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var dictationMenuExpanded by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Model & Persona", style = MaterialTheme.typography.titleLarge)

            // Models section
            Text(
                "On-Device Model",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (models.isEmpty()) {
                Text(
                    "No local model imported yet. Instant skills, Today, and Knowledge work offline without a model.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                models.forEach { model ->
                    val isActive = model.name == activeModelName
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = model.provenanceValid && !isActive) {
                                onSelectModel(model)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(model.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (model.provenanceValid) "Verified local digest" else "Needs reimport",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (model.provenanceValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                            )
                        }
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Active model",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            TextButton(onClick = {
                onDismiss()
                onManageModels()
            }) {
                Text("Manage & download models")
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Persona section
            Text(
                "Active Persona",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            listOf(
                SkillPersona.FRIDAY,
                SkillPersona.DUME,
                SkillPersona.KAREN,
            ).forEach { persona ->
                val isSelected = persona.name == activePersonaName
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectPersona(persona.name) }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(persona.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            persona.roleDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected persona",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            customPersonas.forEach { custom ->
                val isSelected = custom.displayName == activePersonaName || custom.id == activePersonaName
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectPersona(custom.displayName) }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(custom.displayName, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            custom.systemPrompt.take(80),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected persona",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Dictation Language
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Dictation language", style = MaterialTheme.typography.bodyMedium)
                Box {
                    TextButton(onClick = { dictationMenuExpanded = true }) {
                        Text(dictationLanguageLabel)
                    }
                    DropdownMenu(
                        expanded = dictationMenuExpanded,
                        onDismissRequest = { dictationMenuExpanded = false },
                    ) {
                        dictationOptions.forEach { (tag, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    dictationMenuExpanded = false
                                    onSelectDictationLanguage(tag, label)
                                },
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // EgressGuardPolicy & Offline status
            Text(
                "EgressGuardPolicy & Offline Status",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Network: ${if (offlineReport.networkConnected) "Connected" else "Offline"} · " +
                    "EgressGuardPolicy active (blocks HTTP, loopback, metadata, and private IPv4 SSRF) · " +
                    "Zero background telemetry.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AttachIngestBottomSheet(
    modelLoaded: Boolean,
    canCompact: Boolean,
    onAttachImage: () -> Unit,
    onIngestKnowledge: () -> Unit,
    onCompactThread: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                "Attach & Ingest",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = modelLoaded) {
                        onDismiss()
                        onAttachImage()
                    }
                    .padding(vertical = 16.dp),
            ) {
                Text(
                    "Attach image",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (modelLoaded) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (modelLoaded) "Send a photo to the active local multimodal model" else "Load a local model first to attach images",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onIngestKnowledge()
                    }
                    .padding(vertical = 16.dp),
            ) {
                Text("Ingest document or URL", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Import PDF, EPUB, Markdown, Office files, or web pages into local Knowledge",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (canCompact) {
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onCompactThread()
                        }
                        .padding(vertical = 16.dp),
                ) {
                    Text("Compact conversation", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Summarize prior turns into a fresh context prompt",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
