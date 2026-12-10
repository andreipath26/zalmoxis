package com.zalmoxis.app

/** Incremental adapter around Gallery's sentence segmentation for live speech playback. */
internal class VoicePhraseBuffer(private val maxChars: Int = 180) {
    private val pending = StringBuilder()

    init { require(maxChars >= 32) }

    fun append(delta: String): List<String> {
        pending.append(delta)
        val output = mutableListOf<String>()
        val chunks = TtsTextNormalizer.segmentTextIntoChunks(
            pending.toString(),
            includeIncompleteTail = false,
        )
        if (chunks.isNotEmpty()) {
            output += chunks.map { it.text }
            pending.delete(0, chunks.last().endIndex)
        }

        // Streaming is a Zalmoxis addition: release a long unfinished sentence in a
        // word-preserving phrase while retaining Gallery's normalizer for final speech cleanup.
        while (pending.length >= maxChars) {
            val cut = (maxChars downTo maxChars / 2)
                .firstOrNull { pending[it - 1].isWhitespace() } ?: maxChars
            val phrase = pending.substring(0, cut).trim()
            pending.delete(0, cut)
            if (phrase.isNotEmpty()) output += phrase
        }
        return output
    }

    fun finish(): String? = pending.toString().trim().takeIf { it.isNotEmpty() }
        .also { pending.clear() }
}
