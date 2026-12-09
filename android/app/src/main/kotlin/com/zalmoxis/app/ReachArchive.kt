package com.zalmoxis.app
import android.content.Context
import org.json.JSONObject
import java.net.URI

internal object ReachArchive {
    internal fun snapshotUrl(raw: String): String? {
        val x = runCatching { URI(raw) }.getOrNull() ?: return null
        if (x.host != "web.archive.org" || x.userInfo != null || x.port !in listOf(-1,443)) return null
        val path = x.rawPath.orEmpty()
        if (!Regex("^/web/\\d{14}(?:id_)?/https?://.+").matches(path)) return null
        val normalized = "https://web.archive.org"+path.replace(Regex("^/web/(\\d{14})(?:id_)?/"),"/web/$1id_/")+
            (x.rawQuery?.let { "?"+it } ?: "")
        return normalized.takeIf { GeneralWebResearch.validUrl(it) }
    }
    suspend fun retrieve(c: Context,target: String,date: String): ResearchResult {
        ReachPolicy.requirePublic(c)
        require(GeneralWebResearch.validUrl(target) && date.matches(Regex("\\d{8}")))
        val endpoint = "https://archive.org/wayback/available?url="+GeneralWebResearch.encode(target)+"&timestamp="+date
        val x = JSONObject(GeneralWebResearch.download(endpoint).toString(Charsets.UTF_8))
        val hit = requireNotNull(x.optJSONObject("archived_snapshots")?.optJSONObject("closest")) { "No archived snapshot found." }
        check(hit.optBoolean("available"))
        val url = requireNotNull(snapshotUrl(hit.optString("url"))) { "Unsupported archive URL." }
        return GeneralWebResearch.fetch(url,c).copy(adapter="wayback-snapshot",requestedUrl=target,canonicalUrl=url)
    }
}
