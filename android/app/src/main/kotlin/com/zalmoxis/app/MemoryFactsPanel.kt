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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Explicit-user memory, not LLM-inferred memory.
 * Uses a fixed owner/personal scope until identity onboarding is implemented.
 */
/** Portable JSON matches the existing fact-only import contract; tasks/rules are excluded explicitly. */
private fun quotePortableJson(value: String): String = buildString {
    append('"')
    value.forEach { char ->
        when (char.code) {
            0x22 -> { append(0x5c.toChar()); append('"') }
            0x5c -> { append(0x5c.toChar()); append(0x5c.toChar()) }
            0x08 -> { append(0x5c.toChar()); append('b') }
            0x0c -> { append(0x5c.toChar()); append('f') }
            0x0a -> { append(0x5c.toChar()); append('n') }
            0x0d -> { append(0x5c.toChar()); append('r') }
            0x09 -> { append(0x5c.toChar()); append('t') }
            else -> if (char.code < 0x20) {
                append(0x5c.toChar())
                append('u')
                append(char.code.toString(16).padStart(4, '0'))
            } else append(char)
        }
    }
    append('"')
}

internal fun memoryFactsExportJson(facts: List<MemoryFact>, exportedAtMillis: Long): String = buildString {
    append("{\"format\":\"zalmoxis-portable-export-v1\",\"exported_at_ms\":")
    append(exportedAtMillis)
    append(",\"facts\":[")
    facts.forEachIndexed { index, fact ->
        if (index > 0) append(',')
        append("{\"id\":").append(quotePortableJson(fact.id))
        append(",\"text\":").append(quotePortableJson(fact.text))
        append(",\"source_type\":").append(quotePortableJson(fact.sourceType))
        append(",\"source_ref\":").append(quotePortableJson(fact.sourceRef.orEmpty()))
        append(",\"revision\":").append(fact.revision)
        append(",\"created_at\":").append(fact.createdAt)
        append(",\"modified_at\":").append(fact.modifiedAt)
        append('}')
    }
    append("]}")
}

