package com.zalmoxis.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zalmoxis.app.execution.AutonomyTier
import com.zalmoxis.app.proactive.AlertPriority
import com.zalmoxis.app.proactive.ProactiveAlert

/**
 * Phase 2 & 2.5: Task & Autonomy Dashboard
 * Displays:
 * 1. Panic Button / Emergency Stop (instant grant revocation and execution halt).
 * 2. Active Autonomy Presets (Assist / Act / Delegate).
 * 3. Sentinel Watch Proactive Alerts (upcoming deadlines & obligations).
 * 4. Workflow execution queue.
 */
@Composable
fun TaskDashboardScreen(
    onEmergencyStopTriggered: () -> Unit,
    emergencyStopActive: Boolean,
    alerts: List<ProactiveAlert> = emptyList(),
    modifier: Modifier = Modifier,
) {
    var selectedTier by remember { mutableStateOf(AutonomyTier.ASSIST) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Task & Autonomy Dashboard", style = MaterialTheme.typography.titleMedium)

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
                        "All agent loops and permission grants are frozen. No actions will execute."
                    else
                        "Immediately revokes all active grants and aborts in-flight actions.",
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

        // 2. Autonomy Tier Presets
        Text("Active Autonomy Tier", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AutonomyTier.values().forEach { tier ->
                val isSelected = (tier == selectedTier)
                Button(
                    onClick = { selectedTier = tier },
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

        // 3. Sentinel Watch Proactive Alerts
        Text("Proactive Deadlines & Obligations (${alerts.size})", style = MaterialTheme.typography.labelLarge)
        if (alerts.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    "No urgent obligations detected by Sentinel Watch. Local vault is clear.",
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
                            Text(alert.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                alert.priority.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (alert.priority == AlertPriority.CRITICAL) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(alert.description, style = MaterialTheme.typography.bodyMedium)
                        alert.deadlineIso?.let {
                            Text("Due: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
