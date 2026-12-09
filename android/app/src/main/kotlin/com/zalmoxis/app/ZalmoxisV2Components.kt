package com.zalmoxis.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** Zalmoxis V2 — common visual language matching the approved Obsidian/Lime concept. */
internal object ZalmoxisV2 {
    val accent = Color(0xFFC2FA59)
    val background = Color(0xFF0B0E0D)
    val panel = Color(0xFF191E1C)
    val stroke = Color(0xFF34403A)
    val muted = Color(0xFFA8B4AE)
}

@Composable
internal fun V2Header(
    onSettings: () -> Unit,
    onVoice: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ZalmoxisMark(Modifier.size(28.dp))
        Text("ZALMOXIS", style = MaterialTheme.typography.titleMedium, letterSpacing = 2.8.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        if (onVoice != null) {
            Box(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(18.dp))
                    .clickable(onClickLabel = "Start voice session", onClick = onVoice)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    V2Icon("Voice", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Voice", color = ZalmoxisV2.accent, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        IconButton(
            onClick = onSettings,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Open settings" },
        ) {
            Text("⚙", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge)
        }
    }
}

/** Vector-drawn symbol to keep the brand asset sharp at any screen density. */
@Composable
internal fun ZalmoxisMark(modifier: Modifier = Modifier) {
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
            drawPath(path, color = ZalmoxisV2.accent, style = Stroke(width = size.minDimension * .065f))
        }
    }
}

@Composable
internal fun V2Navigation(
    selected: String,
    onNavigate: (String) -> Unit,
) {
    val items = listOf(
        Triple("Today", "Today", "TODAY"),
        Triple("Chat", "Chat", "CHAT"),
        Triple("Voice", "Voice", "VOICE"),
        Triple("Knowledge", "Knowledge", "KNOWLEDGE"),
        Triple("Workspace", "Workspace", "WORKSPACE"),
    )
    val selectedPrimary = AppNavigationPolicy.primarySelection(selected)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            items.forEach { (title, glyph, key) ->
                val active = selectedPrimary == key
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 52.dp)
                        .clickable(onClickLabel = "Open $title") { onNavigate(key) }
                        .semantics { this.selected = active }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .background(if (active) Color(0xFF25341B) else Color.Transparent, RoundedCornerShape(30.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        V2Icon(glyph, modifier = Modifier.size(22.dp), tint = if (active) ZalmoxisV2.accent else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        title,
                        color = if (active) ZalmoxisV2.accent else ZalmoxisV2.muted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun V2QuickAction(label: String, glyph: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(glyph, color = ZalmoxisV2.accent, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun V2Welcome(
    openCommitmentsCount: Int = 0,
    onToday: () -> Unit = {},
    onKnowledge: () -> Unit,
    onModels: () -> Unit,
    onVoice: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().height(78.dp)) {
                val center = size.height / 2
                for (i in 0..2) {
                    val path = androidx.compose.ui.graphics.Path()
                    val amplitude = size.height * (0.12f + i * 0.07f)
                    for (x in 0..size.width.toInt() step 4) {
                        val f = x / size.width
                        val envelope = sin(Math.PI * f).toFloat()
                        val y = center + amplitude * envelope * sin(2.0 * Math.PI * (f.toDouble() * 1.65 + i * .13)).toFloat()
                        if (x == 0) path.moveTo(x.toFloat(), y) else path.lineTo(x.toFloat(), y)
                    }
                    drawPath(path, ZalmoxisV2.accent.copy(alpha = .7f - i * .16f), style = Stroke(1.5.dp.toPx()))
                }
            }
        }
        Text("Your AI, your device.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "Works locally right away. Capture a commitment, calculate, convert units, or inspect your knowledge without configuring a model.",
            color = ZalmoxisV2.muted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        V2QuickAction(
            if (openCommitmentsCount > 0) "Today brief · $openCommitmentsCount open" else "Open Today brief & commitments",
            "✓",
            onToday,
        )
        V2QuickAction("Search my knowledge", "⌕", onKnowledge)
        V2QuickAction("Manage on-device models", "⬡", onModels)
        V2QuickAction("Talk with Zalmoxis", "◉", onVoice)
    }
}

@Composable
internal fun V2VoicePanel(isListening: Boolean, feedback: String, onToggle: () -> Unit, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("Voice", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(18.dp))
        Box(Modifier.size(235.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(235.dp)) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(ZalmoxisV2.accent.copy(alpha = .22f), Color.Transparent)),
                    radius = size.minDimension * .50f,
                )
                drawCircle(
                    color = ZalmoxisV2.accent.copy(alpha = if (isListening) .95f else .42f),
                    radius = size.minDimension * .35f,
                    style = Stroke(width = 3.dp.toPx()),
                )
            }
            ZalmoxisMark(Modifier.size(95.dp))
        }
        Text(
            if (isListening) "Listening…" else "Ready to listen",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            feedback,
            color = ZalmoxisV2.muted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onToggle,
            colors = ButtonDefaults.buttonColors(containerColor = ZalmoxisV2.accent, contentColor = ZalmoxisV2.background),
        ) { Text(if (isListening) "■  Stop listening" else "●  Start voice input") }
        TextButton(onClick = onBack) {
            Text("Return to chat")
        }
    }
}

