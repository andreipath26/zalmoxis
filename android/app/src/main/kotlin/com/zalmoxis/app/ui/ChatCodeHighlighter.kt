package com.zalmoxis.app.ui

import java.util.Locale

/**
 * A bounded lexical highlighter for common languages. It colors lexical tokens only:
 * it does not parse grammar, resolve types, or attempt semantic highlighting.
 */
internal object ChatCodeHighlighter {
    private val aliases = mapOf(
        "kt" to "kotlin", "kotlin" to "kotlin",
        "java" to "java",
        "js" to "javascript", "javascript" to "javascript", "jsx" to "javascript",
        "ts" to "typescript", "typescript" to "typescript", "tsx" to "typescript",
        "py" to "python", "python" to "python",
        "sh" to "shell", "bash" to "shell", "shell" to "shell", "zsh" to "shell",
        "json" to "json",
        "sql" to "sql",
    )

    private val keywords = mapOf(
        "kotlin" to setOf("as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in", "interface", "is", "null", "object", "package", "return", "super", "this", "throw", "true", "try", "typealias", "val", "var", "when", "while", "suspend", "data", "sealed", "enum", "override", "private", "public", "internal", "import", "const", "lateinit"),
        "java" to setOf("abstract", "boolean", "break", "class", "continue", "else", "enum", "extends", "false", "final", "for", "if", "implements", "import", "instanceof", "interface", "new", "null", "package", "private", "protected", "public", "return", "static", "super", "this", "throw", "true", "try", "void", "while", "var"),
        "javascript" to setOf("async", "await", "break", "case", "class", "const", "continue", "default", "else", "export", "extends", "false", "for", "function", "if", "import", "in", "let", "new", "null", "return", "static", "super", "switch", "this", "throw", "true", "try", "typeof", "var", "while", "yield"),
        "typescript" to setOf("async", "await", "break", "case", "class", "const", "continue", "default", "else", "export", "extends", "false", "for", "function", "if", "import", "in", "interface", "let", "new", "null", "private", "public", "readonly", "return", "static", "super", "switch", "this", "throw", "true", "try", "type", "typeof", "var", "while", "yield"),
        "python" to setOf("and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del", "elif", "else", "except", "false", "finally", "for", "from", "global", "if", "import", "in", "is", "lambda", "none", "nonlocal", "not", "or", "pass", "raise", "return", "true", "try", "while", "with", "yield"),
        "shell" to setOf("case", "do", "done", "elif", "else", "esac", "false", "fi", "for", "function", "if", "in", "then", "true", "while"),
        "sql" to setOf("alter", "and", "as", "begin", "by", "case", "commit", "create", "delete", "drop", "else", "end", "from", "group", "having", "insert", "into", "join", "not", "null", "on", "or", "order", "select", "set", "table", "then", "true", "update", "values", "where"),
        "json" to setOf("false", "null", "true"),
    )

    fun highlight(source: String, language: String?): List<ChatCodeRun>? {
        val normalized = language?.lowercase(Locale.ROOT)?.let(aliases::get) ?: return null
        val languageKeywords = keywords[normalized].orEmpty()
        val runs = mutableListOf<ChatCodeRun>()
        var index = 0

        while (index < source.length) {
            val start = index
            val char = source[index]
            val style: ChatCodeStyle
            when {
                char == '"' || char.code == 39 || (char.code == 96 && normalized in setOf("javascript", "typescript")) -> {
                    index = scanQuoted(source, index, char)
                    style = ChatCodeStyle.STRING
                }
                normalized in setOf("kotlin", "java", "javascript", "typescript") && source.startsWith("//", index) -> {
                    index = endOfLine(source, index)
                    style = ChatCodeStyle.COMMENT
                }
                normalized in setOf("python", "shell") && char == '#' -> {
                    index = endOfLine(source, index)
                    style = ChatCodeStyle.COMMENT
                }
                normalized == "sql" && source.startsWith("--", index) -> {
                    index = endOfLine(source, index)
                    style = ChatCodeStyle.COMMENT
                }
                normalized in setOf("kotlin", "java", "javascript", "typescript", "sql") && source.startsWith("/*", index) -> {
                    val closing = source.indexOf("*/", index + 2)
                    index = if (closing < 0) source.length else closing + 2
                    style = ChatCodeStyle.COMMENT
                }
                char.isDigit() -> {
                    index++
                    while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_' || source[index] == '.')) index++
                    style = ChatCodeStyle.NUMBER
                }
                char.isLetter() || char == '_' -> {
                    index++
                    while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_')) index++
                    val word = source.substring(start, index)
                    val comparable = if (normalized in setOf("python", "shell", "sql", "json")) word.lowercase(Locale.ROOT) else word
                    style = if (comparable in languageKeywords) ChatCodeStyle.KEYWORD else ChatCodeStyle.PLAIN
                }
                else -> {
                    index++
                    style = ChatCodeStyle.PLAIN
                }
            }
            appendRun(runs, source.substring(start, index), style)
        }
        return runs
    }

    private fun endOfLine(source: String, start: Int): Int {
        val newline = source.indexOf(10.toChar(), start)
        return if (newline < 0) source.length else newline
    }

    private fun scanQuoted(source: String, start: Int, quote: Char): Int {
        var index = start + 1
        while (index < source.length) {
            if (source[index].code == 92) {
                index = (index + 2).coerceAtMost(source.length)
            } else if (source[index] == quote) {
                return index + 1
            } else {
                index++
            }
        }
        return source.length
    }

    private fun appendRun(runs: MutableList<ChatCodeRun>, text: String, style: ChatCodeStyle) {
        if (text.isEmpty()) return
        val previous = runs.lastOrNull()
        if (previous?.style == style) runs[runs.lastIndex] = previous.copy(text = previous.text + text)
        else runs += ChatCodeRun(text, style)
    }
}
