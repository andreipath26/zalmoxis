package com.zalmoxis.app

import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import com.zalmoxis.app.proactive.AgentReachObserver

/** Ordered native adapters. All network access uses the bounded, public-only research transport. */
internal object ReachChannels {
    internal data class Adapter(val id: String, val url: (String)->String, val parse: (String)->List<ResearchSearchHit>)
    internal fun parseFeed(xml: String): List<ResearchSearchHit> {
        val doc = Jsoup.parse(xml,"",Parser.xmlParser())
        return doc.select("item, entry").mapNotNull { item ->
            val link = item.selectFirst("link") ?: return@mapNotNull null
            val url = link.attr("href").ifBlank { link.text() }.trim()
            val title = item.selectFirst("title")?.text().orEmpty().take(160)
            if (!GeneralWebResearch.validUrl(url) || title.isBlank()) return@mapNotNull null
            ResearchSearchHit(title,url,Jsoup.parse(item.selectFirst("description, summary")?.text().orEmpty()).text().take(700),0,
                item.selectFirst("pubDate, published, updated")?.text().orEmpty().take(80),"feed")
        }.distinctBy { it.url }.take(8)
    }
    private fun webSite(q: String, host: String) =
        "https://html.duckduckgo.com/html/?q="+GeneralWebResearch.encode("site:"+host+" "+q)
    private fun site(id: String, host: String) = Adapter(id,{q -> webSite(q,host)}, { body ->
        GeneralWebResearch.parseWeb(body).filter { hit ->
            val h = URI(hit.url).host.orEmpty().lowercase()
            h == host || h.endsWith("."+host)
        }.map { it.copy(sourceKind=id) }
    })
    private val news = Adapter("news",{q -> "https://news.google.com/rss/search?q="+GeneralWebResearch.encode(q)},::parseFeed)
    private val reddit = site("reddit","reddit.com")
    private val youtube = site("youtube","youtube.com")
    private val github = site("github","github.com")
    private val arxiv = Adapter("arxiv",{q -> "https://export.arxiv.org/api/query?search_query="+GeneralWebResearch.encode("all:"+q)+"&max_results=5"},::parseFeed)
    private val pubmed = site("pubmed","pubmed.ncbi.nlm.nih.gov")
    private val crossref = Adapter("crossref",{q -> "https://api.crossref.org/works?rows=5&query="+GeneralWebResearch.encode(q)},::parseCrossref)
    private val gitlab = site("gitlab","gitlab.com")
    private val stackoverflow = site("stackoverflow","stackoverflow.com")
    private val legislation = site("legislation","eur-lex.europa.eu")
    private val data = site("public-data","data.gouv.fr")
    internal fun parseCrossref(raw: String): List<ResearchSearchHit> {
        val rows = org.json.JSONObject(raw).optJSONObject("message")?.optJSONArray("items") ?: return emptyList()
        return (0 until minOf(rows.length(),5)).mapNotNull { i ->
            val x = rows.optJSONObject(i) ?: return@mapNotNull null
            val doi = x.optString("DOI")
            val title = x.optJSONArray("title")?.optString(0).orEmpty().take(160)
            val url = "https://doi.org/"+doi
            if (title.isBlank() || !doi.startsWith("10.") || !GeneralWebResearch.validUrl(url)) return@mapNotNull null
            val date = x.optJSONObject("published")?.optJSONArray("date-parts")?.optJSONArray(0)
            ResearchSearchHit(title,url,"Crossref publication metadata; original full text may be unavailable.",0,
                if(date==null) "" else (0 until date.length()).joinToString("-") { date.optInt(it).toString().padStart(if(it==0) 4 else 2,'0') },"crossref")
        }
    }
    private val archives = site("archives","web.archive.org")
    private val wikidata = site("wikidata","wikidata.org")
    private val packages = site("packages","pypi.org")
    internal fun channels(query: String): List<Adapter> {
        val q = query.lowercase()
        return buildList {
            if (Regex("\\b(news|latest|today|recent|current|breaking)\\b").containsMatchIn(q)) add(news)
            if ("reddit" in q || "community" in q || "discussion" in q) add(reddit)
            if ("youtube" in q || "video" in q || "tutorial" in q) add(youtube)
            if ("github" in q || "repository" in q || "open source" in q) add(github)
            if ("arxiv" in q || "preprint" in q) add(arxiv)
            if ("pubmed" in q || "clinical study" in q) add(pubmed)
            if ("academic" in q || "paper" in q || "crossref" in q) add(crossref)
            if ("gitlab" in q) add(gitlab)
            if ("stackoverflow" in q || "stack overflow" in q) add(stackoverflow)
            if ("eu law" in q || "eur-lex" in q || "legislation" in q) add(legislation)
            if ("data.gouv" in q || "french public data" in q) add(data)
            if ("wayback" in q || "internet archive" in q || "historical webpage" in q) add(archives)
            if ("wikidata" in q) add(wikidata)
            if ("pypi" in q || "python package" in q) add(packages)
        }.take(3)
    }
    suspend fun discover(query: String): List<ResearchSearchHit> = supervisorScope {
        channels(query).map { adapter -> async {
            val start = System.currentTimeMillis()
            try {
                val hits = adapter.parse(GeneralWebResearch.download(adapter.url(query)).toString(Charsets.UTF_8))
                if (hits.isEmpty()) AgentReachObserver.recordFailure(adapter.id,System.currentTimeMillis()-start,"empty")
                else AgentReachObserver.recordSuccess(adapter.id,System.currentTimeMillis()-start)
                hits
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                AgentReachObserver.recordFailure(adapter.id,System.currentTimeMillis()-start,e.javaClass.simpleName)
                emptyList()
            }
        } }.awaitAll().flatten()
    }
    internal fun explicitRepositoryRequest(text: String): Boolean =
        Regex("^find (?:github )?repositories (?:for|about)\\s+",RegexOption.IGNORE_CASE).containsMatchIn(text.trim())
    internal fun currentQuestion(text: String): String? {
        val q = text.trim()
        if (q.length !in 3..160 || q.contains('@') || q.contains("my ",true) || q.contains("password",true)) return null
        val public = Regex("^(?:what(?:'s| is| are)|who is|when is|how much is)\\b",RegexOption.IGNORE_CASE)
        val current = Regex("\\b(?:latest|current|today|right now|this week|recent|breaking)\\b",RegexOption.IGNORE_CASE)
        return q.takeIf { public.containsMatchIn(q) && current.containsMatchIn(q) }
    }
    /** Counts distinct publishers and lexical overlap, never certifies factual truth. */
    internal fun evidenceSummary(sources: List<Pair<ResearchSearchHit,String>>): String {
        val hosts = sources.mapNotNull { runCatching { URI(it.first.url).host?.removePrefix("www.") }.getOrNull() }.toSet()
        val words = sources.map { (_,t) -> t.lowercase().split(Regex("\\W+")).filter { it.length >= 5 }.toSet() }
        val overlaps = words.indices.sumOf { i -> (i+1 until words.size).count { j -> words[i].intersect(words[j]).size >= 5 } }
        return "Evidence comparison: "+hosts.size+" distinct hosts; "+overlaps+" source pairs share vocabulary. Overlap is not factual corroboration; claims require review."
    }
}
