package com.zalmoxis.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatMarkdownRenderingTest {
    @Test
    fun parsesCommonHeadingsListsAndInlineEmphasis() {
        val blocks = ChatMarkdownParser.parse(
            "# Heading\\n\\n- first **bold**\\n- second *italic*\\n\\n1. one\\n2. two"
        )

        assertEquals(ChatMarkdownBlock.Heading(1, "Heading"), blocks[0])
        val unordered = blocks[1] as ChatMarkdownBlock.UnorderedList
        assertEquals(listOf("first **bold**", "second *italic*"), unordered.items)
        val runs = ChatMarkdownParser.parseInline(unordered.items.first())
        assertEquals(ChatInlineStyle.BOLD, runs[1].style)
        assertEquals("bold", runs[1].text)
        val ordered = blocks[2] as ChatMarkdownBlock.OrderedList
        assertEquals(listOf(1 to "one", 2 to "two"), ordered.items)
    }

    @Test
    fun parsesFencedCodeAndAppliesLanguageAwareLexicalStyles() {
        val blocks = ChatMarkdownParser.parse(
            "~~~kotlin\\nval answer = \\"hello\\" // note\\n~~~"
        )
        val code = blocks.single() as ChatMarkdownBlock.Code
        assertEquals("kotlin", code.language)
        assertEquals("val answer = \\"hello\\" // note", code.source)

        val runs = ChatCodeHighlighter.highlight(code.source, code.language).orEmpty()
        assertTrue(runs.any { it.text == "val" && it.style == ChatCodeStyle.KEYWORD })
        assertTrue(runs.any { it.text == "\\"hello\\"" && it.style == ChatCodeStyle.STRING })
        assertTrue(runs.any { it.text.contains("// note") && it.style == ChatCodeStyle.COMMENT })
        assertNull(ChatCodeHighlighter.highlight("echo hello", "unknown-language"))
    }

    @Test
    fun parsesBasicTablesAndLeavesMalformedMarkdownVisible() {
        val table = ChatMarkdownParser.parse("| Name | Count |\\n| --- | ---: |\\n| apples | 3 |").single()
        assertEquals(
            ChatMarkdownBlock.Table(
                headers = listOf("Name", "Count"),
                rows = listOf(listOf("apples", "3")),
            ),
            table,
        )

        val malformed = ChatMarkdownParser.parse("unclosed **bold and | pipes")
        assertEquals(listOf(ChatMarkdownBlock.Paragraph("unclosed **bold and | pipes")), malformed)
        assertEquals(
            listOf(ChatInlineRun("unclosed **bold", ChatInlineStyle.PLAIN)),
            ChatMarkdownParser.parseInline("unclosed **bold"),
        )
    }

    @Test
    fun unclosedFenceIsRenderedAsCodeWithoutDroppingContent() {
        val parsed = ChatMarkdownParser.parse("~~~python\\nprint('safe')").single()
        assertEquals(ChatMarkdownBlock.Code("python", "print('safe')"), parsed)
    }
}
