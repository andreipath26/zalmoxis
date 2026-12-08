package com.zalmoxis.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Explicit-user memory, not LLM-inferred memory.
 * Uses a fixed owner/personal scope until identity onboarding is implemented.
 */
@Composable
internal fun MemoryFactsPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { LocalMemoryCore(context) }
    var facts by remember { mutableStateOf(emptyList<MemoryFact>()) }
    var draft by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<MemoryFact?>(null) }
    var editText by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<MemoryFact?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }

    suspend fun refresh() {
        facts = store.listFacts(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT)
    }
    LaunchedEffect(store) { refresh() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("My confirmed memories", style = MaterialTheme.typography.titleMedium)
        Text(
            "Store facts you explicitly choose to remember. These survive app restarts. " +
                "Imported documents and AI drafts do not become confirmed memories automatically.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it.take(4000) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("A fact to remember") },
            minLines = 2,
            maxLines = 4,
            enabled = !busy,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy && draft.isNotBlank(), onClick = {
                scope.launch {
                    busy = true
                    try {
                        store.saveUserFact(MemoryScopePolicy.PERSONAL_USER,
                            MemoryScopePolicy.PERSONAL_CLIENT, draft)
                        draft = ""
                        refresh()
                        notice = "Confirmed memory saved locally."
                    } catch (error: Exception) {
                        notice = error.message ?: "Memory could not be saved."
                    } finally { busy = false }
                }
            }) { Text("Save confirmed memory") }

            androidx.compose.material3.OutlinedButton(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        val commitments = store.listCommitments(
                            MemoryScopePolicy.PERSONAL_USER,
                            MemoryScopePolicy.PERSONAL_CLIENT,
                            includeClosed = true,
                        )
                        val certs = store.listDeletionCertificates(limit = 50)
                        val json = org.json.JSONObject()
                            .put("format", "zalmoxis-portable-export-v1")
                            .put("exported_at_ms", System.currentTimeMillis())
                            .put("facts_count", facts.size)
                            .put("commitments_count", commitments.size)
                            .put("deletion_certificates_count", certs.size)
                            .put("facts", org.json.JSONArray(facts.map { f ->
                                org.json.JSONObject()
                                    .put("id", f.id)
                                    .put("text", f.text)
                                    .put("source_type", f.sourceType)
                                    .put("source_ref", f.sourceRef ?: "")
                                    .put("revision", f.revision)
                                    .put("created_at", f.createdAt)
                                    .put("modified_at", f.modifiedAt)
                            }))
                            .put("commitments", org.json.JSONArray(commitments.map { c ->
                                org.json.JSONObject()
                                    .put("id", c.id)
                                    .put("title", c.title)
                                    .put("status", c.status.value)
                                    .put("due_label", c.dueLabel ?: "")
                                    .put("source_type", c.sourceType.value)
                                    .put("source_ref", c.sourceRef ?: "")
                                    .put("provenance_sha256", c.provenanceSha256)
                                    .put("revision", c.revision)
                            }))
                            .toString(2)
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("zalmoxis-export", json))
                        notice = "Copied portable JSON export (${facts.size} facts, ${commitments.size} commitments, ${certs.size} deletion certs) to clipboard."
                    }
                },
            ) { Text("Export JSON") }
        }

        if (notice.isNotBlank()) {
            Text(notice, style = MaterialTheme.typography.bodySmall)
        }
        Text("${facts.size} recent confirmed memories", style = MaterialTheme.typography.labelMedium)
        val dateFmt = remember { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US) }
        facts.forEach { fact ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(fact.text, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Why Zalmoxis believes this: ${fact.sourceType}${fact.sourceRef?.let { " ($it)" } ?: ""} · " +
                            "confirmed ${dateFmt.format(java.util.Date(fact.modifiedAt))} · rev ${fact.revision} · id ${fact.id.take(8)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(enabled = !busy, onClick = {
                            editing = fact
                            editText = fact.text
                        }) { Text("Correct") }
                        TextButton(enabled = !busy, onClick = {
                            deleting = fact
                        }) { Text("Delete") }
                    }
                }
            }
        }
    }

    editing?.let { fact ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Correct confirmed memory") },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it.take(4000) },
                    label = { Text("Corrected fact") },
                )
            },
            confirmButton = {
                TextButton(enabled = !busy && editText.isNotBlank(), onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val changed = store.correctUserFact(
                                MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT,
                                fact.id, fact.revision, editText,
                            )
                            notice = if (changed) "Memory corrected." else
                                "Memory changed elsewhere; reload and try again."
                            refresh()
                            editing = null
                        } catch (error: Exception) {
                            notice = error.message ?: "Correction failed."
                        } finally { busy = false }
                    }
                }) { Text("Save correction") }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text("Cancel") }
            },
        )
    }

    deleting?.let { fact ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete confirmed memory?") },
            text = { Text("Remove this fact from Zalmoxis's local memory database. " +
                "This does not erase independently retained device or system backups.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val removed = store.deleteFact(
                                MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT, fact.id,
                            )
                            notice = if (removed) "Memory deleted and database absence checked."
                                else "Memory no longer exists in this scope."
                            refresh()
                            deleting = null
                        } catch (error: Exception) {
                            notice = error.message ?: "Deletion failed."
                        } finally { busy = false }
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("Cancel") }
            },
        )
    }
}
