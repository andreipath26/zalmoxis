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
    suspend fun investigate(context: Context, topic: String, depth: ReachDepth, progress: (Int,Int)->Unit = {_,_->}): List<ResearchSearchHit> {
        val queries = plan(topic,depth)
        val hits = mutableListOf<ResearchSearchHit>()
        withTimeoutOrNull(depth.budgetMs) {
            for ((i,q) in queries.withIndex()) {
                progress(i,queries.size)
                try { hits += ReachPersistence.search(context,q) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Continue with remaining providers and subqueries. */ }
                progress(i+1,queries.size)
            }
        }
        check(hits.isNotEmpty()) { "No research sources retrieved within the selected budget." }
        return GeneralWebResearch.rank(topic,hits)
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
