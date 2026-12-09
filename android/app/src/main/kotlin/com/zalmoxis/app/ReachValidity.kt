package com.zalmoxis.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** User annotations distinguish validity intervals from observation dates. Append-only corrections. */
internal object ReachValidity {
    data class Revision(val from: Long?,val until: Long?,val note: String,val recorded: Long)
    private fun prefs(c: Context)=c.getSharedPreferences("reach_validity_v1",Context.MODE_PRIVATE)
    private fun key(sourceId: String,statement: String)="revision_"+sourceId+"_"+ReachPersistence.hash(statement)
    fun removeSource(c: Context,sourceId: String) {
        val p=prefs(c); val edit=p.edit()
        p.all.keys.filter { it.startsWith("revision_"+sourceId+"_") }.forEach { edit.remove(it) }
        edit.apply()
    }
    internal fun parseDate(text: String): Long? {
        if(text.isBlank()) return null
        return java.time.LocalDate.parse(text.trim()).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    fun history(c: Context,sourceId: String,statement: String): List<Revision> = runCatching {
        val a=JSONArray(prefs(c).getString(key(sourceId,statement),"[]"))
        (0 until minOf(a.length(),32)).map { i ->
            val x=a.getJSONObject(i)
            Revision(x.optLong("from").takeIf { it>0 },x.optLong("until").takeIf { it>0 },x.getString("note"),x.getLong("recorded"))
        }
    }.getOrDefault(emptyList())
    @Synchronized fun append(c: Context,sourceId: String,statement: String,from: Long?,until: Long?,note: String) {
        require(note.isNotBlank() && note.length<=500)
        require(from==null || until==null || from<=until)
        require(statement.length in 1..300)
        require(LocalKnowledgeVault.list(c).any { it.id==sourceId })
        val rows=history(c,sourceId,statement)
        require(rows.size<32)
        val a=JSONArray()
        (rows+Revision(from,until,note,System.currentTimeMillis())).forEach { x ->
            a.put(JSONObject().put("from",x.from).put("until",x.until).put("note",x.note).put("recorded",x.recorded))
        }
        prefs(c).edit().putString(key(sourceId,statement),a.toString()).apply()
    }
    internal fun validAt(r: Revision,time: Long): Boolean =
        (r.from==null || time>=r.from) && (r.until==null || time<=r.until)
}
