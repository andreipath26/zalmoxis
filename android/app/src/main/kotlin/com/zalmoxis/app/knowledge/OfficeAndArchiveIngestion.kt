package com.zalmoxis.app.knowledge

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Knowledge Ingestion Expansion — Part 1 (#1–#3, #12–#15):
 * Office/EPUB, Tabular Profiler, Encrypted PDF Detection, Codebase/OpenAPI,
 * Zip-Slip/Zip-Bomb Safe Extractor, Media Metadata, and Incremental Semantic Chunking.
 */

// #1: Pure-Kotlin DOCX / PPTX / XLSX / EPUB parser
private fun readBoundedEntry(stream: ZipInputStream, limit: Long): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = stream.read(buffer)
        if (n < 0) break
        require(out.size().toLong()+n <= limit) { "Archive exceeds decompression budget." }
        out.write(buffer,0,n)
    }
    return out.toByteArray()
}

object OfficeDocumentParser {
    private val xmlTagRegex = Regex("""<[^>]+>""")

    fun extractTextFromOfficeZip(fileName: String, zipBytes: ByteArray): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val collected = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            var totalRead = 0L
            var entryCount = 0
            while (entry != null) {
                require(++entryCount <= 200) { "Too many archive entries." }
                val name = entry.name.lowercase(Locale.US)
                val matchesTarget = when (ext) {
                    "docx" -> name == "word/document.xml"
                    "pptx" -> (name.startsWith("ppt/slides/slide") || name.startsWith("ppt/notesslides/notes")) && name.endsWith(".xml")
                    "xlsx" -> (name == "xl/sharedstrings.xml" || name.startsWith("xl/worksheets/sheet")) && name.endsWith(".xml")
                    "epub" -> name.endsWith(".xhtml") || name.endsWith(".html") || name.endsWith(".htm")
                    else -> false
                }
                val bytes = readBoundedEntry(zis,8L*1024*1024-totalRead)
                totalRead += bytes.size
                if (!entry.isDirectory && matchesTarget) {
                    val plain = bytes.toString(Charsets.UTF_8)
                        .replace(xmlTagRegex, " ")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    if (plain.isNotEmpty()) collected.add(plain)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return collected.joinToString("\n\n")
    }
}

// #2: CSV / TSV / JSONL Schema & Row Profiler
data class TabularProfile(
    val format: String,
    val rowCount: Int,
    val columns: Map<String, String>, // column -> inferred type ("numeric" | "date" | "text")
)

object TabularDataProfiler {
    private val numericRegex = Regex("""^-?\d+(?:\.\d+)?$""")
    private val dateRegex = Regex("""^\d{4}-\d{2}-\d{2}(?:[T ]\d{2}:\d{2}.*)?$""")

    fun profileCsvOrTsv(content: String, delimiter: Char = ','): TabularProfile {
        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return TabularProfile(if (delimiter == '\t') "tsv" else "csv", 0, emptyMap())
        val headers = lines.first().split(delimiter).map { it.trim().trim('"') }
        val rows = lines.drop(1).map { line -> line.split(delimiter).map { it.trim().trim('"') } }
        val colTypes = linkedMapOf<String, String>()
        headers.forEachIndexed { idx, col ->
            val values = rows.mapNotNull { it.getOrNull(idx)?.takeIf { v -> v.isNotEmpty() } }
            val type = when {
                values.isNotEmpty() && values.all { numericRegex.matches(it) } -> "numeric"
                values.isNotEmpty() && values.all { dateRegex.matches(it) } -> "date"
                else -> "text"
            }
            colTypes[col] = type
        }
        return TabularProfile(if (delimiter == '\t') "tsv" else "csv", rows.size, colTypes)
    }

    fun profileJsonl(content: String): TabularProfile {
        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val cols = linkedMapOf<String, String>()
        var count = 0
        for (line in lines) {
            val obj = runCatching { Json.parseToJsonElement(line) as? JsonObject }.getOrNull() ?: continue
            count++
            for ((k, v) in obj) {
                val isNum = v is JsonPrimitive && !v.isString && v.content.toDoubleOrNull() != null
                cols.putIfAbsent(k, if (isNum) "numeric" else "text")
            }
        }
        return TabularProfile("jsonl", count, cols)
    }
}

// #3: Encrypted PDF Detector (prompts in-memory without persisting password)
object EncryptedPdfDetector {
    fun isEncryptedPdf(pdfBytes: ByteArray): Boolean {
        if (pdfBytes.size < 8) return false
        val probe = pdfBytes.copyOfRange(0, minOf(pdfBytes.size, 64 * 1024)).toString(Charsets.ISO_8859_1)
        return probe.startsWith("%PDF-") && probe.contains("/Encrypt")
    }
}

// #12: Local Codebase & OpenAPI/Swagger Ingestor
data class CodeSymbolChunk(val filePath: String, val symbolName: String, val content: String)

object CodebaseAndOpenApiIngestor {
    private val symbolRegex = Regex("""(?m)^(?:fun|class|object|interface|def|async def|export function|pub fn)\s+([A-Za-z0-9_]+)""")

