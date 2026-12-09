package com.zalmoxis.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * User-facing workspace index. Every tile is connected to an existing destination callback;
 * network and model requirements are stated on the feature that needs them.
 */
@Composable
internal fun WorkspaceHubScreen(
    onToday: () -> Unit,
    onKnowledge: () -> Unit,
    onModels: () -> Unit,
    onResearch: () -> Unit,
    onConnections: () -> Unit,
    onSafety: () -> Unit,
    onProjects: () -> Unit,
    onTasks: () -> Unit,
    onAutomations: () -> Unit,
    onDocuments: () -> Unit,
    onActivity: () -> Unit,
    onDelegatedWork: () -> Unit,
    onStarterWorkflow: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Workspace", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Your work, information and connections in one place.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Text("Your work", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        WorkspaceDestination(
            title = "Today & commitments",
            detail = "Review deadlines, follow-ups and items that need your attention.",
            onClick = onToday,
        )
        WorkspaceDestination(
            title = "Projects",
            detail = "Create and manage project descriptions and working instructions on this device.",
            onClick = onProjects,
        )
        WorkspaceDestination(
            title = "Tasks",
            detail = "Review saved commitments, mark work done or reopen it.",
            onClick = onTasks,
        )
        WorkspaceDestination(
            title = "Documents & files",
            detail = "Browse and import documents in the Knowledge library.",
            onClick = onDocuments,
        )
        WorkspaceDestination(
            title = "Knowledge library",
            detail = "Search saved information, personal memory and research.",
            onClick = onKnowledge,
        )
        WorkspaceDestination(
            title = "Activity history",
            detail = "Review recent entries recorded in the local audit ledger.",
            onClick = onActivity,
        )
        WorkspaceDestination(
            title = "Safety & permissions",
            detail = "Review approvals, autonomy and permission controls.",
            onClick = onSafety,
        )

        Text("Tools and connections", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        WorkspaceDestination(
            title = "Automations",
            detail = "Schedule, pause, edit or cancel one-time local reminders.",
            onClick = onAutomations,
        )
        WorkspaceDestination(
            title = "Research",
            detail = "Search public sources when internet access is available.",
            onClick = onResearch,
        )
        WorkspaceDestination(
            title = "Models",
            detail = "Manage local models. Catalog downloads require internet; local tools work without a model.",
            onClick = onModels,
        )
        WorkspaceDestination(
            title = "Agents & connections",
            detail = "Pair a hosted agent or manage the phone's local agent service.",
            onClick = onConnections,
        )
        WorkspaceDestination(
            title = "Delegated work",
            detail = "Review incoming agent requests, replies and revocation in Connections.",
            onClick = onDelegatedWork,
        )

        Text("Quick start", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        WorkspaceQuickAction(
            title = "Create a daily brief",
            detail = "Summarize your current commitments using local data.",
            onClick = { onStarterWorkflow("run daily brief") },
        )
        WorkspaceQuickAction(
            title = "Check available offline tools",
            detail = "See which actions work without a model or network.",
            onClick = { onStarterWorkflow("offline status") },
        )
    }
}

@Composable
private fun WorkspaceDestination(title: String, detail: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WorkspaceQuickAction(title: String, detail: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
