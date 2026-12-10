package com.zalmoxis.app.knowledge

import android.content.Context
import com.zalmoxis.app.DocumentIngestionPolicy
import com.zalmoxis.app.IngestionResult
import com.zalmoxis.app.LocalMemoryCore
import com.zalmoxis.app.MemoryLayer
import com.zalmoxis.app.MemoryScopePolicy
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Unifies structured document ingestion (DOCX, PDF, EML, ICS, VCF, OPML, ZIP, CSV/TSV, source code, TXT/MD)
 * into LocalMemoryCore & SQLite FTS5 with SHA-256 deduplication and citation preservation.
 */
data class StructuredIngestionSummary(
    val filename: String,
    val sha256: String,
    val deduplicated: Boolean,
    val memoryNodeId: String?,
    val extractedChars: Int,
    val entitiesCount: Int,
    val obligationsCount: Int,
    val citationRef: String,
)

object StructuredKnowledgeIngestionCoordinator {

    suspend fun ingestBytesIntoMemory(
        context: Context,
        filename: String,
        bytes: ByteArray,
    ): StructuredIngestionSummary {
        val core = LocalMemoryCore(context)
        return try {
            ingestBytesWithCore(core, filename, bytes)
        } finally {
            core.close()
        }
    }

    internal suspend fun ingestBytesWithCore(
        core: LocalMemoryCore,
        filename: String,
        bytes: ByteArray,
    ): StructuredIngestionSummary {
        require(bytes.isNotEmpty()) { "Selected document is empty." }
        val sha256 = sha256Hex(bytes)
        val citationRef = "knowledge://$filename#${sha256.take(12)}"

        // Incremental deduplication against active local memory nodes by provenance_sha256
        val existingNodes = core.listNodes(
            userId = MemoryScopePolicy.PERSONAL_USER,
            clientId = MemoryScopePolicy.PERSONAL_CLIENT,
            limit = 500,
        )
        val duplicate = existingNodes.firstOrNull { it.provenanceSha256 == sha256 }
        if (duplicate != null) {
            return StructuredIngestionSummary(
                filename = filename,
                sha256 = sha256,
                deduplicated = true,
                memoryNodeId = duplicate.id,
                extractedChars = duplicate.content.length,
                entitiesCount = 0,
                obligationsCount = 0,
                citationRef = duplicate.sourceUri ?: citationRef,
            )
        }

        val ext = filename.substringAfterLast('.', "").lowercase()
        val ingestionResult: IngestionResult = when (ext) {
            "pdf" -> {
                require(!EncryptedPdfDetector.isEncryptedPdf(bytes)) {
                    "Encrypted PDFs are rejected; unlock before importing."
                }
                DocumentIngestionPolicy.parsePdfBytes(bytes, filename)
            }
            "docx" -> DocumentIngestionPolicy.parseDocxBytes(bytes, filename)
            "zip" -> {
                val combined = extractZipText(bytes)
                DocumentIngestionPolicy.parsePlainTextOrMarkdown(combined, filename)
            }
            else -> {
                val decoded = bytes.toString(StandardCharsets.UTF_8)
                DocumentIngestionPolicy.parsePlainTextOrMarkdown(decoded, filename)
            }
        }

        val summaryText = buildString {
            append("[${ingestionResult.documentClass.name}] $filename")
            append(" | citation=$citationRef")
            append(" | sha256=${sha256.take(16)}\n")
            append(ingestionResult.extractedText.take(4000))
        }.trim()

        val saved = core.saveNode(
            layer = MemoryLayer.SEMANTIC_FACT,
            userId = MemoryScopePolicy.PERSONAL_USER,
            clientId = MemoryScopePolicy.PERSONAL_CLIENT,
            content = summaryText,
            sourceType = "structured_ingestion",
            sourceUri = citationRef,
            provenanceSha256 = sha256,
        )

        return StructuredIngestionSummary(
            filename = filename,
            sha256 = sha256,
            deduplicated = false,
            memoryNodeId = saved.id,
            extractedChars = ingestionResult.extractedText.length,
            entitiesCount = ingestionResult.entities.size,
            obligationsCount = ingestionResult.obligations.size,
            citationRef = citationRef,
        )
    }

    private fun extractZipText(bytes: ByteArray): String {
        val sb = StringBuilder()
        var totalEntries = 0
        var totalChars = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null && totalEntries < 40 && totalChars < 64_000) {
                if (!entry.isDirectory) {
                    val safeName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                    val ext = safeName.substringAfterLast('.', "").lowercase()
                    if (ext in setOf("txt", "md", "csv", "tsv", "json", "xml", "eml", "ics", "vcf", "opml", "kt", "py", "ts", "js")) {
                        val content = zis.readBytes().toString(StandardCharsets.UTF_8).take(8_000)
                        if (content.isNotBlank()) {
                            sb.append("=== ").append(safeName).append(" ===\n").append(content).append("\n\n")
                            totalChars += content.length
                            totalEntries++
                        }
                    }
                }
                entry = zis.nextEntry
            }
        }
        return sb.toString().ifBlank { "Archive contained no indexed text files." }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
