package com.zalmoxis.app

import android.content.Context
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.jsoup.Jsoup

/** Public, same-origin GET navigation, bounded by explicit user permission and a total budget.
 * A credential, if supplied, is scoped to the exact HTTPS host and never persisted. */
internal object ReachBrowserNavigation {
    internal fun sameOrigin(base: String, candidate: String): Boolean {
        if (!GeneralWebResearch.validUrl(base) || !GeneralWebResearch.validUrl(candidate)) return false
        val a=URI(base); val b=URI(candidate)
        return a.host.equals(b.host,true)
    }
    internal fun resolve(base: String, link: String): String? = runCatching {
        val uri=URI(base).resolve(link)
        val clean=uri.toString().substringBefore('#')
        clean.takeIf { sameOrigin(base,it) }
    }.getOrNull()
    internal fun links(base: String,html: String): List<String> =
        Jsoup.parse(html,base).select("a[href],link[rel=next][href]").mapNotNull { resolve(base,it.attr("href")) }
            .filter { it!=base }.distinct().take(12)
    internal fun rankedLinks(base: String,html: String,query: String): List<String> {
        val words=query.lowercase().split(Regex("\\W+")).filter { it.length>=3 }.toSet()
        return Jsoup.parse(html,base).select("a[href],link[rel=next][href]").mapNotNull { element ->
            val url=resolve(base,element.attr("href")) ?: return@mapNotNull null
            val label=(element.text()+" "+url).lowercase()
            val score=words.count { it in label }*2+if(element.attr("rel")=="next") 1 else 0
            if(url==base || score==0) null else url to score
        }.distinctBy { it.first }.sortedByDescending { it.second }.take(6).map { it.first }
    }
    suspend fun investigate(c: Context, start: String, topic: String, bearer: String?=null): List<ResearchResult> = withTimeout(70000L) {
        ReachPolicy.requirePublic(c)
        require(GeneralWebResearch.validUrl(start) && topic.length in 3..160)
        require(bearer==null || (bearer.length in 1..2048 && bearer.none { it.isISOControl() }))
        val pending=ArrayDeque<String>().apply { add(start) }
        val visited=linkedSetOf<String>()
        val results=mutableListOf<ResearchResult>()
        while(pending.isNotEmpty() && visited.size<3) {
            ReachPolicy.requirePublic(c)
            val url=pending.removeFirst()
            if(!sameOrigin(start,url) || !visited.add(url)) continue
            try {
                val bytes=GeneralWebResearch.download(url,bearer)
                val html=bytes.toString(Charsets.UTF_8)
                results.add(ReachOfflineBrowser.renderFetched(c,url,html,bearer))
                rankedLinks(url,html,topic).filter { sameOrigin(start,it) && it !in visited }.forEach { if(it !in pending) pending.add(it) }
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { if(results.isEmpty()) throw e }
        }
        check(results.isNotEmpty())
        results
    }
}