    fun shouldIgnore(path: String, gitignorePatterns: List<String>): Boolean =
        gitignorePatterns.any { pat ->
            val clean = pat.trim().trimEnd('/')
            clean.isNotEmpty() && path.split('/').any { seg -> seg == clean }
        }

    fun extractSymbols(filePath: String, source: String): List<CodeSymbolChunk> =
        symbolRegex.findAll(source).map { m ->
            val start = m.range.first
            val snippet = source.substring(start, minOf(source.length, start + 600))
            CodeSymbolChunk(filePath, m.groupValues[1], snippet)
        }.toList()

    fun extractOpenApiEndpoints(specText: String): List<String> =
        Regex("""(?m)^\s{2}(/[A-Za-z0-9_./{}-]+)\s*:""").findAll(specText).map { it.groupValues[1] }.toList()
}

// #13: Safe ZIP Archive Extractor (Zip-Slip + Zip-Bomb Guards)
data class ExtractedArchiveFile(val relativePath: String, val bytes: ByteArray)

object SafeZipArchiveExtractor {
    fun extract(
        zipBytes: ByteArray,
        maxEntries: Int = 200,
        maxTotalBytes: Long = 16L * 1024 * 1024,
    ): List<ExtractedArchiveFile> {
        val out = mutableListOf<ExtractedArchiveFile>()
        var totalBytes = 0L
        var entryCount = 0
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                require(entryCount++ < maxEntries) { "Archive exceeds max entry limit ($maxEntries)." }
                val name = entry.name.replace('\\', '/')
                require(!name.startsWith("/") && !name.split('/').contains("..")) {
                    "Blocked unsafe zip path traversal: $name"
                }
                val data = readBoundedEntry(zis,maxTotalBytes-totalBytes)
                totalBytes += data.size
                if (!entry.isDirectory) {
                    require(totalBytes <= maxTotalBytes) { "Archive exceeds max uncompressed size ($maxTotalBytes bytes)." }
                    out.add(ExtractedArchiveFile(name, data))
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return out
    }
}

// #14: Media (Audio/Video) Metadata & Transcript Ingestor
data class MediaIngestionRecord(val fileName: String, val mediaType: String, val durationSec: Int?, val transcriptText: String)

object MediaTranscriptMetadataIngestor {
    private val supportedMedia = setOf("mp3", "m4a", "wav", "mp4")

    fun isSupportedMedia(fileName: String): Boolean =
        supportedMedia.contains(fileName.substringAfterLast('.', "").lowercase(Locale.US))

    fun createRecord(fileName: String, durationSec: Int?, transcriptText: String): MediaIngestionRecord {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val kind = if (ext == "mp4") "video" else "audio"
        return MediaIngestionRecord(fileName, kind, durationSec, transcriptText.trim())
    }
}

// #15: Heading-Aware Semantic Chunker & Incremental SHA-256 Hash Registry
data class SemanticChunk(val heading: String?, val index: Int, val text: String)

object SemanticDocumentChunker {
    fun chunkMarkdown(markdown: String, maxChars: Int = 1000, overlapChars: Int = 120): List<SemanticChunk> {
        val lines = markdown.lines()
        val sections = mutableListOf<Pair<String?, StringBuilder>>()
        var currentHeading: String? = null
        var buf = StringBuilder()
        for (line in lines) {
            if (line.startsWith("#")) {
                if (buf.isNotBlank()) sections.add(currentHeading to buf)
                currentHeading = line.trimStart('#', ' ')
                buf = StringBuilder()
            } else {
                buf.append(line).append('\n')
            }
        }
        if (buf.isNotBlank()) sections.add(currentHeading to buf)
        val chunks = mutableListOf<SemanticChunk>()
        var idx = 0
        for ((heading, sb) in sections) {
            val text = sb.toString().trim()
            if (text.length <= maxChars) {
                chunks.add(SemanticChunk(heading, idx++, text))
            } else {
                var pos = 0
                while (pos < text.length) {
                    val end = minOf(pos + maxChars, text.length)
                    chunks.add(SemanticChunk(heading, idx++, text.substring(pos, end)))
                    if (end >= text.length) break
                    pos = (end - overlapChars).coerceAtLeast(pos + 1)
                }
            }
        }
        return chunks
    }
}

class IncrementalHashRegistry {
    private val hashes = linkedMapOf<String, String>()

    fun shouldReindex(path: String, contentBytes: ByteArray): Boolean {
        val sha = MessageDigest.getInstance("SHA-256").digest(contentBytes).joinToString("") { "%02x".format(it) }
        val prev = hashes[path]
        if (prev == sha) return false
        hashes[path] = sha
        return true
    }
}