@Composable
internal fun V2Workspace(
    onToday: () -> Unit = {},
    onKnowledge: () -> Unit,
    onModels: () -> Unit,
    onResearch: () -> Unit,
    onAgentBridge: () -> Unit,
    onTaskDashboard: () -> Unit = {},
    onStarterWorkflow: (String) -> Unit = {},
    offlineReport: OfflineContractReport? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Workspace", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Verified local tools on this device. Every action below connects to a working local feature.",
            color = ZalmoxisV2.muted,
            style = MaterialTheme.typography.bodyMedium,
        )
        val tiles = listOf(
            Triple("✓", "Today & Commitments", onToday),
            Triple("▤", "Knowledge Library", onKnowledge),
            Triple("▦", "Safety & Audit Controls", onTaskDashboard),
            Triple("⌕", "Public GitHub Research", onResearch),
        )
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (glyph, label, action) ->
                    Surface(
                        onClick = action,
                        modifier = Modifier.weight(1f).height(118.dp),
                        color = ZalmoxisV2.panel,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, ZalmoxisV2.stroke),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(glyph, color = ZalmoxisV2.accent, style = MaterialTheme.typography.headlineSmall)
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Available offline / local",
                                color = ZalmoxisV2.muted,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
        Text("10-Second Starter Workflows", style = MaterialTheme.typography.titleMedium)
        V2QuickAction("Run Daily Brief (zero LLM, audited)", "▸", { onStarterWorkflow("run daily brief") })
        V2QuickAction("Check Offline Capability Matrix", "▸", { onStarterWorkflow("offline status") })
        V2QuickAction("Summarize Scoped Workspace Folder", "▸", { onStarterWorkflow("summarize folder") })
        Text("More tools", style = MaterialTheme.typography.titleMedium)
        V2QuickAction("Manage local AI models (.litertlm)", "⬡", onModels)
        V2QuickAction("Agent Bridge · keyless handoff & local MCP", "◇", onAgentBridge)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = ZalmoxisV2.panel,
            border = BorderStroke(1.dp, ZalmoxisV2.stroke),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Offline Contract & Live Capability Matrix", style = MaterialTheme.typography.titleMedium)
                if (offlineReport != null) {
                    Text(
                        "Network: ${if (offlineReport.networkConnected) "Connected" else "Offline"} · " +
                            "Telemetry: None · Crash/audit logs: Local-only",
                        color = ZalmoxisV2.accent,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    offlineReport.capabilities.forEach { cap ->
                        val icon = when (cap.status) {
                            OfflineCapabilityStatus.AVAILABLE_OFFLINE -> "✓"
                            OfflineCapabilityStatus.REQUIRES_MODEL -> "◎"
                            OfflineCapabilityStatus.REQUIRES_NETWORK -> "⇄"
                            OfflineCapabilityStatus.UNAVAILABLE -> "—"
                        }
                        Text(
                            "$icon  ${cap.name} — ${cap.status.label}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            "    ${cap.detail}",
                            color = ZalmoxisV2.muted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                } else {
                    listOf(
                        "✓  Offline commitment capture & Today brief",
                        "✓  Instant math, unit conversion, and date skills",
                        "✓  Local LiteRT-LM inference (when model imported)",
                        "✓  Local text/Markdown ingestion & obligation extraction",
                        "✓  SQLite memory, hash-linked audit log & deletion certificates",
                        "✓  On-device speech & Kokoro TTS, if installed",
                    ).forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodySmall, color = ZalmoxisV2.muted)
                    }
                }
            }
        }
    }
}
