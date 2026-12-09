package com.zalmoxis.app

import java.nio.charset.StandardCharsets

/**
 * Bounds user text plus optional context before it reaches a model context window.
 * UTF-8 bytes are used as a conservative token upper bound for byte-fallback tokenizers.
 */
internal object ConversationPromptBudget {
    private const val REQUEST_HEADER = "User request:\n"
    private const val CONTEXT_HEADER = "Additional context:\n"
    private const val HISTORY_HEADER = "Previous conversation:\n"

    fun compose(
        currentRequest: String,
        additionalContext: String = "",
        historyContext: String = "",
        maxUtf8Bytes: Int,
    ): String {
        require(currentRequest.isNotBlank()) { "Enter a message first." }
        require(maxUtf8Bytes > 0) { "The selected model has no available input context." }
        val request = REQUEST_HEADER + currentRequest
        val requestBytes = utf8Size(request)
        require(requestBytes <= maxUtf8Bytes) {
            "This message is too long for the selected model's context. Shorten it and try again."
        }

        val output = StringBuilder(request)
        var remaining = maxUtf8Bytes - requestBytes

        fun appendIfItFits(header: String, value: String) {
            if (value.isBlank()) return
            val section = "\n\n" + header + value
            val bytes = utf8Size(section)
            if (bytes <= remaining) {
                output.append(section)
                remaining -= bytes
            }
        }

        appendIfItFits(CONTEXT_HEADER, additionalContext)
        appendHistoryTail(historyContext)
        return output.toString()
    }

    private fun appendHistoryTail(history: String) {
        if (history.isBlank()) return
        val sectionHeader = "\\n\\n" + HISTORY_HEADER
        val headerBytes = utf8Size(sectionHeader)
        if (headerBytes >= remaining) return
        val available = remaining - headerBytes
        val omissionMarker = "[Earlier conversation omitted]\\n"
        val fullHistoryFits = utf8Size(history) <= available
        val marker = if (fullHistoryFits) "" else omissionMarker
        val historyBudget = (available - utf8Size(marker)).coerceAtLeast(0)
        val tail = tailWithinUtf8Budget(history, historyBudget)
        if (tail.isBlank()) return
        output.append(sectionHeader).append(marker).append(tail)
        remaining -= headerBytes + utf8Size(marker) + utf8Size(tail)
    }

    private fun tailWithinUtf8Budget(value: String, maxBytes: Int): String {
        var start = value.length
        var usedBytes = 0
        while (start > 0) {
            val codePoint = value.codePointBefore(start)
            val chars = Character.charCount(codePoint)
            val nextStart = start - chars
            val codePointBytes = utf8Size(value.substring(nextStart, start))
            if (usedBytes + codePointBytes > maxBytes) break
            usedBytes += codePointBytes
            start = nextStart
        }
        return value.substring(start)
    }

    internal fun utf8Size(value: String): Int =
        value.toByteArray(StandardCharsets.UTF_8).size
}
