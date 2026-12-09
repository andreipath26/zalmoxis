package com.zalmoxis.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A single bounded, resumable investigation. Stores only the public query and search records. */
internal object ReachCheckpoint {
    data class State(val topic: String,val depth: ReachDepth,val pending: List<String>,val done: List<String>,val hits: List<ResearchSearchHit>,val multilingual: Boolean)
    private fun prefs(c: Context) = c.getSharedPreferences("reach_checkpoint_v1",Context.MODE_PRIVATE)
    fun load(c: Context): State? = runCatching {
        val raw = prefs(c).getString("state",null) ?: return null
        val x = JSONObject(raw)
        if (System.currentTimeMillis()-x.getLong("time")>86400000L) return null
        fun strings(key: String): List<String> {
            val a = x.getJSONArray(key)
            return (0 until minOf(a.length(),6)).map { a.getString(it) }.filter { it.length in 3..160 }
        }
        State(x.getString("topic"),ReachDepth.valueOf(x.getString("depth")),strings("pending"),strings("done"),
            ReachPersistence.decode(x.getString("hits")),x.optBoolean("multilingual"))
    }.getOrNull()
    fun save(c: Context, state: State) {
        val x = JSONObject().put("time",System.currentTimeMillis()).put("topic",state.topic).put("depth",state.depth.name)
            .put("pending",JSONArray(state.pending)).put("done",JSONArray(state.done))
            .put("hits",ReachPersistence.encode(state.hits)).put("multilingual",state.multilingual)
        prefs(c).edit().putString("state",x.toString()).apply()
    }
    fun clear(c: Context) { prefs(c).edit().clear().apply() }
}
