package com.zalmoxis.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zalmoxis.app.knowledge.KnowledgeConcept
import com.zalmoxis.app.knowledge.KnowledgeEvolutionEngine

/**
 * Phase 5: Local Knowledge Workspace LLM Wiki & Knowledge Pages
 * Inspectable concept evolution, markdown wiki pages, and source links.
 */
@Composable
fun KnowledgePagesWiki(
    concepts: List<KnowledgeConcept>,
    onConceptSelected: (KnowledgeConcept) -> Unit,
    onConsolidateRequested: (KnowledgeConcept, String) -> Unit,
    modifier: Modifier = Modifier,
    sourceNamesBySha: Map<String, String> = emptyMap(),
    onSourceSelected: (String) -> Unit = {},
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedConcept by remember { mutableStateOf<KnowledgeConcept?>(null) }
    var updateDraft by remember { mutableStateOf("") }

    val filteredConcepts = concepts.filter {
        it.title.contains(searchQuery, ignoreCase = true) ||
            it.summary.contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Local Knowledge Pages (LLM Wiki)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Evolving concepts link to local sources by their content hashes. " +
                "Inspect revisions and open attached sources; source links preserve provenance, not verification.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search concepts and pages") },
            modifier = Modifier.fillMaxWidth(),
        )

        if (selectedConcept == null) {
            Text("${filteredConcepts.size} Concept Pages", style = MaterialTheme.typography.labelMedium)
            filteredConcepts.forEach { concept ->
                val staleness = KnowledgeEvolutionEngine.evaluateStaleness(concept)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedConcept = concept; onConceptSelected(concept) },
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(concept.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (staleness.isStale) "Stale (${staleness.ageDays}d)" else "Fresh (${staleness.ageDays}d)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (staleness.isStale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(concept.summary.take(150) + "...", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Revision ${concept.version} · ${concept.linkedSourceSha256s.size} linked sources",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            val concept = selectedConcept ?: return@Column
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(concept.title, style = MaterialTheme.typography.titleMedium)
                        Button(onClick = { selectedConcept = null }) { Text("Close") }
                    }
                    Text("Version ${concept.version}", style = MaterialTheme.typography.labelSmall)
                    Text(concept.summary, style = MaterialTheme.typography.bodyMedium)

                    Text("Linked Source Hashes:", style = MaterialTheme.typography.labelSmall)
                    concept.linkedSourceSha256s.forEach { sha ->
                        val sourceName = sourceNamesBySha[sha]
                        if (sourceName != null) {
                            Button(onClick = { onSourceSelected(sha) }) {
                                Text("$sourceName · $sha", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Text("Source no longer in library · $sha", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    OutlinedTextField(
                        value = updateDraft,
                        onValueChange = { updateDraft = it },
                        label = { Text("Add update / synthesis draft") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            if (updateDraft.isNotBlank()) {
                                onConsolidateRequested(concept, updateDraft)
                                updateDraft = ""
                            }
                        },
                        enabled = updateDraft.isNotBlank(),
                    ) {
                        Text("Consolidate Update")
                    }
                }
            }
        }
    }
}
