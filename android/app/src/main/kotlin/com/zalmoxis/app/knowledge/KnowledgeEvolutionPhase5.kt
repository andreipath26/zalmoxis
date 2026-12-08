package com.zalmoxis.app.knowledge

import com.zalmoxis.app.MemoryNode
import com.zalmoxis.app.security.SubAgentDivergenceMonitor
import com.zalmoxis.app.skills.SkillPersona

/**
 * Phase 5: Knowledge Evolution Parity
 * - Memory Tree (hierarchical openhuman pattern)
 * - Temporal Knowledge Graph & Graph Exploration
 * - Derived Personas (Viv Vision) bounded by SubAgentDivergenceMonitor
 * - Affective Emotional Continuity
 * - Contradiction & Staleness Detection
 * - Markdown Wiki Archive (ai-memory pattern) & Generative HTML Artifact
 */

data class KnowledgeGraphEdge(
    val sourceNodeId: String,
    val targetNodeId: String,
    val relationType: String = "related_to",
)

data class MemoryTreeNode(
    val id: String,
    val label: String,
    val depth: Int,
    val children: List<MemoryTreeNode> = emptyList(),
)

object MemoryTreeBuilder {
    fun buildTree(concepts: List<KnowledgeConcept>): MemoryTreeNode {
        val grouped = concepts.groupBy { concept ->
            val firstWord = concept.title.trim().split(Regex("\\s+")).firstOrNull()?.lowercase() ?: "general"
            if (firstWord.length >= 3) firstWord.replaceFirstChar { it.uppercase() } else "General"
        }
        val branchNodes = grouped.entries.sortedBy { it.key }.map { (branch, items) ->
            MemoryTreeNode(
                id = "branch-$branch",
                label = "$branch (${items.size})",
                depth = 1,
                children = items.map { c ->
                    MemoryTreeNode(
                        id = c.id,
                        label = "${c.title} (v${c.version}, ${c.linkedSourceSha256s.size} sources)",
                        depth = 2,
                    )
                },
            )
        }
        return MemoryTreeNode(
            id = "root",
            label = "Knowledge Memory Tree (${concepts.size} concepts)",
            depth = 0,
            children = branchNodes,
        )
    }
}

object KnowledgeGraphExplorer {
    fun findRelatedConcepts(
        target: KnowledgeConcept,
        allConcepts: List<KnowledgeConcept>,
    ): List<KnowledgeConcept> {
        val targetShas = target.linkedSourceSha256s.toSet()
        val targetTokens = target.title.lowercase().split(Regex("\\W+")).filter { it.length > 3 }.toSet()
        return allConcepts.filter { other ->
            other.id != target.id && (
                other.linkedSourceSha256s.any { it in targetShas } ||
                    other.title.lowercase().split(Regex("\\W+")).any { it in targetTokens }
                )
        }
    }

    internal fun filterTemporalNodes(nodes: List<MemoryNode>, asOfEpochMillis: Long): List<MemoryNode> {
        return nodes.filter { it.createdAt <= asOfEpochMillis }
    }

    fun traverseNeighbors(startNodeId: String, edges: List<KnowledgeGraphEdge>): Set<String> {
        val neighbors = mutableSetOf<String>()
        for (e in edges) {
            if (e.sourceNodeId == startNodeId) neighbors.add(e.targetNodeId)
            if (e.targetNodeId == startNodeId) neighbors.add(e.sourceNodeId)
        }
        return neighbors
    }
}

object DerivedPersonaGenerator {
    fun deriveBoundedPersona(
        parent: SkillPersona,
        derivedName: String,
        requestedCapabilities: Set<String>,
        roleDescription: String,
    ): SkillPersona {
        // Viv Vision pattern: derived persona can NEVER exceed parent's allowedCapabilities
        val bounded = requestedCapabilities.intersect(parent.allowedCapabilities)
        val rejected = requestedCapabilities - parent.allowedCapabilities
        for (cap in rejected) {
            SubAgentDivergenceMonitor.checkAndEnforceBoundary(
                subAgentId = derivedName,
                allowedCapabilities = parent.allowedCapabilities,
                attemptedCapability = cap,
            )
        }
        return SkillPersona(
            name = derivedName,
            roleDescription = roleDescription,
            allowedCapabilities = bounded,
            systemPromptConstraint = "${parent.systemPromptConstraint} Bounded sub-persona derived from ${parent.name}.",
        )
    }
}

