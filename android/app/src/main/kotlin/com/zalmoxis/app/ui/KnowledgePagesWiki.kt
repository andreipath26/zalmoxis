package com.zalmoxis.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
 * Minimalist flat list with 1.dp dividers and ModalBottomSheet for concept inspection & synthesis.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgePagesWiki(
    concepts: List<KnowledgeConcept>,
    onConceptSelected: (KnowledgeConcept) -> Unit,
    onConsolidateRequested: (KnowledgeConcept, String) -> Unit,
    modifier: Modifier = Modifier,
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
        Text("Knowledge Pages", style = MaterialTheme.typography.titleLarge)
        Text(
            "Synthesized concepts linked to verified local sources with temporal freshness.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search concepts and pages") },
            shape = RoundedCornerShape(24.dp),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            "${filteredConcepts.size} concept pages",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        filteredConcepts.forEach { concept ->
            val staleness = KnowledgeEvolutionEngine.evaluateStaleness(concept)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        selectedConcept = concept
                        onConceptSelected(concept)
                    }
                    .padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = concept.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (staleness.isStale) "Stale (${staleness.ageDays}d)" else "Fresh (${staleness.ageDays}d)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (staleness.isStale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = concept.summary.take(150) + if (concept.summary.length > 150) "…" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Revision ${concept.version} · ${concept.linkedSourceSha256s.size} linked sources",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
    }

    selectedConcept?.let { concept ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedConcept = null },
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
                Text(concept.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    "Version ${concept.version} · ${concept.linkedSourceSha256s.size} linked source(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Text(concept.summary, style = MaterialTheme.typography.bodyLarge)

                if (concept.linkedSourceSha256s.isNotEmpty()) {
                    Text(
                        "Linked Source Hashes",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    concept.linkedSourceSha256s.forEach { sha ->
                        Text(
                            "• $sha",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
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
                            selectedConcept = null
                        }
                    },
                    enabled = updateDraft.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Consolidate Update")
                }
            }
        }
    }
}
