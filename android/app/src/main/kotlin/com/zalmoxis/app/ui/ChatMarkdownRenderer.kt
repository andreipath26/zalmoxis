package com.zalmoxis.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun ChatMarkdownContent(content: String, modifier: Modifier = Modifier) {
    val blocks = remember(content) {
        runCatching { ChatMarkdownParser.parse(content) }
            .getOrElse { listOf(ChatMarkdownBlock.Paragraph(content)) }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is ChatMarkdownBlock.Paragraph -> InlineMarkdownText(block.text, MaterialTheme.typography.bodyLarge)
                is ChatMarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    InlineMarkdownText(
                        text = block.text,
                        style = style,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                is ChatMarkdownBlock.UnorderedList -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.items.forEach { item ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            Text("•", style = MaterialTheme.typography.bodyLarge)
                            InlineMarkdownText(item, MaterialTheme.typography.bodyLarge, Modifier.weight(1f))
                        }
                    }
                }
                is ChatMarkdownBlock.OrderedList -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    block.items.forEach { (number, item) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            Text("$number.", style = MaterialTheme.typography.bodyLarge)
                            InlineMarkdownText(item, MaterialTheme.typography.bodyLarge, Modifier.weight(1f))
                        }
                    }
                }
                is ChatMarkdownBlock.Code -> CodeBlock(block)
                is ChatMarkdownBlock.Table -> MarkdownTable(block)
            }
        }
    }
}

@Composable
private fun InlineMarkdownText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val runs = remember(text) { ChatMarkdownParser.parseInline(text) }
    val annotated = buildAnnotatedString {
        runs.forEach { run ->
            val span = when (run.style) {
                ChatInlineStyle.PLAIN -> SpanStyle()
                ChatInlineStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                ChatInlineStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                ChatInlineStyle.BOLD_ITALIC -> SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
                ChatInlineStyle.CODE -> SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    background = MaterialTheme.colorScheme.surface,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            pushStyle(span)
            append(run.text)
            pop()
        }
    }
    Text(text = annotated, modifier = modifier, style = style)
}

@Composable
private fun CodeBlock(block: ChatMarkdownBlock.Code) {
    val context = LocalContext.current
    var copied by remember(block.source) { mutableStateOf(false) }
    val runs = remember(block.source, block.language) {
        ChatCodeHighlighter.highlight(block.source, block.language)
            ?: listOf(ChatCodeRun(block.source, ChatCodeStyle.PLAIN))
    }
    val annotated = buildAnnotatedString {
        runs.forEach { run ->
            val color = when (run.style) {
                ChatCodeStyle.PLAIN -> MaterialTheme.colorScheme.onSurface
                ChatCodeStyle.KEYWORD -> MaterialTheme.colorScheme.primary
                ChatCodeStyle.STRING -> MaterialTheme.colorScheme.tertiary
                ChatCodeStyle.COMMENT -> MaterialTheme.colorScheme.onSurfaceVariant
                ChatCodeStyle.NUMBER -> MaterialTheme.colorScheme.secondary
            }
            pushStyle(SpanStyle(color = color))
            append(run.text)
            pop()
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 4.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(block.language?.ifBlank { null } ?: "Code", style = MaterialTheme.typography.labelSmall)
                TextButton(
                    modifier = Modifier.semantics {
                        contentDescription = if (copied) "Code block copied" else "Copy code block"
                    },
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Code block", block.source))
                        copied = true
                    },
                ) { Text(if (copied) "Copied" else "Copy code") }
            }
            Text(
                text = annotated,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
        }
    }
}

@Composable
private fun MarkdownTable(table: ChatMarkdownBlock.Table) {
    Column(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MarkdownTableRow(table.headers, header = true)
        table.rows.forEach { row -> MarkdownTableRow(row, header = false) }
    }
}

@Composable
private fun MarkdownTableRow(cells: List<String>, header: Boolean) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = (if (header) "Table header: " else "Table row: ") + cells.joinToString(", ")
        },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        cells.forEach { cell ->
            Surface(
                modifier = Modifier.widthIn(min = 88.dp),
                shape = MaterialTheme.shapes.extraSmall,
                color = if (header) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                InlineMarkdownText(
                    text = cell,
                    style = if (header) MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    else MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        .then(if (header) Modifier.semantics { heading() } else Modifier),
                )
            }
        }
    }
}
