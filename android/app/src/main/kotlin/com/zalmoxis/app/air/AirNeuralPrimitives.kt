package com.zalmoxis.app.air

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs

/**
 * Air-Adapted Neural & Weightless Primitives (#1, #2, #3, #5, #10, #18, #23).
 */

// #1: 10,000-bit Hyperdimensional Computing (HDC) HyperVector (~1.25 KB per vector)
class HyperVector(val words: LongArray = LongArray(WORDS)) {
    init {
        require(words.size == WORDS) { "HyperVector requires $WORDS 64-bit words." }
    }

    fun xorBind(other: HyperVector): HyperVector =
        HyperVector(LongArray(WORDS) { i -> words[i] xor other.words[i] })

    fun permute(shiftBits: Int = 1): HyperVector {
        val shift = ((shiftBits % LOGICAL_BITS) + LOGICAL_BITS) % LOGICAL_BITS
        if (shift == 0) return HyperVector(words.copyOf())
        val out = LongArray(WORDS)
        val wordShift = shift / 64
        val bitShift = shift % 64
        for (i in 0 until WORDS) {
            val src = (i - wordShift + WORDS) % WORDS
            val prev = (src - 1 + WORDS) % WORDS
            out[i] = if (bitShift == 0) {
                words[src]
            } else {
                (words[src] shl bitShift) or (words[prev] ushr (64 - bitShift))
            }
        }
        return HyperVector(out)
    }

    fun hammingDistance(other: HyperVector): Int {
        var dist = 0
        for (i in 0 until WORDS) {
            dist += java.lang.Long.bitCount(words[i] xor other.words[i])
        }
        return dist
    }

    fun similarity(other: HyperVector): Double =
        1.0 - (hammingDistance(other).toDouble() / LOGICAL_BITS)

    companion object {
        const val WORDS = 157 // 157 * 64 = 10,048 bits (~10k logical bits)
        const val LOGICAL_BITS = WORDS * 64

        fun fromSeed(token: String): HyperVector {
            val words = LongArray(WORDS)
            var state = MessageDigest.getInstance("SHA-256")
                .digest(token.toByteArray(Charsets.UTF_8))
                .let { ByteBuffer.wrap(it, 0, 8).long }
            for (i in 0 until WORDS) {
                // SplitMix64 deterministic PRNG
                state += -7046029254386353131L
                var z = state
                z = (z xor (z ushr 30)) * -4658895280553007687L
                z = (z xor (z ushr 27)) * -7723592293110700685L
                words[i] = z xor (z ushr 31)
            }
            return HyperVector(words)
        }

        fun bundle(vectors: List<HyperVector>): HyperVector {
            if (vectors.isEmpty()) return HyperVector()
            if (vectors.size == 1) return HyperVector(vectors[0].words.copyOf())
            val out = LongArray(WORDS)
            val threshold = vectors.size / 2
            for (w in 0 until WORDS) {
                var acc = 0L
                for (bit in 0 until 64) {
                    val mask = 1L shl bit
                    var ones = 0
                    for (v in vectors) {
                        if ((v.words[w] and mask) != 0L) ones++
                    }
                    if (ones > threshold) acc = acc or mask
                }
                out[w] = acc
            }
            return HyperVector(out)
        }

        fun encodeText(text: String): HyperVector {
            val norm = " ${text.lowercase(Locale.US).trim()} "
            if (norm.length < 3) return fromSeed(norm)
            val grams = (0..norm.length - 3).map { idx -> fromSeed(norm.substring(idx, idx + 3)) }
            return bundle(grams)
        }
    }
}

// #2: 2-bit Packed Ternary Router ({-1, 0, +1}, 4 weights per byte)
class PackedTernaryWeights(val featureCount: Int) {
    private val packed = ByteArray((featureCount + 3) / 4)

    fun setWeight(index: Int, value: Int) {
        val code = when {
            value > 0 -> 1
            value < 0 -> 2
            else -> 0
        }
        val byteIdx = index / 4
        val shift = (index % 4) * 2
        val cleared = packed[byteIdx].toInt() and (0b11 shl shift).inv()
        packed[byteIdx] = (cleared or (code shl shift)).toByte()
    }

