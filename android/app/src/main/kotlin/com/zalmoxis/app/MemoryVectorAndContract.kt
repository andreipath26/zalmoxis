package com.zalmoxis.app

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.sqrt

/**
 * Pure-Kotlin Phase 0 Memory Vector Codec & Conflict Detector.
 *
 * Implements:
 * - Deterministic 64-dim L2-normalized lexical feature vectors (not neural embeddings)
 * - IEEE-754 float32 BLOB serialization for SQLite (`Phone: SQLite + float32 BLOB vectors`)
 * - Conservative contradiction/conflict detection for memory quarantine
 */
object LocalMemoryVectorCodec {

    const val DEFAULT_DIM = 64

    fun computeEmbedding(text: String, dim: Int = DEFAULT_DIM): FloatArray {
        require(dim in 1..65536) { "Invalid vector dimension." }
        val vec = FloatArray(dim)
        val cleaned = text.lowercase(Locale.US)
        val tokens = cleaned.replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val md = MessageDigest.getInstance("SHA-256")

        fun projectFeature(feature: String, weight: Float) {
            val digest = md.digest(feature.toByteArray(Charsets.UTF_8))
            val bucket = ((digest[0].toInt() and 0xFF) shl 8) or (digest[1].toInt() and 0xFF)
            val idx = bucket % dim
            val sign = if ((digest[2].toInt() and 1) == 0) 1f else -1f
            vec[idx] += sign * weight
        }

        for (token in tokens) {
            projectFeature("tok:$token", 1.0f)
            if (token.length >= 3) {
                for (i in 0..(token.length - 3)) {
                    projectFeature("tri:${token.substring(i, i + 3)}", 0.35f)
                }
            }
        }

        var normSq = 0.0
        for (v in vec) normSq += (v * v).toDouble()
        val norm = sqrt(normSq).toFloat()
        if (norm > 0f) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }

    fun floatArrayToBlob(vec: FloatArray): ByteArray {
        require(vec.size in 1..65536 && vec.all { it.isFinite() }) { "Invalid vector." }
        val buf = ByteBuffer.allocate(vec.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in vec) buf.putFloat(v)
        return buf.array()
    }

    fun blobToFloatArray(blob: ByteArray): FloatArray {
        require(blob.size in 4..262144 && blob.size % 4 == 0) { "Invalid vector BLOB length." }
        val count = blob.size / 4
        val buf = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN)
        val out = FloatArray(count)
        for (i in 0 until count) out[i] = buf.float
        require(out.all { it.isFinite() }) { "Non-finite vector component." }
        return out
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Double {
        require(a.isNotEmpty() && a.size == b.size) { "Vector dimensions must match." }
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val x = a[i].toDouble()
            val y = b[i].toDouble()
            require(x.isFinite() && y.isFinite()) { "Non-finite vector component." }
            dot += x * y
            normA += x * x
            normB += y * y
        }
        if (normA == 0.0 || normB == 0.0) return 0.0
        return (dot / (sqrt(normA) * sqrt(normB))).coerceIn(-1.0, 1.0)
    }
}

object MemoryConflictDetector {

    private val NEGATION_PAIRS = listOf(
        "always" to "never",
        "likes" to "dislikes",
        "prefers" to "avoids",
        "is required" to "is not required",
        "enabled" to "disabled",
        "active" to "terminated",
        "vegetarian" to "eats meat",
        "allergic to" to "not allergic to",
    )

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "your", "have", "user", "prefers", "likes",
    )

    /**
     * Returns a human-readable conflict reason if candidateContent appears to contradict or
     * materially alter existingContent, or null if no conflict is detected.
     */
    fun detectConflict(existingContent: String, candidateContent: String): String? {
        val a = existingContent.trim().lowercase(Locale.US)
        val b = candidateContent.trim().lowercase(Locale.US)
        if (a.isBlank() || b.isBlank() || a == b) return null

        // 1. Direct negation pairs
        for ((pos, neg) in NEGATION_PAIRS) {
            if ((a.contains(pos) && b.contains(neg)) || (a.contains(neg) && b.contains(pos))) {
                val overlap = sharedSignificantTokens(a, b)
                if (overlap.isNotEmpty()) {
                    return "Contradicting preference/constraint ('${pos}' vs '${neg}' on ${overlap.joinToString(", ")})."
                }
            }
        }

        // 2. Key-value / attribute assignment conflict (e.g. "preferred language: English" vs "preferred language: French")
        if (a.contains(":") && b.contains(":")) {
            val keyA = a.substringBefore(":").trim()
            val keyB = b.substringBefore(":").trim()
            val valA = a.substringAfter(":").trim()
            val valB = b.substringAfter(":").trim()
            if (keyA.isNotBlank() && keyA == keyB && valA != valB) {
                return "Conflicting value for '$keyA' ('$valA' vs '$valB')."
            }
        }

        // 3. Subject/verb replacement on same topic (high prefix overlap with different ending)
        val tokensA = significantTokens(a)
        val tokensB = significantTokens(b)
        val shared = tokensA.intersect(tokensB)
        if (shared.size >= 2 && (tokensA - tokensB).isNotEmpty() && (tokensB - tokensA).isNotEmpty()) {
            val sim = LocalMemoryVectorCodec.cosineSimilarity(
                LocalMemoryVectorCodec.computeEmbedding(existingContent),
                LocalMemoryVectorCodec.computeEmbedding(candidateContent),
            )
            if (sim >= 0.45 && (a.contains(" not ") != b.contains(" not "))) {
                return "Negation conflict around ${shared.take(3).joinToString(", ")}."
            }
        }

        return null
    }

    private fun significantTokens(text: String): Set<String> =
        text.replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()

    private fun sharedSignificantTokens(a: String, b: String): Set<String> =
        significantTokens(a).intersect(significantTokens(b))
}
