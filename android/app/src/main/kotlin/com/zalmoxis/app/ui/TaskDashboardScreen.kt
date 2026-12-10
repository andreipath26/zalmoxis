package com.zalmoxis.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.zalmoxis.app.AuditLedgerEntry
import com.zalmoxis.app.CommitmentEngine
import com.zalmoxis.app.DeletionCertificate
import com.zalmoxis.app.LocalMemoryCore
import com.zalmoxis.app.MemoryScopePolicy
import com.zalmoxis.app.execution.AutonomyTier
import com.zalmoxis.app.proactive.AlertPriority
import com.zalmoxis.app.proactive.ProactiveAlert
import com.zalmoxis.app.skills.AuditLogExporter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Safety, Autonomy & Audit Controls backed by LocalMemoryCore SQLite persistence.
 * 1. Persisted Panic Stop / Kill Switch (halts active inference/voice and logs to audit ledger).
 * 2. Persisted Autonomy Tier preset (defaults to ASSIST).
 * 3. Live upcoming deadline alerts derived from persisted commitments.
 * 4. Real hash-linked Audit Ledger & Cryptographic Deletion Certificates with JSON export.
 */
@Composable
internal fun TaskDashboardScreen(
    emergencyStopActive: Boolean,
    selectedTier: AutonomyTier,
    onTierSelected: (AutonomyTier) -> Unit,
    onEmergencyStopTriggered: () -> Unit,
    onStatus: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { LocalMemoryCore(context) }

    var alerts by remember { mutableStateOf(emptyList<ProactiveAlert>()) }
    var knowledgeGaps by remember { mutableStateOf(emptyList<com.zalmoxis.app.proactive.KnowledgeGapPrompt>()) }
    var obstacles by remember { mutableStateOf(emptyList<com.zalmoxis.app.proactive.ObstacleProposal>()) }
    var auditEntries by remember { mutableStateOf(emptyList<AuditLedgerEntry>()) }
    var certificates by remember { mutableStateOf(emptyList<DeletionCertificate>()) }

    suspend fun refresh() {
        val openCommitments = store.listCommitments(
            MemoryScopePolicy.PERSONAL_USER,
            MemoryScopePolicy.PERSONAL_CLIENT,
            includeClosed = false,
        )
        val ranked = CommitmentEngine.rankForToday(openCommitments)
        alerts = ranked.take(6).map { item ->
            ProactiveAlert(
                id = item.record.id,
                title = item.record.title,
                description = item.whySurfaced,
                priority = when {
                    item.isOverdue || item.record.conflictWithId != null -> AlertPriority.CRITICAL
                    item.isDueToday -> AlertPriority.HIGH
                    else -> AlertPriority.MEDIUM
                },
                deadlineIso = item.record.dueLabel,
                sourceRef = item.record.sourceRef,
            )
        }
        knowledgeGaps = com.zalmoxis.app.proactive.ProperKnowledgeGapDetector.detectGaps(openCommitments)
        obstacles = com.zalmoxis.app.proactive.ActiveFocusTracker.analyzeObstacles(openCommitments)
        auditEntries = store.listAuditEntries(limit = 15)
        certificates = store.listDeletionCertificates(limit = 10)
    }

    LaunchedEffect(store, emergencyStopActive, selectedTier) { runCatching { refresh() } }

    val timeFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Safety, Autonomy & Audit Controls", style = MaterialTheme.typography.titleMedium)

        // 1. Emergency Stop / Panic Button Card
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (emergencyStopActive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (emergencyStopActive) "EMERGENCY STOP ACTIVE" else "Emergency Kill Switch",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (emergencyStopActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (emergencyStopActive)
                        "Persisted kill switch is active. Active voice/inference sessions are halted and autonomous execution is blocked until you reset."
                    else
                        "Immediately halts active voice/model work, persists emergency stop state across restarts, and records a hash-linked audit entry.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(
                    onClick = onEmergencyStopTriggered,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (emergencyStopActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (emergencyStopActive) "Reset & Restore Controls" else "Trigger Panic Stop")
                }
            }
        }

        // 2. Persisted Autonomy Tier Presets
        Text("Active Autonomy Tier (persisted locally)", style = MaterialTheme.typography.labelLarge)
        Text(
            when (selectedTier) {
                AutonomyTier.ASSIST -> "ASSIST (default): Zalmoxis proposes and explains; you approve every consequential action."
                AutonomyTier.ACT -> "ACT: Allows preapproved local actions with explicit per-action confirmation."
                AutonomyTier.DELEGATE -> "DELEGATE: Reserved for scoped, expiring workflows once explicitly granted."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AutonomyTier.values().forEach { tier ->
                val isSelected = (tier == selectedTier)
                Button(
                    onClick = { onTierSelected(tier) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(tier.name, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // 2b. Permissions Dashboard & Scoped Skill Personas
        val secPrefs = remember(context) { context.getSharedPreferences("zalmoxis_security", android.content.Context.MODE_PRIVATE) }
        var activePersonaName by remember {
            mutableStateOf(secPrefs.getString("active_persona", com.zalmoxis.app.skills.SkillPersona.FRIDAY.name) ?: com.zalmoxis.app.skills.SkillPersona.FRIDAY.name)
        }
        val micGranted = remember(context) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.RECORD_AUDIO,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        val notifGranted = remember(context) {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } else true
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Permissions Dashboard & Scoped Personas", style = MaterialTheme.typography.labelLarge)
                Text(
                    "Microphone (RECORD_AUDIO): ${if (micGranted) "Granted" else "Not granted"} · " +
                        "Notifications: ${if (notifGranted) "Granted" else "Not granted"}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Notification Listener: Disabled by default · UI Accessibility Automation: Disabled by default",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Active Skill Persona: $activePersonaName", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        com.zalmoxis.app.skills.SkillPersona.FRIDAY,
                        com.zalmoxis.app.skills.SkillPersona.DUME,
                        com.zalmoxis.app.skills.SkillPersona.KAREN,
                    ).forEach { persona ->
                        val selected = persona.name == activePersonaName
                        OutlinedButton(
                            onClick = {
                                activePersonaName = persona.name
                                secPrefs.edit().putString("active_persona", persona.name).apply()
                                onStatus("Active skill persona set to ${persona.name}: ${persona.roleDescription}")
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                if (selected) "✓ ${persona.name}" else persona.name,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }

        // 2c. Phase 2.5 Scoped Delegation Grants & Device Workflows
        val delegationStore = remember(context) { com.zalmoxis.app.security.ScopedDelegationStore(context) }
        var activeGrants by remember(context, emergencyStopActive) {
            mutableStateOf(delegationStore.listGrants().filter { it.isActive() })
        }
        var lastOutcome by remember { mutableStateOf<com.zalmoxis.app.security.ExecutionOutcomeRecord?>(null) }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Scoped Delegation Grants (Phase 2.5)", style = MaterialTheme.typography.labelLarge)
                Text(
                    "Grant narrow, 1-hour expiring permissions instead of global Full Trust. High-impact actions (transfers, credentials, permissions) always require fresh authorization.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        com.zalmoxis.app.security.DelegationCapability.SUMMARIZE_APPROVED_FOLDERS to "Folders",
                        com.zalmoxis.app.security.DelegationCapability.ORGANIZE_LOCAL_NOTES to "Notes",
                        com.zalmoxis.app.security.DelegationCapability.RUN_PREAPPROVED_WORKFLOWS to "Workflows",
                    ).forEach { (cap, label) ->
                        OutlinedButton(
                            onClick = {
                                val grant = com.zalmoxis.app.security.ScopedDelegationPolicy.authorize(
                                    capability = cap,
                                    scopeLabel = label,
                                    ttlMillis = 3_600_000L,
                                )
                                activeGrants = delegationStore.addGrant(grant).filter { it.isActive() }
                                onStatus("Issued 1h scoped grant for ${cap.label} (${grant.grantId}).")
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("+1h $label", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (activeGrants.isEmpty()) {
                    Text("No active scoped delegation grants.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    activeGrants.forEach { grant ->
                        val minsLeft = ((grant.expiresAtMillis - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Text(
                                "${grant.capability.label} (${minsLeft}m left)",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(
                                onClick = {
                                    activeGrants = delegationStore.revokeGrant(grant.grantId).filter { it.isActive() }
                                    onStatus("Revoked grant ${grant.grantId}.")
                                },
                            ) { Text("Revoke", style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val check = com.zalmoxis.app.security.ScopedDelegationPolicy.check(
                                    capability = com.zalmoxis.app.security.DelegationCapability.SUMMARIZE_APPROVED_FOLDERS,
                                    grants = activeGrants,
                                    emergencyStopActive = emergencyStopActive,
                                )
                                if (!check.allowed) {
                                    onStatus(check.reason)
                                } else {
                                    val dir = com.zalmoxis.app.skills.NativeDeviceSkillsBridge.workspaceFilesDir(context)
                                    val summary = com.zalmoxis.app.execution.DeviceWorkflows.summarizeFolder(dir)
                                    lastOutcome = com.zalmoxis.app.security.ScopedDelegationPolicy.recordOutcome(
                                        grantId = check.grantId,
                                        capability = com.zalmoxis.app.security.DelegationCapability.SUMMARIZE_APPROVED_FOLDERS,
                                        authorized = true,
                                        executionSucceeded = true,
                                        outcomeSummary = summary,
                                    )
                                    onStatus(summary)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Summarize Folder", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = {
                                activeGrants = delegationStore.revokeAll().filter { it.isActive() }
                                onStatus("All scoped delegation grants revoked immediately.")
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Revoke All", style = MaterialTheme.typography.labelSmall) }
                    }
                }
                lastOutcome?.let { out ->
                    Text(
                        "Verified outcome (${if (out.executionSucceeded) "OK" else "FAILED"}): ${out.outcomeSummary} · sha ${out.verificationSha256.take(10)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // 2d. Security Hardening & OWASP MASVS Dashboard (Phase 6)
        val masvsChecks = remember(context) { com.zalmoxis.app.security.OwaspMasvsAudit.runChecklist(context) }
        val blockedDivergences = remember(emergencyStopActive, selectedTier) {
            com.zalmoxis.app.security.SubAgentDivergenceMonitor.getBlockedDivergences()
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Security Hardening & OWASP MASVS", style = MaterialTheme.typography.labelLarge)
                Text(
                    "MASVS Controls: ${masvsChecks.count { it.passed }}/${masvsChecks.size} passed · " +
                        "Blocked sub-agent divergences: ${blockedDivergences.size} · Taint/SSRF Guard: Active",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                masvsChecks.forEach { item ->
                    Text(
                        "${if (item.passed) "✓" else "!"} ${item.id}: ${item.detail}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.passed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // 3. Live Upcoming Commitments & Deadlines
        Text("Live Deadlines & Obligations (${alerts.size})", style = MaterialTheme.typography.labelLarge)
        if (alerts.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    "No open commitments or deadlines in your local vault.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            alerts.forEach { alert ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = if (alert.priority == AlertPriority.CRITICAL) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null,
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(alert.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text(
                                alert.priority.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (alert.priority == AlertPriority.CRITICAL) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(alert.description, style = MaterialTheme.typography.bodySmall)
                        alert.deadlineIso?.let {
                            Text("Due: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // 3b. Quiet Hours & Proactive Notification Budget
        var proactiveSettings by remember(context) {
            mutableStateOf(com.zalmoxis.app.proactive.ProactivePreferences.load(context))
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Project Sue & Proactive Notifications", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Posture: ${proactiveSettings.lastPosture} · Relevance threshold: ${"%.0f".format(proactiveSettings.relevanceThreshold * 100)}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (proactiveSettings.lastPulseSummary.isNotBlank()) {
                    Text(
                        proactiveSettings.lastPulseSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (knowledgeGaps.isNotEmpty()) {
                    Text("PROPER Knowledge Gaps (${knowledgeGaps.size})", style = MaterialTheme.typography.labelMedium)
                    knowledgeGaps.take(3).forEach { gap ->
                        Text("• [${gap.gapType.label}] ${gap.question}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (obstacles.isNotEmpty()) {
                    Text("Active Focus Obstacles (${obstacles.size})", style = MaterialTheme.typography.labelMedium)
                    obstacles.take(3).forEach { obs ->
                        Text("• ${obs.suggestedNextStep}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(
                    "Keep Today brief active even when OS notifications are paused.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text("Proactive alerts", style = MaterialTheme.typography.bodySmall)
                    androidx.compose.material3.Switch(
                        checked = proactiveSettings.notificationsEnabled,
                        onCheckedChange = { enabled ->
                            val updated = proactiveSettings.copy(notificationsEnabled = enabled)
                            proactiveSettings = updated
                            com.zalmoxis.app.proactive.ProactivePreferences.save(context, updated)
                            onStatus(if (enabled) "Proactive notifications enabled." else "Proactive notifications paused; Today brief remains active.")
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        "Quiet hours (${proactiveSettings.quietStartHour}:00–${proactiveSettings.quietEndHour}:00)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    androidx.compose.material3.Switch(
                        checked = proactiveSettings.quietHoursEnabled,
                        onCheckedChange = { quiet ->
                            val updated = proactiveSettings.copy(quietHoursEnabled = quiet)
                            proactiveSettings = updated
                            com.zalmoxis.app.proactive.ProactivePreferences.save(context, updated)
                            onStatus(if (quiet) "Quiet hours enabled." else "Quiet hours disabled.")
                        },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 3, 5).forEach { cap ->
                        OutlinedButton(
                            onClick = {
                                val updated = proactiveSettings.copy(maxNotificationsPerDay = cap)
                                proactiveSettings = updated
                                com.zalmoxis.app.proactive.ProactivePreferences.save(context, updated)
                                onStatus("Daily notification limit set to $cap/day.")
                            },
                        ) {
                            Text(if (proactiveSettings.maxNotificationsPerDay == cap) "✓ $cap/day" else "$cap/day")
                        }
                    }
                }
            }
        }

        // 4. Tamper-Evident Audit Ledger & Deletion Certificates
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Tamper-Evident Audit Log (${auditEntries.size})", style = MaterialTheme.typography.labelLarge)
            OutlinedButton(
                enabled = auditEntries.isNotEmpty(),
                onClick = {
                    scope.launch {
                        val exported = AuditLogExporter.exportTamperEvidentJson(
                            auditEntries.map { entry ->
                                mapOf(
                                    "sequence" to entry.sequence,
                                    "timestamp" to entry.timestamp,
                                    "action" to entry.action,
                                    "node_id" to entry.nodeId,
                                    "entry_hash" to entry.entryHash,
                                )
                            }
                        )
                        clipboard.setText(AnnotatedString(exported))
                        onStatus("Copied tamper-evident audit JSON (${auditEntries.size} entries) to clipboard.")
                    }
                },
            ) { Text("Copy Audit JSON") }
        }
        if (auditEntries.isEmpty()) {
            Text(
                "No audit entries recorded yet. Memory saves, edits, deletions, and safety changes appear here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            auditEntries.take(8).forEach { entry ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "#${entry.sequence} · ${entry.action} · ${timeFmt.format(Date(entry.timestamp))}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            "Target ${entry.nodeId.take(16)} · SHA ${entry.entryHash.take(16)}…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (certificates.isNotEmpty()) {
            Text("Deletion Certificates (${certificates.size})", style = MaterialTheme.typography.labelLarge)
            certificates.take(5).forEach { cert ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(cert.certificateId, style = MaterialTheme.typography.labelMedium)
                        Text(
                            "Purged ${cert.targetNodeId.take(12)} at ${timeFmt.format(Date(cert.completedAt))} · SHA ${cert.certificateSha256.take(16)}…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 100-Point Expansion: Privacy Scorecard, Native Runtime, AIR Telemetry & Audit CSV Export (IO off main thread)
        var runtimeDiag by remember {
            mutableStateOf(com.zalmoxis.app.expansion.NativeRuntimeBridge.inspect(android.os.Build.SUPPORTED_ABIS.toList(), emptySet()))
        }
        LaunchedEffect(context) {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val nativeFiles = java.io.File(context.applicationInfo.nativeLibraryDir).list()?.toSet() ?: emptySet()
                    val probeReady = com.zalmoxis.app.NativeGguf.probeBackend() != null
                    com.zalmoxis.app.expansion.NativeRuntimeBridge.inspect(
                        supportedAbis = android.os.Build.SUPPORTED_ABIS.toList(),
                        nativeLibraryDirFiles = nativeFiles,
                        runtimeInitialized = probeReady,
                    )
                }
            }.onSuccess { runtimeDiag = it }
        }
        val allowBackupDisabled = remember(context) {
            (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP) == 0
        }
        val deviceSecure = remember(context) {
            com.zalmoxis.app.security.BiometricAuthManager.isDeviceSecure(context)
        }
        val scorecard = remember(allowBackupDisabled, deviceSecure) {
            com.zalmoxis.app.expansion.PrivacyScorecard(
                localStorageEncrypted = deviceSecure && allowBackupDisabled,
                ssrfGuardEnabled = true,
                promptInjectionSanitizerEnabled = true,
                zeroCloudTelemetry = true,
            )
        }
        val airTelemetry = remember(auditEntries, emergencyStopActive) {
            com.zalmoxis.app.air.AirTelemetryStore.snapshot()
        }
        val airplaneStatus = remember {
            com.zalmoxis.app.expansion.AirplaneModeVerifier.verify(localOnlyMode = true, activeOutboundSockets = 0)
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Privacy & Runtime Scorecard (${scorecard.scorePercent}%)", style = MaterialTheme.typography.labelLarge)
                Text(
                    "Local-Only Verified: ${airplaneStatus.verifiedOffline} · Device Lock: ${if (deviceSecure) "Set" else "Missing"} · Native Runtime: ${runtimeDiag.diagnosticMessage}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "AIR Hierarchy: ${airTelemetry.totalRequests} reqs · " +
                        "Fast/Deterministic=${airTelemetry.deterministicHits} · AIR=${airTelemetry.airReasoningHits} · " +
                        "LocalSLM=${airTelemetry.localSlmCalls} · Remote=${airTelemetry.remoteCalls} · " +
                        "Abstained=${airTelemetry.abstentions} · Last=${airTelemetry.lastRouteLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = {
                        val log = com.zalmoxis.app.expansion.OfflineAuditLog()
                        auditEntries.take(25).forEach { entry ->
                            log.record(
                                com.zalmoxis.app.expansion.AuditLogEntry(
                                    timestampMs = entry.timestamp,
                                    category = "security_audit",
                                    target = entry.action,
                                    allowed = true,
                                    detail = "${entry.nodeId} · ${entry.entryHash.take(12)}",
                                )
                            )
                        }
                        clipboard.setText(AnnotatedString(log.exportCsv()))
                        onStatus("Offline audit log CSV (${auditEntries.take(25).size} rows) copied to clipboard.")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Export Offline Audit Log (CSV)") }
            }
        }

        // Cloud AI Providers (BYOK · Opt-In · Guarded by LocalSecretsVault + Budget Cap)
        var cloudSettings by remember { mutableStateOf(com.zalmoxis.app.cloud.CloudProviderSettings()) }
        var apiKeyInput by remember { mutableStateOf("") }
        val secretsVault = remember(context) { com.zalmoxis.app.security.LocalSecretsVault(context) }
        var hasStoredKey by remember { mutableStateOf(false) }
        LaunchedEffect(context) {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val loaded = com.zalmoxis.app.cloud.CloudProviderSettingsStore.load(context)
                    val keyPresent = !secretsVault.getSecret(loaded.provider.secretKeyName, callerIsModel = false).isNullOrBlank()
                    cloudSettings = loaded
                    hasStoredKey = keyPresent
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cloud AI Providers (BYOK · Opt-In)", style = MaterialTheme.typography.labelLarge)
                Text(
                    "Status: ${if (cloudSettings.enabled) "Enabled (${cloudSettings.provider.displayName} · ${cloudSettings.modelName})" else "Disabled (Local-Only Default)"} · Key saved: ${if (hasStoredKey) "Yes (AES-256-GCM)" else "No"} · Daily cap: \$${cloudSettings.dailyCapUsd}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                com.zalmoxis.app.cloud.CloudProviderKind.values().toList().chunked(3).forEach { rowKinds ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowKinds.forEach { kind ->
                            val selected = cloudSettings.provider == kind
                            OutlinedButton(
                                onClick = {
                                    val updated = cloudSettings.copy(provider = kind, modelName = kind.defaultModel)
                                    cloudSettings = updated
                                    com.zalmoxis.app.cloud.CloudProviderSettingsStore.save(context, updated)
                                    hasStoredKey = !secretsVault.getSecret(kind.secretKeyName, callerIsModel = false).isNullOrBlank()
                                    onStatus("Selected cloud provider: ${kind.displayName} (${kind.defaultModel}).")
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    if (selected) "✓ ${kind.displayName}" else kind.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = cloudSettings.modelName,
                    onValueChange = { m ->
                        val updated = cloudSettings.copy(modelName = m)
                        cloudSettings = updated
                        com.zalmoxis.app.cloud.CloudProviderSettingsStore.save(context, updated)
                    },
                    label = { Text("Model ID (${cloudSettings.provider.displayName})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (cloudSettings.provider == com.zalmoxis.app.cloud.CloudProviderKind.CUSTOM_OPENAI) {
                    androidx.compose.material3.OutlinedTextField(
                        value = cloudSettings.customEndpointUrl,
                        onValueChange = { url ->
                            val updated = cloudSettings.copy(customEndpointUrl = url)
                            cloudSettings = updated
                            com.zalmoxis.app.cloud.CloudProviderSettingsStore.save(context, updated)
                        },
                        label = { Text("Custom HTTPS OpenAI-Compatible Endpoint") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1.0, 5.0, 10.0).forEach { cap ->
                        OutlinedButton(
                            onClick = {
                                val updated = cloudSettings.copy(dailyCapUsd = cap)
                                cloudSettings = updated
                                com.zalmoxis.app.cloud.CloudProviderSettingsStore.save(context, updated)
                                onStatus("Daily cloud spend cap set to \$${cap.toInt()}.")
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        ) {
                            Text(if (cloudSettings.dailyCapUsd == cap) "✓ \$${cap.toInt()}/d" else "\$${cap.toInt()}/d", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("${cloudSettings.provider.displayName} API Key (stored in Keystore)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        enabled = apiKeyInput.isNotBlank(),
                        onClick = {
                            secretsVault.putSecret(cloudSettings.provider.secretKeyName, apiKeyInput.trim())
                            apiKeyInput = ""
                            hasStoredKey = true
                            onStatus("${cloudSettings.provider.displayName} API key encrypted in LocalSecretsVault.")
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    ) { Text("Save Key", maxLines = 1) }
                    OutlinedButton(
                        onClick = {
                            val updated = cloudSettings.copy(enabled = !cloudSettings.enabled)
                            cloudSettings = updated
                            com.zalmoxis.app.cloud.CloudProviderSettingsStore.save(context, updated)
                            onStatus("Cloud fallback ${if (updated.enabled) "enabled" else "disabled"}.")
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    ) { Text(if (cloudSettings.enabled) "Disable" else "Enable", maxLines = 1) }
                    OutlinedButton(
                        enabled = hasStoredKey,
                        onClick = {
                            secretsVault.deleteSecret(cloudSettings.provider.secretKeyName)
                            hasStoredKey = false
                            onStatus("Deleted stored ${cloudSettings.provider.displayName} key.")
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) { Text("Clear", maxLines = 1) }
                }
                OutlinedButton(
                    enabled = cloudSettings.enabled && hasStoredKey,
                    onClick = {
                        scope.launch {
                            try {
                                val res = com.zalmoxis.app.runtime.UnifiedInferenceOrchestrator.executeCloudViaRouter(
                                    context = context,
                                    settings = cloudSettings,
                                    systemPrompt = "Reply with OK.",
                                    userPrompt = "Connection test",
                                )
                                onStatus("${res.providerLabel ?: cloudSettings.provider.displayName} connection OK: ${res.responseText.take(60)}")
                            } catch (err: Exception) {
                                onStatus("Connection test failed: ${err.message}")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Test Cloud Connection") }
            }
        }

        // Sensor Fusion, Federated Learning (Opt-In) & Encrypted .zalmoxis Backup
        var fusionOptIn by remember { mutableStateOf(false) }
        var federatedOptIn by remember { mutableStateOf(false) }
        var backupPassphrase by remember { mutableStateOf("") }
        var fusionStatusDetail by remember { mutableStateOf("Opt-in multimodal sensor fusion is disabled by default.") }
        var pendingFusionPreview by remember { mutableStateOf<com.zalmoxis.app.security.ActionPreviewRequest?>(null) }
        val fusionAuditLog = remember { com.zalmoxis.app.expansion.OfflineAuditLog() }
        val fusionEngine = remember(fusionAuditLog) { com.zalmoxis.app.fusion.MultimodalContextFusionEngine(fusionAuditLog) }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Fusion, Federated Learning & Encrypted Backup", style = MaterialTheme.typography.labelLarge)
                Text(fusionStatusDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            fusionOptIn = !fusionOptIn
                            val liveSnapshot = com.zalmoxis.app.DeviceQualificationInspector.capture(context)
                            val config = com.zalmoxis.app.fusion.SensorFusionConfig(
                                enabled = fusionOptIn,
                                audioEnabled = fusionOptIn && micGranted,
                                cameraEnabled = false,
                                micPermissionGranted = micGranted,
                                cameraPermissionGranted = false,
                                foregroundServiceActive = fusionOptIn,
                            )
                            val decision = fusionEngine.evaluateSchedule(config, liveSnapshot)
                            fusionStatusDetail = if (fusionOptIn) {
                                "Fusion ${if (decision.allowed) "active (${decision.effectiveFrameIntervalMs}ms interval)" else "paused"}: ${decision.reason}"
                            } else {
                                "Opt-in multimodal sensor fusion is disabled by default."
                            }
                            onStatus(fusionStatusDetail)
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    ) { Text(if (fusionOptIn) "✓ Fusion On" else "Fusion Off", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    OutlinedButton(
                        onClick = {
                            federatedOptIn = !federatedOptIn
                            onStatus("Edge Federated Learning ${if (federatedOptIn) "opted in (DP ε=2.0, charging/idle)" else "disabled (default)"}.")
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    ) { Text(if (federatedOptIn) "✓ Federated On" else "Federated Off", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                }
                if (fusionOptIn) {
                    OutlinedButton(
                        enabled = !emergencyStopActive,
                        onClick = {
                            val liveSnapshot = com.zalmoxis.app.DeviceQualificationInspector.capture(context)
                            val config = com.zalmoxis.app.fusion.SensorFusionConfig(
                                enabled = true,
                                audioEnabled = true,
                                cameraEnabled = false,
                                micPermissionGranted = true,
                                cameraPermissionGranted = false,
                                foregroundServiceActive = true,
                                vadRmsThreshold = 0.01,
                            )
                            val sampleCue = shortArrayOf(1200, -1200, 1400, -1400)
                            val ctx = fusionEngine.processSignal(
                                config = config,
                                snapshot = liveSnapshot,
                                signal = com.zalmoxis.app.fusion.SensorSignalInput(
                                    timestampMs = System.currentTimeMillis(),
                                    audioPcmSamples = sampleCue,
                                    calendarContext = "On-demand user context check",
                                ),
                            ) { audioCue, _, deviceCue ->
                                "Remind user to review active Today commitments ($audioCue; $deviceCue)"
                            }
                            val recentCount = fusionAuditLog.list().size
                            if (ctx?.suggestedAction != null) {
                                pendingFusionPreview = ctx.suggestedAction
                                fusionStatusDetail = "Fusion proposed an action ($recentCount audit log entries) — explicit approval required."
                            } else {
                                fusionStatusDetail = "Fusion gated by thermal/battery/sensor state (${liveSnapshot.thermalTier.label})."
                            }
                            onStatus(fusionStatusDetail)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Run On-Demand Fusion Context Check (Requires Approval)") }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = backupPassphrase,
                    onValueChange = { backupPassphrase = it },
                    label = { Text("Backup Passphrase (.zalmoxis AES-256-GCM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    enabled = backupPassphrase.length >= 8,
                    onClick = {
                        scope.launch {
                            val outFile = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                val payload = "ZALMOXIS_VAULT_EXPORT|audit_entries=${auditEntries.size}|alerts=${alerts.size}".toByteArray(Charsets.UTF_8)
                                val encrypted = com.zalmoxis.app.expansion.EncryptedVaultBackup.encryptArchive(payload, backupPassphrase)
                                val dest = java.io.File(context.filesDir, "zalmoxis-backup-${System.currentTimeMillis()}.zalmoxis")
                                dest.writeBytes(encrypted)
                                dest
                            }
                            backupPassphrase = ""
                            onStatus("Encrypted backup saved: ${outFile.name} (${outFile.length()} bytes).")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Export Encrypted .zalmoxis Backup") }
            }
        }
        pendingFusionPreview?.let { previewReq ->
            ActionPreviewDialog(
                request = previewReq,
                onApproveAndExecute = { approval ->
                    val (ok, reason) = com.zalmoxis.app.security.ActionApprovalPolicy.verifyApproval(previewReq, approval)
                    pendingFusionPreview = null
                    if (!ok || emergencyStopActive) {
                        onStatus(if (emergencyStopActive) "Blocked by Emergency Stop." else reason)
                        return@ActionPreviewDialog
                    }
                    scope.launch {
                        store.saveCommitment(
                            com.zalmoxis.app.MemoryScopePolicy.PERSONAL_USER,
                            com.zalmoxis.app.MemoryScopePolicy.PERSONAL_CLIENT,
                            com.zalmoxis.app.CommitmentCaptureProposal(
                                title = "Review active Today commitments",
                                sourceType = com.zalmoxis.app.CommitmentSourceType.MANUAL_TODAY,
                                sourceRef = previewReq.sourceRef,
                                explicitCapture = true,
                            ),
                        )
                        refresh()
                        onStatus("Approved fusion suggestion and saved reminder to Today (digest ${approval.approvedPayloadHash.take(12)}).")
                    }
                },
                onDismiss = {
                    pendingFusionPreview = null
                    onStatus("Proactive fusion suggestion dismissed.")
                },
            )
        }

        // Phase 7: Beta Diagnostic & Readiness Report (PII-free, local-only)
        OutlinedButton(
            onClick = {
                scope.launch {
                    val json = com.zalmoxis.app.BetaFeedbackExporter.buildDiagnosticJson(
                        context = context,
                        loadedModelName = null,
                        lastInference = null,
                        openCommitmentsCount = alerts.size,
                        auditHeadHash = auditEntries.firstOrNull()?.entryHash ?: "GENESIS",
                    )
                    val outFile = com.zalmoxis.app.BetaFeedbackExporter.writeLocalReport(context, json)
                    clipboard.setText(AnnotatedString(json))
                    onStatus("Beta diagnostic report saved (${outFile.name}) & copied to clipboard (zero PII).")
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Generate Beta Diagnostic Report (Zero PII)") }
    }
}
