package com.zalmoxis.app.ui

internal sealed interface ChatMarkdownBlock {
    data class Paragraph(val text: String) : ChatMarkdownBlock
    data class Heading(val level: Int, val text: String) : ChatMarkdownBlock
    data class UnorderedList(val items: List<String>) : ChatMarkdownBlock
    data class OrderedList(val items: List<Pair<Int, String>>) : ChatMarkdownBlock
    data class Code(val language: String?, val source: String) : ChatMarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : ChatMarkdownBlock
}

internal enum class ChatInlineStyle { PLAIN, BOLD, ITALIC, BOLD_ITALIC, CODE }
internal data class ChatInlineRun(val text: String, val style: ChatInlineStyle)

internal enum class ChatCodeStyle { PLAIN, KEYWORD, STRING, COMMENT, NUMBER }
internal data class ChatCodeRun(val text: String, val style: ChatCodeStyle)

internal object ChatMarkdownParser {
    private val fenceStart = Regex("""^\s*(\x60{3,}|~{3,})(.*)$""")
    private val heading = Regex("""^\s{0,3}(#{1,6})\s+(.+?)\s*#*\s*$""")
    private val unordered = Regex("""^\s{0,3}[-*+]\s+(.+)$""")
    private val ordered = Regex("""^\s{0,3}(\d+)[.)]\s+(.+)$""")
    private val tableSeparatorCell = Regex(""":?-{3,}:?""")
    private val inlineToken = Regex(
        """(\*\*\*[^*\n]+?\*\*\*|___[^_\n]+?___|\*\*[^*\n]+?\*\*|__[^_\n]+?__|\x60[^\x60\n]+\x60|\*[^*\n]+?\*|_[^_\n]+?_)"""
    )

    fun parse(markdown: String): List<ChatMarkdownBlock> {
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = mutableListOf<ChatMarkdownBlock>()
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            if (line.isBlank()) {
                index++
                continue
            }

            val fence = fenceStart.matchEntire(line)
            if (fence != null) {
                val marker = fence.groupValues[1]
                val markerChar = marker.first()
                val language = fence.groupValues[2].trim().substringBefore(' ').takeIf { it.isNotBlank() }
                val codeLines = mutableListOf<String>()
                index++
                while (index < lines.size && !isClosingFence(lines[index], markerChar, marker.length)) {
                    codeLines += lines[index]
                    index++
                }
                if (index < lines.size) index++
                blocks += ChatMarkdownBlock.Code(language, codeLines.joinToString("\n"))
                continue
            }

            val headingMatch = heading.matchEntire(line)
            if (headingMatch != null) {
                blocks += ChatMarkdownBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2])
                index++
                continue
            }

            if (index + 1 < lines.size && line.contains('|') && isTableSeparator(lines[index + 1])) {
                val headers = splitTableRow(line)
                index += 2
                val rows = mutableListOf<List<String>>()
                while (index < lines.size && lines[index].contains('|') && lines[index].isNotBlank()) {
                    rows += splitTableRow(lines[index])
                    index++
                }
                blocks += ChatMarkdownBlock.Table(headers, rows)
                continue
            }

            if (unordered.matches(line)) {
                val items = mutableListOf<String>()
                while (index < lines.size) {
                    val match = unordered.matchEntire(lines[index]) ?: break
                    items += match.groupValues[1]
                    index++
                }
                blocks += ChatMarkdownBlock.UnorderedList(items)
                continue
            }

            if (ordered.matches(line)) {
                val items = mutableListOf<Pair<Int, String>>()
                while (index < lines.size) {
                    val match = ordered.matchEntire(lines[index]) ?: break
                    items += (match.groupValues[1].toIntOrNull() ?: 1) to match.groupValues[2]
                    index++
                }
                blocks += ChatMarkdownBlock.OrderedList(items)
                continue
            }

            val paragraph = mutableListOf<String>()
            while (index < lines.size && lines[index].isNotBlank() && !startsBlock(lines, index)) {
                paragraph += lines[index]
                index++
            }
            if (paragraph.isEmpty()) {
                // Unknown or malformed syntax remains visible as literal source.
                blocks += ChatMarkdownBlock.Paragraph(line)
                index++
            } else {
                blocks += ChatMarkdownBlock.Paragraph(paragraph.joinToString("\n"))
            }
        }
        return blocks
    }

    fun parseInline(text: String): List<ChatInlineRun> {
        val runs = mutableListOf<ChatInlineRun>()
        var cursor = 0
        for (match in inlineToken.findAll(text)) {
            if (match.range.first > cursor) runs += ChatInlineRun(text.substring(cursor, match.range.first), ChatInlineStyle.PLAIN)
            val token = match.value
            val style = when {
                token.startsWith("***") || token.startsWith("___") -> ChatInlineStyle.BOLD_ITALIC
                token.startsWith("**") || token.startsWith("__") -> ChatInlineStyle.BOLD
                token.firstOrNull() == 96.toChar() -> ChatInlineStyle.CODE
                else -> ChatInlineStyle.ITALIC
            }
            val delimiterLength = when (style) {
                ChatInlineStyle.BOLD_ITALIC -> 3
                ChatInlineStyle.BOLD -> 2
                else -> 1
            }
            runs += ChatInlineRun(token.substring(delimiterLength, token.length - delimiterLength), style)
            cursor = match.range.last + 1
        }
        if (cursor < text.length) runs += ChatInlineRun(text.substring(cursor), ChatInlineStyle.PLAIN)
        if (runs.isEmpty() && text.isNotEmpty()) runs += ChatInlineRun(text, ChatInlineStyle.PLAIN)
        return runs
    }

    private fun isClosingFence(line: String, markerChar: Char, minimumLength: Int): Boolean {
        val candidate = line.trim()
        return candidate.length >= minimumLength && candidate.all { it == markerChar }
    }

    private fun isTableSeparator(line: String): Boolean {
        if (!line.contains('|')) return false
        val cells = splitTableRow(line)
        return cells.isNotEmpty() && cells.all { tableSeparatorCell.matches(it.replace(" ", "")) }
    }

    private fun splitTableRow(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split('|').map(String::trim)

    private fun startsBlock(lines: List<String>, index: Int): Boolean =
        fenceStart.matches(lines[index]) ||
            heading.matches(lines[index]) ||
            unordered.matches(lines[index]) ||
            ordered.matches(lines[index]) ||
            (index + 1 < lines.size && lines[index].contains('|') && isTableSeparator(lines[index + 1]))
}
