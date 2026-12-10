package com.zalmoxis.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** Minimalist neutral tonal tokens shared by legacy/secondary views. */
internal object ZalmoxisV2 {
    val accent = Color(0xFFA8C7FA)
    val background = Color(0xFF0E0F11)
    val panel = Color(0xFF1E2025)
    val stroke = Color(0xFF2C2F36)
    val muted = Color(0xFF9AA0AA)
}

/** Vector-drawn symbol to keep the brand asset sharp at any screen density. */
@Composable
internal fun ZalmoxisMark(
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Canvas(modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension * 0.33f
        for (arm in 0..2) {
            val angle = (arm * 120.0 - 90.0) * Math.PI / 180.0
            val start = Offset(
                cx + radius * 0.30f * cos(angle).toFloat(),
                cy + radius * 0.30f * sin(angle).toFloat(),
            )
            val outer = Offset(
                cx + radius * cos(angle).toFloat(),
                cy + radius * sin(angle).toFloat(),
            )
            val left = Offset(
                cx + radius * 0.73f * cos(angle + 0.95).toFloat(),
                cy + radius * 0.73f * sin(angle + 0.95).toFloat(),
            )
            val right = Offset(
                cx + radius * 0.73f * cos(angle - 0.95).toFloat(),
                cy + radius * 0.73f * sin(angle - 0.95).toFloat(),
            )
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(start.x, start.y)
                quadraticTo(left.x, left.y, outer.x, outer.y)
                quadraticTo(right.x, right.y, start.x, start.y)
            }
            drawPath(path, color = tint, style = Stroke(width = size.minDimension * .065f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V2Welcome(
    openCommitmentsCount: Int = 0,
    onToday: () -> Unit = {},
    onKnowledge: () -> Unit,
    onModels: () -> Unit,
    onVoice: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Local & ready.",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "Private on-device AI, memory, and commitments — zero cloud required.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StarterChip(
                label = if (openCommitmentsCount > 0) "Today · $openCommitmentsCount open" else "Today brief",
                onClick = onToday,
            )
            StarterChip(
                label = "Search knowledge",
                onClick = onKnowledge,
            )
            StarterChip(
                label = "Voice mode",
                onClick = onVoice,
            )
        }
    }
}

@Composable
private fun StarterChip(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun V2VoicePanel(isListening: Boolean, feedback: String, onToggle: () -> Unit, onBack: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("Voice", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.size(210.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(210.dp)) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = .18f), Color.Transparent)),
                    radius = size.minDimension * .50f,
                )
                drawCircle(
                    color = accent.copy(alpha = if (isListening) .90f else .35f),
                    radius = size.minDimension * .35f,
                    style = Stroke(width = 2.5.dp.toPx()),
                )
            }
            ZalmoxisMark(Modifier.size(84.dp), tint = accent)
        }
        Text(
            if (isListening) "Listening…" else "Ready to listen",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
        )
        Text(
            feedback,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onToggle,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) { Text(if (isListening) "Stop listening" else "Start voice input") }
        TextButton(onClick = onBack) {
            Text("Return to chat")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun V2Workspace(
    onToday: () -> Unit = {},
    onKnowledge: () -> Unit,
    onModels: () -> Unit,
    onResearch: () -> Unit,
    onAgentBridge: () -> Unit,
    onTaskDashboard: () -> Unit = {},
    onSettings: () -> Unit = {},
    onStarterWorkflow: (String) -> Unit = {},
    offlineReport: OfflineContractReport? = null,
) {
    var showOfflineMatrixSheet by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Workspace",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Text(
            "Local tools, workflows, safety controls, and interoperability.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        WorkspaceListRow(
            title = "Safety & Audit Controls",
            subtitle = "Autonomy tier, emergency kill switch, hash-linked audit ledger",
            onClick = onTaskDashboard,
        )
        WorkspaceListRow(
            title = "Public GitHub Research",
            subtitle = "Explicitly scoped repository & web synthesis",
            onClick = onResearch,
        )
        WorkspaceListRow(
            title = "Agent Bridge & Local MCP",
            subtitle = "Keyless handoff and on-device MCP server",
            onClick = onAgentBridge,
        )
        WorkspaceListRow(
            title = "Offline Contract & Capabilities",
            subtitle = if (offlineReport != null) {
                "${if (offlineReport.networkConnected) "Connected" else "Offline"} · Zero telemetry · Inspect matrix"
            } else {
                "Inspect offline capability matrix"
            },
            onClick = { showOfflineMatrixSheet = true },
        )
        WorkspaceListRow(
            title = "Diagnostics & Settings",
            subtitle = "Benchmarks, voice preferences, updates, and background checks",
            onClick = onSettings,
        )

        Text(
            "Starter Workflows",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
        )
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        WorkspaceListRow(
            title = "Run Daily Brief",
            subtitle = "Deterministic zero-LLM digest of open commitments",
            onClick = { onStarterWorkflow("run daily brief") },
        )
        WorkspaceListRow(
            title = "Check Offline Capability Matrix",
            subtitle = "Run capability check in chat",
            onClick = { onStarterWorkflow("offline status") },
        )
        WorkspaceListRow(
            title = "Summarize Scoped Workspace Folder",
            subtitle = "Requires active 1h scoped delegation grant",
            onClick = { onStarterWorkflow("summarize folder") },
        )
    }

    if (showOfflineMatrixSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showOfflineMatrixSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Offline Contract & Capabilities", style = MaterialTheme.typography.titleLarge)
                if (offlineReport != null) {
                    Text(
                        "Network: ${if (offlineReport.networkConnected) "Connected" else "Offline"} · " +
                            "Telemetry: None · Crash/audit logs: Local-only",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    offlineReport.capabilities.forEach { cap ->
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                "${cap.name} · ${cap.status.label}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                cap.detail,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                } else {
                    listOf(
                        "Offline commitment capture & Today brief",
                        "Instant math, unit conversion, and date skills",
                        "Local LiteRT-LM / GGUF inference (when model imported)",
                        "Local text/Markdown ingestion & obligation extraction",
                        "SQLite memory, hash-linked audit log & deletion certificates",
                        "On-device speech & Kokoro TTS, if installed",
                    ).forEach { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceListRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
}