@Composable
internal fun MemoryFactsPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { LocalMemoryCore(context) }
    var facts by remember { mutableStateOf(emptyList<MemoryFact>()) }
    var constraints by remember { mutableStateOf(emptyList<MemoryNode>()) }
    var historicalNodes by remember { mutableStateOf(emptyList<MemoryNode>()) }
    var conflicts by remember { mutableStateOf(emptyList<Pair<MemoryConflict, MemoryNode>>()) }
    var saveAsRule by rememberSaveable { mutableStateOf(false) }
    var showHistorical by rememberSaveable { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var draft by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<MemoryFact?>(null) }
    var editText by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<MemoryFact?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var pendingExportJson by remember { mutableStateOf("") }

    val exportFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { output ->
                        output.write(pendingExportJson.toByteArray(Charsets.UTF_8))
                    }
                }
                notice = "Exported confirmed memory facts to the selected file. Strict rules and commitments are not included."
            } catch (error: Exception) {
                notice = error.message ?: "Could not export memory facts."
            }
        }
    }
    val importFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val json = withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= 2 * 1024 * 1024) { "Memory import file exceeds the 2 MB limit." }
                            output.write(buffer, 0, count)
                        }
                        output.toString("UTF-8")
                    }
                }
                importJsonText = json
                showImportDialog = true
                notice = "Review the selected local JSON before importing facts."
            } catch (error: Exception) {
                notice = error.message ?: "Could not read the selected memory file."
            }
        }
    }

    suspend fun refresh() {
        facts = store.listFacts(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT)
        constraints = store.listNodes(
            MemoryScopePolicy.PERSONAL_USER,
            MemoryScopePolicy.PERSONAL_CLIENT,
            layer = MemoryLayer.INSTRUCTION_CONSTRAINT,
            status = "active",
            limit = 50,
        )
        historicalNodes = store.listHistoricalNodes(
            MemoryScopePolicy.PERSONAL_USER,
            MemoryScopePolicy.PERSONAL_CLIENT,
            limit = 30,
        )
        conflicts = store.listConflicts(
            MemoryScopePolicy.PERSONAL_USER,
            MemoryScopePolicy.PERSONAL_CLIENT,
        )
    }
    LaunchedEffect(store) { runCatching { refresh() } }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("My confirmed memories", style = MaterialTheme.typography.titleMedium)
        Text(
            "Store facts or strict instruction rules you explicitly choose to remember. " +
                "Corrections preserve historical supersession and conflicts are quarantined for review.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.FilterChip(
                selected = !saveAsRule,
                onClick = { saveAsRule = false },
                label = { Text("Confirmed fact") },
            )
            androidx.compose.material3.FilterChip(
                selected = saveAsRule,
                onClick = { saveAsRule = true },
                label = { Text("Strict rule (${constraints.size})") },
            )
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it.take(4000) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (saveAsRule) "A strict rule to enforce" else "A fact to remember") },
            minLines = 2,
            maxLines = 4,
            enabled = !busy,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy && draft.isNotBlank(), onClick = {
                scope.launch {
                    busy = true
                    try {
                        if (saveAsRule) {
                            store.saveNode(
                                layer = MemoryLayer.INSTRUCTION_CONSTRAINT,
                                userId = MemoryScopePolicy.PERSONAL_USER,
                                clientId = MemoryScopePolicy.PERSONAL_CLIENT,
                                content = draft,
                                sourceType = "explicit_user",
                                sourceUri = "instruction-rule",
                            )
                            notice = "Strict instruction rule saved locally."
                        } else {
                            val (_, conflict) = store.saveFactWithConflictCheck(
                                MemoryScopePolicy.PERSONAL_USER,
                                MemoryScopePolicy.PERSONAL_CLIENT,
                                draft,
                            )
                            notice = if (conflict != null) {
                                "Conflict detected and quarantined: ${conflict.conflictReason}"
                            } else {
                                "Confirmed memory saved locally with float32 embedding."
                            }
                        }
                        draft = ""
                        refresh()
                    } catch (error: Exception) {
                        notice = error.message ?: "Memory could not be saved."
                    } finally { busy = false }
                }
            }) { Text(if (saveAsRule) "Save strict rule" else "Save memory") }

            androidx.compose.material3.OutlinedButton(
                enabled = !busy,
                onClick = {
                    pendingExportJson = memoryFactsExportJson(facts, System.currentTimeMillis())
                    exportFilePicker.launch("zalmoxis-memory-facts.json")
                },
            ) { Text("Export facts") }

            TextButton(enabled = !busy, onClick = {
                importFilePicker.launch(arrayOf("application/json"))
            }) { Text("Import file") }
            TextButton(enabled = !busy, onClick = {
                importJsonText = ""
                showImportDialog = true
            }) { Text("Paste JSON") }
        }
        Text(
            "Portable file import/export covers confirmed memory facts only; strict rules and commitments remain in their current stores.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (notice.isNotBlank()) {
            Text(notice, style = MaterialTheme.typography.bodySmall)
        }

        if (conflicts.isNotEmpty()) {
            Text("Quarantined conflicts (${conflicts.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
            conflicts.forEach { (conflict, existingNode) ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Reason: ${conflict.conflictReason}", style = MaterialTheme.typography.labelMedium)
                        Text("Existing: ${existingNode.content}", style = MaterialTheme.typography.bodySmall)
                        Text("Candidate: ${conflict.candidateContent}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(enabled = !busy, onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        store.resolveConflictConfirmNew(
                                            MemoryScopePolicy.PERSONAL_USER,
                                            MemoryScopePolicy.PERSONAL_CLIENT,
                                            conflict.id,
                                        )
                                        refresh()
                                        notice = "Replaced with new fact; previous version marked historical."
                                    } finally { busy = false }
                                }
                            }) { Text("Use new") }
                            TextButton(enabled = !busy, onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        store.resolveConflictRetainOld(
                                            MemoryScopePolicy.PERSONAL_USER,
                                            MemoryScopePolicy.PERSONAL_CLIENT,
                                            conflict.id,
                                        )
                                        refresh()
                                        notice = "Retained existing fact."
                                    } finally { busy = false }
                                }
                            }) { Text("Keep existing") }
                        }
                    }
                }
            }
        }

        if (constraints.isNotEmpty()) {
            Text("${constraints.size} strict instruction rule(s)", style = MaterialTheme.typography.labelMedium)
            constraints.forEach { rule ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("RULE: ${rule.content}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(enabled = !busy, onClick = {
                            scope.launch {
                                store.hardDeleteNodeWithCertificate(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT, rule.id)
                                refresh()
                                notice = "Rule deleted with certificate."
                            }
                        }) { Text("Delete") }
                    }
                }
            }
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

        if (historicalNodes.isNotEmpty()) {
            TextButton(onClick = { showHistorical = !showHistorical }) {
                Text(if (showHistorical) "Hide historical (${historicalNodes.size})" else "Show historical supersessions (${historicalNodes.size})")
            }
            if (showHistorical) {
                historicalNodes.forEach { old ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("HISTORICAL (rev ${old.revision}): ${old.content}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Superseded by ${old.supersededBy?.take(8) ?: "newer"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import portable memory JSON") },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("Paste or review zalmoxis-portable-export-v1 facts") },
                    minLines = 4,
                    maxLines = 8,
                )
            },
            confirmButton = {
                TextButton(enabled = !busy && importJsonText.isNotBlank(), onClick = {
                    scope.launch {
                        busy = true
                        try {
                            val count = store.importPortableMemoryJson(
                                MemoryScopePolicy.PERSONAL_USER,
                                MemoryScopePolicy.PERSONAL_CLIENT,
                                importJsonText,
                            )
                            importJsonText = ""
                            showImportDialog = false
                            refresh()
                            notice = "Imported $count memory item(s) with float32 embeddings."
                        } catch (error: Exception) {
                            notice = error.message ?: "Import failed."
                        } finally { busy = false }
                    }
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            },
        )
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
