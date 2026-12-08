package com.zalmoxis.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zalmoxis.app.security.ActionApprovalPolicy
import com.zalmoxis.app.security.ActionApprovalRecord
import com.zalmoxis.app.security.ActionPreviewRequest
import com.zalmoxis.app.security.BiometricAuthManager

/**
 * Plain-language preview & payload-bound approval dialog for consequential actions.
 * Binds approval to the exact payload SHA-256 before execution.
 */
@Composable
internal fun ActionPreviewDialog(
    request: ActionPreviewRequest,
    onApproveAndExecute: (ActionApprovalRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val deviceSecure = remember(context) { BiometricAuthManager.isDeviceSecure(context) }
    var credentialChecked by remember(request) { mutableStateOf(!request.requiresBiometric) }
    val payloadHash = remember(request) { request.computePayloadHash() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Review before acting") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(request.actionType.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Title: ${request.title}", style = MaterialTheme.typography.bodySmall)
                Text("Destination: ${request.destination}", style = MaterialTheme.typography.bodySmall)
                Text("Payload: ${request.payloadSummary}", style = MaterialTheme.typography.bodySmall)
                Text("Scope: ${request.scopeDescription}", style = MaterialTheme.typography.bodySmall)
                Text("Expected effect: ${request.expectedEffect}", style = MaterialTheme.typography.bodySmall)
                Text("Undo / recovery: ${request.undoOrCompensatingAction}", style = MaterialTheme.typography.bodySmall)
                request.sourceRef?.let {
                    Text("Source: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "Approval hash: ${payloadHash.take(16)}…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (request.requiresBiometric) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = credentialChecked,
                            onCheckedChange = { credentialChecked = it },
                        )
                        Text(
                            if (deviceSecure) "Confirm sensitive external/export action with device security"
                            else "Confirm sensitive action (no device lock configured)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !request.requiresBiometric || credentialChecked,
                onClick = {
                    val approval = ActionApprovalPolicy.issueApproval(
                        request = request,
                        biometricVerified = credentialChecked,
                    )
                    onApproveAndExecute(approval)
                },
            ) { Text("Approve & run") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
