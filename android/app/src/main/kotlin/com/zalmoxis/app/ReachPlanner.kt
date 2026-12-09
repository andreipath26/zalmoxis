package com.zalmoxis.app

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

internal enum class ReachDepth(val queries: Int, val budgetMs: Long) {
    QUICK(1,25000), STANDARD(2,55000), DEEP(4,110000), EXHAUSTIVE(6,170000)
}

/** Bounded deterministic research planner. Only the explicitly submitted topic leaves the device. */
internal object ReachPlanner {
    internal fun plan(topic: String, depth: ReachDepth): List<String> {
        val q = topic.trim().replace(Regex("\\s+")," ")
        require(q.length in 3..160 && q.none { it.isISOControl() })
        if (GeneralWebResearch.validUrl(q)) return listOf(q)
        val subtopics = q.split(Regex("\\s+(?:versus|vs\\.?|compared with|and)\\s+",RegexOption.IGNORE_CASE))
            .map { it.trim() }.filter { it.length >= 5 }
        return (listOf(q)+subtopics+listOf("$q primary sources","$q limitations evidence","$q independent analysis","$q recent developments","$q alternative explanations"))
            .map { it.take(160) }.distinct().take(depth.queries)
    }
    /** Expands search terms using fixed multilingual research cues, not a cloud translation service. */
    internal fun languageQueries(topic: String): List<String> =
        listOf("sources officielles", "fuentes oficiales", "offizielle Quellen").map { (topic+" "+it).take(160) }

    internal fun nextQuery(topic: String, hits: List<ResearchSearchHit>, done: List<String>): String? {
        val hosts = hits.mapNotNull { runCatching { java.net.URI(it.url).host }.getOrNull() }.toSet()
        val suffix = when {
            hosts.size < 3 -> " independent primary sources"
            hits.count { it.updatedAt.isNotBlank() } < 2 -> " publication date recent evidence"
            else -> " contradictory evidence limitations"
        }
        return (topic+suffix).take(160).takeIf { it !in done }
    }
    suspend fun investigate(context: Context, topic: String, depth: ReachDepth, resume: Boolean = false, progress: (Int,Int)->Unit = {_,_->}): List<ResearchSearchHit> {
        ReachPolicy.requirePublic(context)
        val multilingual = ReachPolicy.multilingualEnabled(context)
        val initial = plan(topic,depth)
        val saved = if (resume) ReachCheckpoint.load(context)?.takeIf { it.topic==topic && it.depth==depth && it.multilingual==multilingual } else null
        val pending = (saved?.pending ?: initial).toMutableList()
        val done = saved?.done?.toMutableList() ?: mutableListOf()
        var hits = saved?.hits ?: emptyList()
        fun checkpoint() = ReachCheckpoint.save(context,ReachCheckpoint.State(topic,depth,pending.toList(),done.toList(),hits,multilingual))
        checkpoint()
        var completed = false
        withTimeoutOrNull(depth.budgetMs) {
            while (pending.isNotEmpty() && done.size < depth.queries) {
                ReachPolicy.requirePublic(context)
                val q = pending.first()
                progress(done.size,depth.queries)
                try {
                    hits = GeneralWebResearch.rank(topic,hits+ReachPersistence.search(context,q))
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* bounded fallback */ }
                pending.removeAt(0)
                done.add(q)
                if (done.size == 1 && depth.queries >= 2 && !GeneralWebResearch.validUrl(topic)) {
                    val follow = nextQuery(topic,hits,done)
                    if (follow != null && follow !in pending) pending.add(0,follow)
                    if (multilingual && depth.queries >= 4) {
                        val lang = languageQueries(topic).firstOrNull { it !in done && it !in pending }
                        if (lang != null) pending.add(minOf(1,pending.size),lang)
                    }
                }
                while (pending.size > depth.queries-done.size) pending.removeAt(pending.lastIndex)
                checkpoint()
                progress(done.size,depth.queries)
            }
            completed = true
        }
        if (completed) ReachCheckpoint.clear(context)
        check(hits.isNotEmpty()) { "No research sources retrieved within the selected budget." }
        return hits
    }
}

/** Per-provider cooldown; user content is never stored in health counters. */
internal object ReachCircuitBreaker {
    private data class State(val failures: Int,val until: Long)
    private val states = mutableMapOf<String,State>()
    @Synchronized fun permits(id: String, now: Long = System.currentTimeMillis()): Boolean =
        (states[id]?.until ?: 0L) <= now
    @Synchronized fun success(id: String) { states.remove(id) }
    @Synchronized fun failure(id: String, now: Long = System.currentTimeMillis()) {
        val count = (states[id]?.failures ?: 0)+1
        states[id] = State(count,if(count>=3) now+60000 else 0L)
    }
}
