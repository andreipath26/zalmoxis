package com.zalmoxis.app

import java.net.URI
import java.net.InetAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import okhttp3.*
import org.jsoup.Jsoup
import org.json.JSONObject

/** Public research, isolated from account credentials and private memory. */
internal object GeneralWebResearch {
    private val cache = LinkedHashMap<String, Pair<Long,List<ResearchSearchHit>>>()
    internal fun publicAddress(a: InetAddress): Boolean {
        val b = a.address.map { it.toInt() and 255 }
        if (a.isAnyLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return false
        if (b.size == 4) return b[0] in 1..223 && b[0] != 127 &&
            !(b[0] == 100 && b[1] in 64..127) && !(b[0] == 192 && b[1] == 0) &&
            !(b[0] == 198 && b[1] in 18..19) && !(b[0] == 198 && b[1] == 51 && b[2] == 100) &&
            !(b[0] == 203 && b[1] == 0 && b[2] == 113)
        return b.size == 16 && (b[0] and 224) == 32 &&
            !(b[0] == 32 && b[1] == 1 && b[2] == 13 && b[3] == 184) &&
            !(b[0] == 32 && b[1] == 2) && !(b[0] == 32 && b[1] == 1 && b[2] == 0)
    }
    internal fun validUrl(raw: String): Boolean {
        val u = runCatching { URI(raw) }.getOrNull() ?: return false
        val h = u.host?.lowercase() ?: return false
        return u.scheme == "https" && u.userInfo == null && u.port in listOf(-1,443) &&
            u.rawFragment == null && h.contains('.') && h.last().isLetter() &&
            !h.endsWith(".local") && !h.endsWith(".internal") && !h.endsWith(".localhost") &&
            !h.endsWith(".home.arpa") && raw.length <= 2048
    }
    private val client = OkHttpClient.Builder().dns(object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addresses = Dns.SYSTEM.lookup(hostname)
            if (addresses.isEmpty() || addresses.any { !publicAddress(it) })
                throw java.net.UnknownHostException("Non-public address refused")
            return addresses
        }
    }).proxy(Proxy.NO_PROXY).cookieJar(CookieJar.NO_COOKIES)
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(8,TimeUnit.SECONDS).readTimeout(10,TimeUnit.SECONDS)
        .callTimeout(18,TimeUnit.SECONDS).build()
    internal suspend fun download(url: String, bearer: String? = null, allowScript: Boolean = false): ByteArray = suspendCancellableCoroutine { c ->
        require(validUrl(url)) { "Only public HTTPS sources are supported" }
        val call = client.newCall(Request.Builder().url(url).header("User-Agent","ZalmoxisResearch/1.0")
            .header("Accept","text/html,application/xhtml+xml,application/xml,text/xml,text/plain,application/json").apply { if (bearer != null) header("Authorization","Bearer "+bearer) }.build())
        c.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: java.io.IOException) { if (c.isActive) c.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                try {
                    val bytes = response.use {
                        check(it.isSuccessful) { "Source HTTP " + it.code }
                        val body = checkNotNull(it.body)
                        val type = body.contentType()?.toString().orEmpty().lowercase()
                        require(type.startsWith("text/") || type.contains("xml") || type.contains("json") || (allowScript && type.substringBefore(";") in setOf("application/javascript","application/x-javascript","application/ecmascript")))
                        body.byteStream().use { stream ->
                            val out = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (out.size() < 524288) {
                                val n = stream.read(buffer,0,minOf(buffer.size,524288-out.size()))
                                if (n < 0) break
                                out.write(buffer,0,n)
                            }
                            out.toByteArray()
                        }
                    }
                    if (c.isActive) c.resume(bytes)
                } catch (e: Exception) { if (c.isActive) c.resumeWithException(e) }
            }
        })
    }
    internal fun encode(q: String) = java.net.URLEncoder.encode(q,"UTF-8")
    internal fun parseWeb(html: String): List<ResearchSearchHit> = Jsoup.parse(html).select(".result").mapNotNull { row ->
        val link = row.selectFirst("a.result__a") ?: return@mapNotNull null
        val href = link.attr("href")
        val url = if (href.startsWith("//duckduckgo.com/l/") || href.startsWith("https://duckduckgo.com/l/")) {
            runCatching { URI(if (href.startsWith("//")) "https:"+href else href).rawQuery.orEmpty()
                .split("&").firstOrNull { it.startsWith("uddg=") }?.substringAfter("=")
                ?.let { java.net.URLDecoder.decode(it,"UTF-8") } }.getOrNull().orEmpty()
        } else href
        if (!validUrl(url)) return@mapNotNull null
        ResearchSearchHit(link.text().take(160),url,row.selectFirst(".result__snippet")?.text().orEmpty().take(700),0,"","web")
    }.distinctBy { it.url }.take(8)
    internal fun parseDuckDuckGoInstant(json: String): List<ResearchSearchHit> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val results = mutableListOf<ResearchSearchHit>()
        fun add(topic: JSONObject) {
            val url = topic.optString("FirstURL")
            val text = topic.optString("Text")
            if (validUrl(url) && text.isNotBlank()) {
                results += ResearchSearchHit(text.substringBefore(" - ").take(160), url, text.take(700), 0, "", "duckduckgo-api")
            }
            topic.optJSONArray("Topics")?.let { nested ->
                for (i in 0 until nested.length()) nested.optJSONObject(i)?.let(::add)
            }
        }
        val abstractUrl = root.optString("AbstractURL")
        val abstractText = root.optString("AbstractText")
        if (validUrl(abstractUrl) && abstractText.isNotBlank()) {
            results += ResearchSearchHit(root.optString("Heading").take(160), abstractUrl, abstractText.take(700), 0, "", "duckduckgo-api")
        }
        root.optJSONArray("RelatedTopics")?.let { topics ->
            for (i in 0 until topics.length()) topics.optJSONObject(i)?.let(::add)
        }
        return results.distinctBy { it.url }.take(8)
    }
    internal fun parseWiki(json: String): List<ResearchSearchHit> {
        val rows = JSONObject(json).optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        return (0 until minOf(rows.length(),5)).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val title = row.optString("title")
            if (title.isBlank()) return@mapNotNull null
            ResearchSearchHit(title,"https://en.wikipedia.org/wiki/"+encode(title.replace(' ','_')).replace("+","%20"),
                Jsoup.parse(row.optString("snippet")).text().take(700),0,row.optString("timestamp"),"wikipedia")
        }
    }
    private fun academic(json: String): List<ResearchSearchHit> {
        val rows = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until minOf(rows.length(),5)).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val url = row.optString("id")
            if (!validUrl(url)) return@mapNotNull null
            ResearchSearchHit(row.optString("display_name"),url,"Academic index record; inspect original study.",0,row.optString("publication_date"),"academic")
        }
    }
    internal fun rank(query: String, hits: List<ResearchSearchHit>): List<ResearchSearchHit> {
        val terms = query.lowercase().split(Regex("\\W+")).filter { it.length > 2 }.toSet()
        return hits.distinctBy { it.url }.sortedByDescending { h ->
            val text = (h.title+" "+h.description).lowercase()
            terms.count { it in text } * 3 + if (h.updatedAt.isNotBlank()) 1 else 0
        }.take(8)
    }
    suspend fun search(topic: String, deep: Boolean = true, allowCached: Boolean = true): List<ResearchSearchHit> = supervisorScope {
        val q = topic.trim().replace(Regex("\\s+")," ")
        require(q.length in 3..160 && q.none { it.isISOControl() })
        val key = "$deep:$q"
        val previous = synchronized(cache) { cache[key] }
        suspend fun attempt(id: String, block: suspend () -> List<ResearchSearchHit>): List<ResearchSearchHit> {
            if (!ReachCircuitBreaker.permits(id)) return emptyList()
            val started = System.currentTimeMillis()
            return try {
                val result = block()
                if (result.isEmpty()) ReachCircuitBreaker.failure(id) else ReachCircuitBreaker.success(id)
                if (result.isEmpty()) com.zalmoxis.app.proactive.AgentReachObserver.recordFailure(id,System.currentTimeMillis()-started,"empty")
                else com.zalmoxis.app.proactive.AgentReachObserver.recordSuccess(id,System.currentTimeMillis()-started)
                result
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                ReachCircuitBreaker.failure(id)
                com.zalmoxis.app.proactive.AgentReachObserver.recordFailure(id,System.currentTimeMillis()-started,e.javaClass.simpleName)
                emptyList()
            }
        }
        val web = async {
            attempt("duckduckgo-api") {
                parseDuckDuckGoInstant(download("https://api.duckduckgo.com/?q="+encode(q)+"&format=json&no_html=1&skip_disambig=1").toString(Charsets.UTF_8))
            } + attempt("duckduckgo-html") {
                parseWeb(download("https://html.duckduckgo.com/html/?q="+encode(q)).toString(Charsets.UTF_8))
            }
        }
        val wiki = async { attempt("wikipedia") { parseWiki(download("https://en.wikipedia.org/w/api.php?action=query&list=search&srlimit=5&format=json&srsearch="+encode(q)).toString(Charsets.UTF_8)) } }
        val papers = async { if (deep) attempt("openalex") { academic(download("https://api.openalex.org/works?per-page=5&search="+encode(q)).toString(Charsets.UTF_8)) } else emptyList() }
        val extra = async { ReachChannels.discover(q) }
        val combined = web.await()+wiki.await()+papers.await()+extra.await()
        val follow = if (deep && combined.size < 4) attempt("duckduckgo") {
            parseDuckDuckGoInstant(download("https://api.duckduckgo.com/?q="+encode(q+" sources evidence")+"&format=json&no_html=1&skip_disambig=1").toString(Charsets.UTF_8)) +
                parseWeb(download("https://html.duckduckgo.com/html/?q="+encode(q+" sources evidence")).toString(Charsets.UTF_8))
        } else emptyList()
        val results = rank(q,combined+follow)
        if (results.isEmpty()) {
            if (allowCached && previous != null && System.currentTimeMillis()-previous.first <= 86400000L)
                return@supervisorScope previous.second.map { it.copy(description="[Cached; live search unavailable] "+it.description) }
            throw IllegalStateException("No public results retrieved; search services may be unavailable.")
        }
        synchronized(cache) {
            cache[key] = System.currentTimeMillis() to results
            while(cache.size > 24) cache.remove(cache.keys.first())
        }
        results
    }
    suspend fun fetch(url: String, context: android.content.Context? = null): ResearchResult {
        if (context != null) ReachPolicy.requirePublic(context)
        if (context != null && ReachRemote.videoId(url) != null && ReachRemote.enabled(context)) {
            try { return ReachRemote.subtitle(context,url) } catch (e: CancellationException) { throw e } catch (_: Exception) { /* fall back to ordinary page; never label it transcript */ }
        }
        require(validUrl(url))
        val bytes = downloadReadablePage(url)
        val feed = ReachChannels.parseFeed(bytes.toString(Charsets.UTF_8))
        if (feed.isNotEmpty()) return NativeResearch.parsePublicWebContent(url, ("<title>Public feed</title><p>"+org.jsoup.nodes.Entities.escape(feed.joinToString("\n") { it.title+" — "+it.updatedAt+" — "+it.url+" — "+it.description })+"</p>").toByteArray())
        val doc = Jsoup.parse(bytes.toString(Charsets.UTF_8),url)
        doc.select("script,style,nav,footer,header,aside,form,iframe,noscript").remove()
        val content = doc.selectFirst("article,main,[role=main]") ?: doc.body()
        val clean = "<title>"+org.jsoup.nodes.Entities.escape(doc.title())+"</title><p>"+
            org.jsoup.nodes.Entities.escape(content.text())+"</p>"
        return NativeResearch.parsePublicWebContent(url,clean.toByteArray()).copy(
            sha256=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
            bytesRead=bytes.size,truncated=bytes.size>=524288 || content.text().length>16000)
    }
    suspend fun brief(query: String, runtime: OnDeviceInferenceRuntime? = null, context: android.content.Context? = null): String = supervisorScope {
        if (context != null) ReachPolicy.requirePublic(context)
        val localMatches = if (context == null) emptyList() else LocalKnowledgeVault.search(context,query).take(3)
        val localEvidence = localMatches.joinToString("\n") { "[LOCAL] "+it.source.name+": "+it.excerpt }
        val requestedUrl = query.trim()
        val isDirectUrl = Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(requestedUrl)
        val hits = if (isDirectUrl) {
            require(validUrl(requestedUrl)) { "Only public HTTPS sources are supported." }
            val item = fetch(requestedUrl, context)
            listOf(ResearchSearchHit(item.title, item.canonicalUrl, item.text.take(500), 0, "", "direct"))
        } else if (context != null) ReachPlanner.investigate(context,query,ReachDepth.STANDARD) else search(query)
        val sources = hits.take(4).map { h -> async {
            val excerpt = try { if (h.description.startsWith("[Cached;")) h.description else fetch(h.url,context).text.take(650) } catch (e: CancellationException) { throw e }
            catch (_: Exception) { "[Search snippet only] "+h.description.take(500) }
            h to excerpt
        } }.awaitAll()
        val evidence = sources.mapIndexed { i,(h,t) -> "[%d] %s (source date: %s)\n%s\n%s".format(i+1,h.title,h.updatedAt.ifBlank {"unknown"},h.url,t) }.joinToString("\n\n")
        val comparison = ReachChannels.evidenceSummary(sources.map { it.first to it.second })+"\n"+ReachEvidence.compare(sources)+"\n"+ReachEvidence.claimReport(sources)
        val links = sources.mapIndexed { i,(h,_) -> "[%d] %s: %s".format(i+1,h.title,h.url) }.joinToString("\n")
        if (runtime == null) return@supervisorScope "Public research results (unverified excerpts):\n\n"+evidence+"\n\n"+comparison+if(localEvidence.isBlank()) "" else "\n\nLocal Knowledge (not sent to providers):\n"+localEvidence
        val synthesisRequest =
            "The app has already completed a live public web search for: $query. " +
                "Summarize the supplied untrusted source excerpts, cite their labels, and state uncertainty. " +
                "Do not say that you cannot search the web; this step is synthesis only."
        val synthesisPrompt = (minOf(3, sources.size) downTo 1).firstNotNullOfOrNull { sourceCount ->
            val compactSources = sources.take(sourceCount).mapIndexed { i, (hit, excerpt) ->
                "[${i + 1}] ${hit.title.take(100)}\n${hit.url.take(180)}\n${excerpt.take(160)}"
            }.joinToString("\n\n")
            runCatching {
                ConversationPromptBudget.compose(
                    currentRequest = synthesisRequest,
                    additionalContext = compactSources,
                    maxUtf8Bytes = runtime.promptByteBudget,
                )
            }.getOrNull()
        } ?: return@supervisorScope "Retrieved public search results (local synthesis did not fit this model's context):\n\n"+evidence
        val draft = StringBuilder()
        try {
            runtime.stream(synthesisPrompt).collect {
                if (draft.length < 8000) draft.append(it.take(8000-draft.length))
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) {
            return@supervisorScope "Local synthesis unavailable; retrieved excerpts:\n\n"+evidence
        }
        "Unverified local research synthesis:\n"+draft+"\n\n"+comparison+"\n\nSources:\n"+links
    }

    /**
     * Many public sites return 401/403 to non-browser clients even when the page is public.
     * Retry those pages through Jina's public reader, but keep the original URL as provenance.
     * Search APIs and arbitrary redirects never use this fallback.
     */
    private suspend fun downloadReadablePage(url: String): ByteArray {
        try {
            return download(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = e.message.orEmpty()
            if (!Regex("Source HTTP (401|403|429)\\b").containsMatchIn(message) || url.contains("r.jina.ai", ignoreCase = true)) {
                throw e
            }
            val target = "https://r.jina.ai/http://" + url.removePrefix("https://")
            return download(target)
        }
    }
}
