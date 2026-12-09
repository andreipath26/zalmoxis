package com.zalmoxis.app
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Consolidates identical observed statements without declaring them facts. */
internal object ReachClaimIndex {
    data class Observation(val statement: String,val sourceId: String,val sha: String,val observed: Long)
    data class Group(val statement: String,val observations: List<Observation>,val possibleConflicts: List<String>)
    private val negative = Regex("\\b(?:not|never|no)\\b")
    private fun core(s: String) = negative.replace(s,"").replace(Regex("\\s+")," ").trim()
    internal fun extract(s: KnowledgeSource,text: String): List<Observation> =
        text.take(24000).lowercase().split(Regex("[.!?\\n]+")).map { it.trim().replace(Regex("\\s+")," ") }
            .filter { it.length in 25..300 }.distinct().take(24).map { Observation(it,s.id,s.sha256,s.fetchedAtMillis ?: s.importedAtMillis) }
    internal fun consolidate(rows: List<Observation>): List<Group> {
        val groups = rows.groupBy { it.statement }
        val byCore = groups.keys.groupBy { core(it) }
        return groups.entries.map { (statement,observations) ->
            Group(statement,observations.distinctBy { it.sourceId }.sortedBy { it.observed },
                byCore[core(statement)].orEmpty().filter { it!=statement && negative.containsMatchIn(it)!=negative.containsMatchIn(statement) })
        }.sortedByDescending { it.observations.size }.take(256)
    }
    suspend fun rebuild(c: Context): List<Group> = withContext(Dispatchers.IO) {
        val rows=LocalKnowledgeVault.list(c).filter { it.searchable && !it.draft }.take(64).flatMap { source ->
            LocalKnowledgeVault.readIndexedText(c,source)?.let { extract(source,it) }.orEmpty()
        }
        consolidate(rows)
    }
}
