package com.zalmoxis.app

import android.content.Context
import java.net.URI
import org.json.JSONObject

/** Optional, explicitly configured read-only relay. Never uses browser sessions on Android. */
internal object ReachRemote {
    private fun prefs(c: Context) = c.getSharedPreferences("reach_remote",Context.MODE_PRIVATE)
    private const val SECRET = "reach_remote_token"
    fun origin(c: Context) = prefs(c).getString("origin","").orEmpty()
    fun enabled(c: Context) = origin(c).isNotBlank()
    fun configure(c: Context, origin: String, token: String) {
        val u = URI(origin.trim().trimEnd('/'))
        require(GeneralWebResearch.validUrl(u.toString()) && u.rawPath.orEmpty().isEmpty() && u.rawQuery == null)
        require(token.length in 32..256 && token.all { it.isLetterOrDigit() || it in "-_" })
        com.zalmoxis.app.security.LocalSecretsVault(c).putSecret(SECRET,token)
        prefs(c).edit().putString("origin",u.toString()).apply()
    }
    fun clear(c: Context) {
        prefs(c).edit().clear().apply()
        com.zalmoxis.app.security.LocalSecretsVault(c).deleteSecret(SECRET)
    }
    internal fun videoId(raw: String): String? {
        val u = runCatching { URI(raw) }.getOrNull() ?: return null
        if (!GeneralWebResearch.validUrl(raw)) return null
        val h = u.host.lowercase()
        val id = when {
            h == "youtu.be" -> u.path.removePrefix("/")
            h in setOf("www.youtube.com","youtube.com","m.youtube.com") && u.path == "/watch" ->
                u.rawQuery.orEmpty().split("&").firstOrNull { it.startsWith("v=") }?.substringAfter("=")
            else -> null
        }
        return id?.takeIf { Regex("[A-Za-z0-9_-]{11}").matches(it) }
    }
    private suspend fun call(c: Context, channel: String, action: String, query: String): JSONObject {
        val origin = origin(c)
        require(origin.isNotBlank()) { "Optional Agent Reach relay is not configured" }
        val token = requireNotNull(com.zalmoxis.app.security.LocalSecretsVault(c).getSecret(SECRET))
        val url = origin+"/v1/research?channel="+GeneralWebResearch.encode(channel)+"&action="+GeneralWebResearch.encode(action)+"&q="+GeneralWebResearch.encode(query)
        val data = JSONObject(GeneralWebResearch.download(url,token).toString(Charsets.UTF_8))
        check(data.optBoolean("ok")) { "Agent Reach reported an unavailable connector" }
        return data
    }
    suspend fun search(c: Context, channel: String, query: String): List<ResearchSearchHit> {
        require(channel in setOf("web","github","youtube","reddit","bilibili","v2ex"))
        require(query.trim().length in 3..160)
        val items = call(c,channel,"search",query).optJSONArray("items") ?: return emptyList()
        return (0 until minOf(items.length(),8)).mapNotNull { i ->
            val x = items.optJSONObject(i) ?: return@mapNotNull null
            val url = x.optString("url")
            if (!GeneralWebResearch.validUrl(url)) return@mapNotNull null
            ResearchSearchHit(x.optString("title").take(160),url,x.optString("text").take(700),0,x.optString("published_at").take(80),"reach-"+channel)
        }
    }
    suspend fun subtitle(c: Context, url: String): ResearchResult {
        val id = requireNotNull(videoId(url))
        val canonical = "https://www.youtube.com/watch?v="+id
        val data = call(c,"youtube","subtitle",id)
        val x = requireNotNull(data.optJSONArray("items")?.optJSONObject(0))
        val text = x.optString("text")
        require(text.isNotBlank()) { "No public captions returned" }
        val clean = com.zalmoxis.app.expansion.PromptInjectionSanitizer.sanitizeUntrustedText(text)
        return ResearchResult("agent-reach-youtube-subtitle",url,canonical,x.optString("title").take(140),clean.take(16000),
            System.currentTimeMillis(),ReachPersistence.hash(text),text.toByteArray().size,clean.length>16000)
    }
}
