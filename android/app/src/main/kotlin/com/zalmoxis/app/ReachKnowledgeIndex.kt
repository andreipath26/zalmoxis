package com.zalmoxis.app

import kotlin.math.ln
import kotlin.math.sqrt

/** Bounded, deterministic lexical and character-gram retrieval over the existing local vault.
 * Edges represent shared vocabulary, not inferred factual relationships.
 * The derived graph is rebuilt from available documents, so deletion cannot leave stale nodes.
 */
internal object ReachKnowledgeIndex {
    data class Document(val source: KnowledgeSource,val text: String)
    data class Edge(val sourceId: String,val targetId: String,val sharedTerms: List<String>)
    private val stop = setOf("the","and","for","with","that","this","from","are","was","have","les","des","une","dans","pour","avec")
    internal fun terms(text: String): List<String> = Regex("[\\p{L}\\p{N}]+").findAll(text.lowercase())
        .map { it.value }.filter { it.length >= 3 && it !in stop }.take(16000).toList()
    private fun grams(text: String): Set<String> = terms(text).take(1000).flatMap { word ->
        if (word.length <= 3) listOf(word) else word.windowed(3)
    }.toSet()
    private fun cosine(a: Set<String>,b: Set<String>): Double =
        if (a.isEmpty() || b.isEmpty()) 0.0 else a.intersect(b).size / sqrt(a.size.toDouble()*b.size)
    internal fun search(query: String, docs: List<Document>, neural: Map<String,Double> = emptyMap()): List<KnowledgeMatch> {
        val q = terms(query).distinct().take(24)
        if (q.isEmpty()) return emptyList()
        val corpus = docs.take(128)
        val rows = corpus.map { terms(it.source.name+" "+it.text.take(64000)).groupingBy { x -> x }.eachCount() }
        val idf = q.associateWith { t -> ln(1.0+(corpus.size+1.0)/(1+rows.count { t in it })) }
        val queryGrams = grams(query)
        val queryVector = LocalMemoryVectorCodec.computeEmbedding(query,256)
        return corpus.indices.mapNotNull { i ->
            val d = corpus[i]
            val row = rows[i]
            val lex = q.sumOf { t -> val count = row[t] ?: 0; if (count==0) 0.0 else idf.getValue(t)*(1.0+ln(count.toDouble())) }
            val phrase = if(d.text.contains(query,true)) 4.0 else 0.0
            val fuzzy = cosine(queryGrams,grams(d.source.name+" "+d.text.take(12000)))
            val vector = LocalMemoryVectorCodec.cosineSimilarity(queryVector,LocalMemoryVectorCodec.computeEmbedding(d.source.name+" "+d.text.take(4000),256)).coerceAtLeast(0.0)
            val semantic = neural[d.source.id]?.coerceIn(0.0,1.0) ?: 0.0
            if (lex==0.0 && phrase==0.0 && fuzzy<0.24 && semantic<0.60) return@mapNotNull null
            val position = d.text.indexOf(query,ignoreCase = true).takeIf { it>=0 } ?: q.map { d.text.indexOf(it,ignoreCase = true) }.filter { it>=0 }.minOrNull() ?: 0
            val excerpt = d.text.substring((position-90).coerceAtLeast(0),(position+230).coerceAtMost(d.text.length))
                .replace(Regex("\\s+")," ").trim()
            (lex+phrase+fuzzy*2.0+vector+semantic*4.0) to KnowledgeMatch(d.source,excerpt)
        }.sortedByDescending { it.first }.take(30).map { it.second }
    }
    internal fun graph(docs: List<Document>): List<Edge> {
        val nodes = docs.take(64)
        val sets = nodes.map { terms(it.source.name+" "+it.text.take(12000)).groupingBy { x -> x }.eachCount()
            .entries.sortedByDescending { it.value }.take(20).map { it.key }.toSet() }
        val out = mutableListOf<Edge>()
        for (i in nodes.indices) for (j in i+1 until nodes.size) {
            val shared = sets[i].intersect(sets[j])
            if(shared.size>=3) out.add(Edge(nodes[i].source.id,nodes[j].source.id,shared.sorted().take(8)))
        }
        return out.take(128)
    }
    internal fun versions(sources: List<KnowledgeSource>,url: String): List<KnowledgeSource> =
        sources.filter { it.originUrl==url }.distinctBy { it.sha256 }.sortedByDescending { it.fetchedAtMillis ?: it.importedAtMillis }
    internal fun stale(source: KnowledgeSource,now: Long,days: Long=30): Boolean =
        now-(source.fetchedAtMillis ?: source.importedAtMillis) >= days*86400000L
}
