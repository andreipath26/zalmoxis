package com.zalmoxis.app

import java.net.URI

/** Conservative evidence checks, not a truth classifier. Exact quoted agreement and possible negation conflicts. */
internal object ReachEvidence {
    private fun sentences(t: String): Set<String> = t.lowercase().split(Regex("[.!?\\n]+"))
        .map { it.trim().replace(Regex("\\s+")," ") }.filter { it.length in 20..300 }.toSet()
    private fun host(h: ResearchSearchHit): String = runCatching { URI(h.url).host.removePrefix("www.") }.getOrDefault("")
    private val negative = Regex("\\b(?:not|never|no)\\b")
    private fun core(s: String) = negative.replace(s,"").replace(Regex("\\s+")," ").trim()
    internal data class Comparison(val repeated: Int,val possibleConflict: Int)
    internal fun assess(sources: List<Pair<ResearchSearchHit,String>>): Comparison {
        var repeated = 0
        var conflict = 0
        for (i in sources.indices) for (j in i+1 until sources.size) {
            val a = sources[i]; val b = sources[j]
            if (host(a.first).isBlank() || host(a.first)==host(b.first) ||
                a.second.startsWith("[") || b.second.startsWith("[")) continue
            val x = sentences(a.second); val y = sentences(b.second)
            repeated += x.intersect(y).size
            for (s in x) for (t in y)
                if (negative.containsMatchIn(s)!=negative.containsMatchIn(t) && core(s)==core(t)) conflict++
        }
        return Comparison(repeated,conflict)
    }
    data class Claim(val statement: String,val sources: List<Int>,val conflicting: List<Int>)
    internal fun claims(sources: List<Pair<ResearchSearchHit,String>>): List<Claim> {
        val rows = sources.map { (_,text) -> if (text.startsWith("[")) emptySet() else sentences(text) }
        return rows.flatten().distinct().take(24).map { statement ->
            val same = rows.indices.filter { statement in rows[it] }.map { it+1 }
            val opposite = rows.indices.filter { idx -> rows[idx].any {
                negative.containsMatchIn(statement)!=negative.containsMatchIn(it) && core(statement)==core(it)
            } }.map { it+1 }
            Claim(statement,same,opposite)
        }
    }
    fun claimReport(sources: List<Pair<ResearchSearchHit,String>>): String =
        claims(sources).take(8).joinToString("\n",prefix="Extracted evidence (not verified facts):\n") { claim ->
            val refs = claim.sources.joinToString(" ") { "[$it]" }
            val conflicts = if(claim.conflicting.isEmpty()) "" else " Possible conflict: "+claim.conflicting.joinToString(" ") { "[$it]" }
            "- "+claim.statement+" "+refs+conflicts
        }
    fun compare(sources: List<Pair<ResearchSearchHit,String>>): String {
        val c = assess(sources)
        return "Textual evidence check: "+c.repeated+" repeated statements across different hosts; "+c.possibleConflict+
            " possible negation conflicts. Different domains can syndicate the same report. Neither count establishes truth."
    }
}