enum class AffectiveTone(val label: String, val salienceBoost: Double) {
    URGENT_STRESSED("Urgent / Stressed", 0.25),
    CELEBRATORY("Positive / Milestone", 0.15),
    NEUTRAL("Neutral", 0.0),
}

object AffectiveContinuityTracker {
    private val STRESS_WORDS = setOf("urgent", "asap", "critical", "worried", "overdue", "blocked", "emergency")
    private val POSITIVE_WORDS = setOf("shipped", "completed", "approved", "great", "milestone", "resolved", "celebrate")

    fun assessTone(text: String): AffectiveTone {
        val tokens = text.lowercase().split(Regex("\\W+")).toSet()
        return when {
            tokens.any { it in STRESS_WORDS } -> AffectiveTone.URGENT_STRESSED
            tokens.any { it in POSITIVE_WORDS } -> AffectiveTone.CELEBRATORY
            else -> AffectiveTone.NEUTRAL
        }
    }

    fun weightConfidence(text: String, baseConfidence: Double): Double {
        val tone = assessTone(text)
        return (baseConfidence + tone.salienceBoost).coerceIn(0.0, 1.0)
    }
}

object StalenessAndContradictionDetector {
    fun scan(
        concepts: List<KnowledgeConcept>,
        nowMillis: Long = System.currentTimeMillis(),
        staleDays: Long = 30L,
    ): List<KnowledgeLintIssue> {
        val issues = KnowledgeLinter.lintConcepts(concepts).toMutableList()
        val staleCutoffMs = nowMillis - (staleDays * 86_400_000L)
        for (c in concepts) {
            if (c.lastUpdatedMillis < staleCutoffMs) {
                issues.add(
                    KnowledgeLintIssue(
                        severity = "WARNING",
                        conceptId = c.id,
                        description = "Concept '${c.title}' has not been reviewed in >$staleDays days (stale).",
                    )
                )
            }
        }
        // Detect duplicate titles with different summaries
        val byTitle = concepts.groupBy { it.title.trim().lowercase() }
        for ((_, group) in byTitle) {
            if (group.size > 1) {
                issues.add(
                    KnowledgeLintIssue(
                        severity = "ERROR",
                        conceptId = group.first().id,
                        description = "Duplicate/conflicting concept pages for '${group.first().title}' (${group.size} entries).",
                    )
                )
            }
        }
        return issues
    }
}

object AiMemoryMarkdownExporter {
    fun exportMarkdownArchive(concepts: List<KnowledgeConcept>): String {
        return buildString {
            appendLine("# Zalmoxis Knowledge Wiki Archive (Markdown-backed)")
            appendLine()
            for (c in concepts) {
                appendLine("## ${c.title} (v${c.version})")
                appendLine("- ID: `${c.id}`")
                appendLine("- Linked sources: ${c.linkedSourceSha256s.joinToString(", ").ifBlank { "none" }}")
                appendLine()
                appendLine(c.summary)
                appendLine()
                appendLine("---")
                appendLine()
            }
        }
    }
}

object GenerativeUiArtifactBuilder {
    fun buildKnowledgeHtml(
        concepts: List<KnowledgeConcept>,
        lintIssues: List<KnowledgeLintIssue>,
    ): String {
        val escapedItems = concepts.joinToString("\n") { c ->
            "<li><strong>${escapeHtml(c.title)}</strong> (v${c.version}) — ${escapeHtml(c.summary.take(160))}</li>"
        }
        val escapedLint = lintIssues.joinToString("\n") { issue ->
            "<li>[${escapeHtml(issue.severity)}] ${escapeHtml(issue.description)}</li>"
        }
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head><meta charset="utf-8"><title>Zalmoxis Knowledge Graph Report</title>
            <style>body{font-family:sans-serif;background:#0f1419;color:#e6edf3;padding:24px;}h1,h2{color:#58a6ff;}li{margin:6px 0;}</style>
            </head>
            <body>
              <h1>Zalmoxis Knowledge Evolution Report</h1>
              <p>Concepts: ${concepts.size} · Lint issues: ${lintIssues.size}</p>
              <h2>Knowledge Pages</h2>
              <ul>$escapedItems</ul>
              <h2>Lint &amp; Staleness</h2>
              <ul>${escapedLint.ifBlank { "<li>No issues detected.</li>" }}</ul>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
