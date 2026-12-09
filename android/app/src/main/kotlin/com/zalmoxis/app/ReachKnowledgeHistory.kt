package com.zalmoxis.app

import android.content.Context
import org.json.JSONObject
import org.json.JSONArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** User-selected active version; original evidence remains immutable. */
internal object ReachKnowledgeHistory {
    private fun prefs(c: Context) = c.getSharedPreferences("reach_knowledge_history",Context.MODE_PRIVATE)
    private fun key(url: String) = "active_"+ReachPersistence.hash(url)
    fun select(c: Context, source: KnowledgeSource) {
        val url = requireNotNull(source.originUrl)
        require(LocalKnowledgeVault.list(c).any { it.id==source.id && it.originUrl==url })
        prefs(c).edit().putString(key(url),source.id).apply()
    }
    fun reset(c: Context,url: String) { prefs(c).edit().remove(key(url)).apply() }
    fun active(c: Context, sources: List<KnowledgeSource>): List<KnowledgeSource> {
        val groups = sources.filter { it.originUrl!=null }.groupBy { it.originUrl!! }
        val selected = groups.values.mapNotNull { versions ->
            val url = versions.first().originUrl!!
            val id = prefs(c).getString(key(url),null)
            versions.firstOrNull { it.id==id } ?: versions.maxByOrNull { it.fetchedAtMillis ?: it.importedAtMillis }
        }
        return (sources.filter { it.originUrl==null }+selected).sortedByDescending { it.importedAtMillis }
    }
    internal data class Mention(val label: String,val sourceId: String,val sha: String,val observed: Long)
    internal fun mentions(source: KnowledgeSource,text: String): List<Mention> =
        Regex("\\b(?:[A-Z][a-z]{2,}(?:\\s+[A-Z][a-z]{2,}){1,3}|[A-Z]{3,8})\\b")
            .findAll(text.take(24000)).map { it.value }.distinct().take(32)
            .map { Mention(it,source.id,source.sha256,source.fetchedAtMillis ?: source.importedAtMillis) }.toList()

    /** Materialized mention index. Rebuild only from extant source documents, with source digest checks. */
    suspend fun rebuild(c: Context): List<Mention> = withContext(Dispatchers.IO) {
        val rows = LocalKnowledgeVault.list(c).filter { it.searchable }.take(128).flatMap { source ->
            LocalKnowledgeVault.readIndexedText(c,source)?.let { mentions(source,it) }.orEmpty()
        }
        val array = JSONArray()
        rows.forEach { array.put(JSONObject().put("label",it.label).put("source",it.sourceId).put("sha",it.sha).put("observed",it.observed)) }
        prefs(c).edit().putString("mentions",array.toString()).apply()
        rows
    }
    fun invalidate(c: Context) { prefs(c).edit().remove("mentions").apply() }
    fun load(c: Context): List<Mention> = runCatching {
        val current = LocalKnowledgeVault.list(c).associateBy { it.id }
        val arr = JSONArray(prefs(c).getString("mentions","[]"))
        (0 until minOf(arr.length(),4096)).mapNotNull { i ->
            val row=arr.getJSONObject(i)
            val id=row.getString("source")
            val sha=row.getString("sha")
            if(current[id]?.sha256!=sha) null else Mention(row.getString("label"),id,sha,row.getLong("observed"))
        }
    }.getOrDefault(emptyList())
}