    fun getWeight(index: Int): Int {
        val code = (packed[index / 4].toInt() ushr ((index % 4) * 2)) and 0b11
        return when (code) {
            1 -> 1
            2 -> -1
            else -> 0
        }
    }

    fun scoreBinaryFeatures(features: BooleanArray): Int {
        var sum = 0
        val len = minOf(featureCount, features.size)
        for (i in 0 until len) {
            if (features[i]) sum += getWeight(i)
        }
        return sum
    }

    fun toByteArray(): ByteArray = packed.copyOf()
}

// #3: Deterministic Fast-Path Evaluator before LLM
object DeterministicFastPathEngine {
    private val mathRegex = Regex("""^(?:calculate|calc|eval)?\s*(-?\d+)\s*([+\-*/])\s*(-?\d+)\s*$""", RegexOption.IGNORE_CASE)

    fun tryEvaluate(query: String, aliases: Map<String, String> = emptyMap()): String? {
        val trimmed = query.trim()
        val m = mathRegex.matchEntire(trimmed)
        if (m != null) {
            val a = m.groupValues[1].toLongOrNull() ?: return null
            val op = m.groupValues[2]
            val b = m.groupValues[3].toLongOrNull() ?: return null
            val res = when (op) {
                "+" -> a + b
                "-" -> a - b
                "*" -> a * b
                "/" -> if (b == 0L) return "Division by zero is undefined." else a / b
                else -> return null
            }
            return res.toString()
        }
        return aliases[trimmed.lowercase(Locale.US)]
    }
}

// #5: Teachable Learned Router with Explicit Abstention
data class RoutePrediction(val category: String?, val confidence: Double, val abstained: Boolean)

class TeachableAbstainingRouter(private val abstentionThreshold: Double = 0.55) {
    private val examples = mutableListOf<Pair<String, HyperVector>>()

    fun teach(category: String, phrase: String) {
        examples.add(category to HyperVector.encodeText(phrase))
    }

    fun route(query: String): RoutePrediction {
        if (examples.isEmpty()) return RoutePrediction(null, 0.0, abstained = true)
        val qVec = HyperVector.encodeText(query)
        val best = examples.maxByOrNull { (_, vec) -> qVec.similarity(vec) } ?: return RoutePrediction(null, 0.0, true)
        val score = qVec.similarity(best.second)
        return if (score >= abstentionThreshold) {
            RoutePrediction(best.first, score, abstained = false)
        } else {
            RoutePrediction(null, score, abstained = true)
        }
    }
}

// #10: Lightweight Transition Predictor (observe / predict)
class TransitionPredictor {
    private val counts = linkedMapOf<String, MutableMap<String, Int>>()

    fun observe(currentAction: String, nextAction: String) {
        val map = counts.getOrPut(currentAction) { linkedMapOf() }
        map[nextAction] = (map[nextAction] ?: 0) + 1
    }

    fun predictNext(currentAction: String): String? =
        counts[currentAction]?.maxByOrNull { it.value }?.key
}

// #18: Weightless RAM-node n-tuple pattern classifier
class WeightlessRamPatternNet {
    private val ramTable = linkedMapOf<String, String>()

    fun train(tupleKey: String, label: String) {
        ramTable[tupleKey.lowercase(Locale.US)] = label
    }

    fun classify(tupleKey: String): String? = ramTable[tupleKey.lowercase(Locale.US)]
}

// #23: Compact Quantized Binary Archive (.zalmoxisw)
object CompactQuantizedArchive {
    private const val MAGIC = 0x5A414C57 // "ZALW"

    fun pack(version: Int, payload: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(12 + payload.size)
        buf.putInt(MAGIC)
        buf.putInt(version)
        buf.putInt(payload.size)
        buf.put(payload)
        return buf.array()
    }

    fun unpack(archive: ByteArray): Pair<Int, ByteArray> {
        require(archive.size >= 12) { "Invalid compact archive header." }
        val buf = ByteBuffer.wrap(archive)
        require(buf.int == MAGIC) { "Invalid archive magic bytes." }
        val version = buf.int
        val len = buf.int
        require(len >= 0 && archive.size == 12 + len) { "Corrupt archive payload length." }
        val payload = ByteArray(len)
        buf.get(payload)
        return version to payload
    }
}
