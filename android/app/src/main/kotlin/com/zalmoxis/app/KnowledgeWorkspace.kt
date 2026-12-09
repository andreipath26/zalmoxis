package com.zalmoxis.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

internal data class KnowledgeSource(
    val id: String, val name: String, val mimeType: String, val sizeBytes: Long,
    val sha256: String, val importedAtMillis: Long, val searchable: Boolean,
    val originUrl: String? = null, val originAdapter: String? = null,
    val fetchedAtMillis: Long? = null, val tainted: Boolean = false,
    val draft: Boolean = false, val citedUrls: List<String> = emptyList(),
)
internal data class KnowledgeMatch(val source: KnowledgeSource, val excerpt: String)

/** User-facing library category filter shared by the UI and its tests. */
internal fun matchesKnowledgeCategory(source: KnowledgeSource, selectedFilter: String): Boolean {
    val ext = source.name.substringAfterLast('.', "").lowercase()
    return when (selectedFilter) {
        "Documents" -> ext in setOf("pdf", "doc", "docx", "txt", "csv", "tsv", "json", "eml") ||
            source.mimeType == "application/pdf"
        "Books" -> ext in setOf("epub", "mobi", "azw", "azw3")
        "Notes" -> ext in setOf("md", "markdown", "txt")
        "Research" -> source.originUrl != null || source.draft
        else -> true
    }
}

internal fun selectedKnowledgeSourceHashes(items: List<KnowledgeSource>, selectedIds: Set<String>): List<String> =
    items.filter { it.id in selectedIds }.map { it.sha256 }.distinct()

internal object LocalKnowledgeVault {
    private const val MAX_INDEX_BYTES = 2L * 1024L * 1024L
    private fun root(context: Context) = File(context.filesDir, "knowledge-vault")
    private fun sources(context: Context) = File(root(context), "sources").apply { mkdirs() }
    private fun metadata(context: Context) = File(root(context), "metadata").apply { mkdirs() }

    fun list(context: Context): List<KnowledgeSource> =
        metadata(context).listFiles { file -> file.extension == "json" }.orEmpty()
            .mapNotNull { file ->
                runCatching {
                    val json = JSONObject(file.readText())
                    val sourceFile = File(sources(context), json.getString("stored_name"))
                    if (!sourceFile.isFile) return@runCatching null
                    KnowledgeSource(
                        json.getString("id"), json.getString("name"),
                        json.optString("mime_type", "application/octet-stream"),
                        json.optLong("size_bytes", sourceFile.length()),
                        json.getString("sha256"), json.optLong("imported_at", 0L),
                        json.optBoolean("searchable", false),
                        json.optString("origin_url").takeIf { it.startsWith("https://") },
                        json.optString("source_adapter").takeIf { it.isNotBlank() },
                        json.optLong("fetched_at").takeIf { it > 0 },
                        json.optBoolean("tainted", false),
                        json.optString("origin_type") == "ai_research_draft",
                        json.optJSONArray("source_urls")?.let { urls ->
                            (0 until urls.length()).map { urls.optString(it) }
                                .filter { GeneralWebResearch.validUrl(it) }
                        }.orEmpty(),
                    )
                }.getOrNull()
            }.sortedByDescending { it.importedAtMillis }

    suspend fun import(context: Context, uri: Uri): KnowledgeSource = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null } ?: "imported-source"
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val id = UUID.randomUUID().toString()
        val extension = name.substringAfterLast('.', "").takeIf { it.length in 1..12 }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
        val stored = "$id.$extension"
        val directory = sources(context)
        val temp = File(directory, "$stored.partial")
        val destination = File(directory, stored)
        try {
            resolver.openInputStream(uri).use { input ->
                val stream = requireNotNull(input) { "Could not read the selected source." }
                temp.outputStream().buffered().use { output -> val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 32L*1024*1024) { "Source exceeds 32 MB import limit." }
                        output.write(buffer,0,count)
                    } }
            }
            require(temp.isFile && temp.length() > 0L) { "The selected source is empty." }
            val digest = MessageDigest.getInstance("SHA-256")
            temp.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val sha = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
            val extLower = extension.lowercase()
            val visual = extLower in setOf("png","jpg","jpeg","webp","bmp","pdf")
            check(temp.renameTo(destination)) { "Could not safely save the selected source." }
            var extractedStructured = ""
            if (visual) {
                val extracted = if (extLower == "pdf") {
                    val pdfBytes = destination.readBytes()
                    require(!com.zalmoxis.app.knowledge.EncryptedPdfDetector.isEncryptedPdf(pdfBytes)) {
                        "Encrypted PDFs are rejected; unlock before importing."
                    }
                    runCatching { DocumentIngestionPolicy.extractPdfText(pdfBytes) }.getOrNull().orEmpty()
                } else ""
                if (extracted.isNotBlank()) {
                    extractedStructured = extracted
                    File(directory, "$id.extracted.txt").writeText(extracted.take(64000))
                } else {
                    try {
                        val text = ReachOcr.extract(destination)
                        if (text.isNotBlank()) File(directory, "$id.ocr.txt").writeText(text)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) { /* source remains available for manual review */ }
                }
            } else if (destination.length() <= MAX_INDEX_BYTES) {
                val candidateBytes = destination.readBytes()
                val structured = extractStructuredText(name, candidateBytes)
                if (!structured.isNullOrBlank()) {
                    extractedStructured = structured
                    File(directory, "$id.extracted.txt").writeText(structured.take(64000))
                }
            }
            val searchable = (isText(name, mime) && destination.length() <= MAX_INDEX_BYTES) ||
                visual || extractedStructured.isNotBlank()
            val importedAt = System.currentTimeMillis()
            val receipt = JSONObject()
                .put("id", id).put("name", name).put("mime_type", mime)
                .put("stored_name", stored).put("size_bytes", destination.length())
                .put("sha256", sha).put("imported_at", importedAt).put("searchable", searchable)
            val receiptFile = File(metadata(context), "$id.json")
            val receiptTemp = File(metadata(context), "$id.json.partial")
            receiptTemp.writeText(receipt.toString())
            check(receiptTemp.renameTo(receiptFile)) { "Could not save the source receipt." }
            runCatching {
                LocalMemoryCore(context).use { core ->
                    core.saveNode(
                        layer = MemoryLayer.EPISODIC_EVENT,
                        userId = MemoryScopePolicy.PERSONAL_USER,
                        clientId = MemoryScopePolicy.PERSONAL_CLIENT,
                        content = "Imported Knowledge source: $name (sha256=${sha.take(16)}, ${destination.length()} bytes)",
                        sourceType = "knowledge_import",
                        sourceUri = "knowledge://$id",
                        provenanceSha256 = sha,
                    )
                }
            }
            KnowledgeSource(id, name, mime, destination.length(), sha, importedAt, searchable)
        } catch (error: Throwable) {
            temp.delete()
            destination.delete()
            File(directory, "$id.ocr.txt").delete()
            File(directory, "$id.extracted.txt").delete()
            File(metadata(context), "$id.json.partial").delete()
            throw error
        }
    }

    /** Explicit user-reviewed online research import with immutable source and provenance receipt. */
    suspend fun importResearch(
        context: Context,
        title: String,
        sourceUrl: String,
        adapter: String,
        fetchedAtMillis: Long,
        content: String,
    ): KnowledgeSource = withContext(Dispatchers.IO) {
        require(GeneralWebResearch.validUrl(sourceUrl)) { "Research origins must be HTTPS URLs." }
        val bytes = content.toByteArray(Charsets.UTF_8)
        require(bytes.isNotEmpty() && bytes.size <= MAX_INDEX_BYTES) {
            "This research excerpt is empty or exceeds the 2 MB local text index limit."
        }
        val id = UUID.randomUUID().toString()
        val safeTitle = title.take(120).ifBlank { "Research source" }
        val stored = "$id.txt"
        val temp = File(sources(context), "$stored.partial")
        val destination = File(sources(context), stored)
        val receiptFile = File(metadata(context), "$id.json")
        val receiptTemp = File(metadata(context), "$id.json.partial")
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte) }
        synchronized(this@LocalKnowledgeVault) {
        list(context).firstOrNull { it.sha256 == sha && it.originUrl == sourceUrl }?.let { return@withContext it }
        try {
            temp.writeBytes(bytes)
            check(temp.renameTo(destination)) { "Could not save research source." }
            val receipt = JSONObject()
                .put("id", id).put("name", safeTitle).put("mime_type", "text/plain")
                .put("stored_name", stored).put("size_bytes", bytes.size)
                .put("sha256", sha).put("imported_at", System.currentTimeMillis())
                .put("searchable", true).put("origin_type", "explicit_research")
                .put("origin_url", sourceUrl).put("source_adapter", adapter)
                .put("fetched_at", fetchedAtMillis).put("tainted", true)
            receiptTemp.writeText(receipt.toString())
            check(receiptTemp.renameTo(receiptFile)) { "Could not save research provenance." }
            KnowledgeSource(id, safeTitle, "text/plain", bytes.size.toLong(), sha,
                receipt.optLong("imported_at"), true, sourceUrl, adapter,
                fetchedAtMillis, true)
        } catch (error: Throwable) {
            temp.delete()
            destination.delete()
            receiptTemp.delete()
            receiptFile.delete()
            throw error
        }
        }
    }

    /** An editable, explicitly saved LLM synthesis draft, never a verified source or memory fact. */
    suspend fun importResearchDraft(
        context: Context,
        title: String,
        draftText: String,
        sourceUrls: List<String>,
    ): KnowledgeSource = withContext(Dispatchers.IO) {
        require(sourceUrls.isNotEmpty() && sourceUrls.size <= 8) {
            "Drafts require 1–8 public source citations."
        }
        require(sourceUrls.all { GeneralWebResearch.validUrl(it) }) {
            "Research drafts require public HTTPS source URLs."
        }
        val content = buildString {
            append("# AI-generated research draft — verify before relying on it\n")
            append("This is a model-generated interpretation, not a confirmed memory.\n\n")
            append(draftText.trim())
            append("\n\n## Public source links\n")
            sourceUrls.distinct().forEachIndexed { index, url ->
                append("[")
                append(index + 1)
                append("] ")
                append(url)
                append("\n")
            }
        }
        val bytes = content.toByteArray(Charsets.UTF_8)
        require(draftText.isNotBlank() && bytes.size <= MAX_INDEX_BYTES) {
            "Draft is empty or exceeds the local Knowledge text limit."
        }
        val id = UUID.randomUUID().toString()
        val stored = "$id.md"
        val temp = File(sources(context), "$stored.partial")
        val destination = File(sources(context), stored)
        val receiptFile = File(metadata(context), "$id.json")
        val receiptTemp = File(metadata(context), "$id.json.partial")
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte) }
        try {
            temp.writeBytes(bytes)
            check(temp.renameTo(destination)) { "Could not write the research draft." }
            val now = System.currentTimeMillis()
            val receipt = JSONObject()
                .put("id", id)
                .put("name", "AI draft · " + title.take(100))
                .put("mime_type", "text/markdown")
                .put("stored_name", stored)
                .put("size_bytes", bytes.size)
                .put("sha256", sha)
                .put("imported_at", now)
                .put("searchable", true)
                .put("origin_type", "ai_research_draft")
                .put("source_adapter", "local_inference")
                .put("source_urls", org.json.JSONArray(sourceUrls.distinct()))
                .put("tainted", true)
                .put("review_status", "unverified")
            receiptTemp.writeText(receipt.toString())
            check(receiptTemp.renameTo(receiptFile)) { "Could not write draft provenance." }
            KnowledgeSource(id, receipt.getString("name"), "text/markdown",
                bytes.size.toLong(), sha, now, true,
                originAdapter = "local_inference", tainted = true, draft = true,
                citedUrls = sourceUrls.distinct())
        } catch (error: Throwable) {
            temp.delete()
            destination.delete()
            receiptTemp.delete()
            receiptFile.delete()
            throw error
        }
    }

    suspend fun search(context: Context, query: String): List<KnowledgeMatch> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        val docs = ReachKnowledgeHistory.active(context,list(context)).asSequence().filter { it.searchable }.take(128).mapNotNull { source ->
            readIndexedTextSync(context,source)?.let { ReachKnowledgeIndex.Document(source,it.take(64000)) }
        }.toList()
        val neural = try { ReachNeuralEmbedding.scores(context,query,docs) } catch(e: kotlinx.coroutines.CancellationException) { throw e } catch(_: Exception) { emptyMap() }
        ReachKnowledgeIndex.search(query.trim(),docs,neural)
    }

    suspend fun exportResearch(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val rows = org.json.JSONArray()
        var budget = 0
        for (source in list(context).filter { it.originUrl != null && !it.draft }.take(100)) {
            val text = readIndexedTextSync(context,source) ?: continue
            val bytes = text.toByteArray(Charsets.UTF_8)
            if (budget+bytes.size>8*1024*1024) break
            budget += bytes.size
            rows.put(JSONObject().put("title",source.name).put("url",source.originUrl)
                .put("adapter",source.originAdapter ?: "research").put("fetched",source.fetchedAtMillis ?: source.importedAtMillis)
                .put("text",text).put("sha256",ReachPersistence.hash(text)))
        }
        val payload = JSONObject().put("format","zalmoxis-research-v1").put("sources",rows).toString()
        requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use { it.write(payload.toByteArray()) }
        rows.length()
    }

    suspend fun importResearchCollection(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val raw = requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while(true) {
                val n = input.read(buffer)
                if(n<0) break
                require(out.size()+n <= 16*1024*1024) { "Collection exceeds import limit." }
                out.write(buffer,0,n)
            }
            out.toString("UTF-8")
        }
        val x = JSONObject(raw)
        require(x.getString("format")=="zalmoxis-research-v1")
        val rows = x.getJSONArray("sources")
        require(rows.length()<=100)
        val validated = (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            val text = row.getString("text")
            require(GeneralWebResearch.validUrl(row.getString("url")) && text.isNotBlank() &&
                text.toByteArray().size <= MAX_INDEX_BYTES && ReachPersistence.hash(text)==row.getString("sha256"))
            row
        }
        for (row in validated) {
            importResearch(context,row.getString("title"),row.getString("url"),"imported:"+row.optString("adapter").take(80),
                row.optLong("fetched",System.currentTimeMillis()).coerceIn(1L,System.currentTimeMillis()),row.getString("text"))
        }
        validated.size
    }

    /** Export the original imported bytes only after rechecking the immutable receipt digest. */
    suspend fun exportOriginal(context: Context, source: KnowledgeSource, destination: Uri): Long = withContext(Dispatchers.IO) {
        val receiptFile = File(metadata(context), "${source.id}.json")
        val receipt = JSONObject(receiptFile.readText())
        val storedName = receipt.getString("stored_name")
        require(storedName.startsWith("${source.id}.") && !storedName.contains('/') && !storedName.contains('\\')) {
            "The saved source receipt has an invalid file name."
        }
        val sourceFile = File(sources(context), storedName)
        require(sourceFile.isFile && sourceFile.parentFile?.canonicalFile == sources(context).canonicalFile) {
            "The original source file is no longer available."
        }
        val digest = MessageDigest.getInstance("SHA-256")
        sourceFile.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val sha = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        require(sourceFile.length() == source.sizeBytes && sha.equals(source.sha256, true) &&
            receipt.optString("sha256").equals(source.sha256, true)) {
            "The saved source failed its SHA-256 integrity check."
        }
        val output = requireNotNull(context.contentResolver.openOutputStream(destination, "wt")) {
            "Could not open the selected export destination."
        }
        val bytes = sourceFile.inputStream().buffered().use { input ->
            output.buffered().use { out -> input.copyTo(out) }
        }
        require(bytes == source.sizeBytes) { "Exported source size did not match its saved receipt." }
        bytes
    }

    suspend fun related(context: Context): List<ReachKnowledgeIndex.Edge> = withContext(Dispatchers.IO) {
        val docs = list(context).asSequence().filter { it.searchable }.take(64).mapNotNull { source ->
            readIndexedTextSync(context,source)?.let { ReachKnowledgeIndex.Document(source,it.take(12000)) }
        }.toList()
        ReachKnowledgeIndex.graph(docs)
    }

    suspend fun delete(context: Context, source: KnowledgeSource): Boolean = withContext(Dispatchers.IO) {
        val receiptFile = File(metadata(context), "${source.id}.json")
        val receipt = runCatching { JSONObject(receiptFile.readText()) }.getOrNull()
            ?: return@withContext false
        val original = File(sources(context), receipt.optString("stored_name"))
        val sourceRemoved = !original.exists() || original.delete()
        File(sources(context), source.id + ".ocr.txt").delete()
        File(sources(context), source.id + ".extracted.txt").delete()
        val receiptRemoved = !receiptFile.exists() || receiptFile.delete()
        ReachKnowledgeHistory.invalidate(context)
        ReachValidity.removeSource(context, source.id)
        sourceRemoved && receiptRemoved && !original.exists() && !receiptFile.exists()
    }

    suspend fun readIndexedText(context: Context, source: KnowledgeSource): String? = withContext(Dispatchers.IO) {
        readIndexedTextSync(context, source)
    }

    internal fun extractStructuredText(name: String, bytes: ByteArray): String? {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "png", "jpg", "jpeg", "webp", "bmp" -> ""
            "docx" -> runCatching { DocumentIngestionPolicy.extractDocxText(bytes) }.getOrNull()
            "pdf" -> {
                require(!com.zalmoxis.app.knowledge.EncryptedPdfDetector.isEncryptedPdf(bytes)) {
                    "Encrypted PDFs are rejected."
                }
                runCatching { DocumentIngestionPolicy.extractPdfText(bytes) }.getOrNull()
            }
            "pptx", "xlsx", "epub" -> runCatching {
                com.zalmoxis.app.knowledge.OfficeDocumentParser.extractTextFromOfficeZip(name, bytes)
            }.getOrNull()
            "zip" -> {
                val entries = com.zalmoxis.app.knowledge.SafeZipArchiveExtractor.extract(bytes)
                entries.mapNotNull { entry ->
                    val innerExt = entry.relativePath.substringAfterLast('.', "").lowercase()
                    if (innerExt in setOf("txt", "md", "markdown", "json", "csv", "tsv", "xml", "html", "ics", "vcf")) {
                        val content = entry.bytes.toString(Charsets.UTF_8).trim()
                        if (content.isNotBlank()) "### ${entry.relativePath}\n$content" else null
                    } else null
                }.joinToString("\n\n").takeIf { it.isNotBlank() }
            }
            "ics" -> runCatching {
                com.zalmoxis.app.knowledge.CalendarAndContactsImporter.parseIcs(bytes.toString(Charsets.UTF_8))
                    .joinToString("\n") { "${it.summary} (${it.dtStart})" }
            }.getOrNull()
            "vcf" -> runCatching {
                com.zalmoxis.app.knowledge.CalendarAndContactsImporter.parseVcf(bytes.toString(Charsets.UTF_8))
                    .joinToString("\n") { c -> listOfNotNull(c.fullName, c.email, c.org).joinToString(" · ") }
            }.getOrNull()
            "eml" -> runCatching {
                val m = com.zalmoxis.app.knowledge.EmailArchiveImporter.parseEml(bytes.toString(Charsets.UTF_8))
                "Subject: ${m.subject}\nFrom: ${m.from}\nDate: ${m.date}\n\n${m.body}"
            }.getOrNull()
            "mbox" -> runCatching {
                com.zalmoxis.app.knowledge.EmailArchiveImporter.parseMbox(bytes.toString(Charsets.UTF_8))
                    .take(25)
                    .joinToString("\n\n---\n\n") { m -> "Subject: ${m.subject}\nFrom: ${m.from}\n${m.body}" }
            }.getOrNull()
            "opml" -> runCatching {
                com.zalmoxis.app.knowledge.RssAtomOpmlParser.parseOpml(bytes.toString(Charsets.UTF_8))
                    .joinToString("\n") { "${it.title}: ${it.xmlUrl}" }
            }.getOrNull()
            "rss", "atom", "xml" -> runCatching {
                val raw = bytes.toString(Charsets.UTF_8)
                val feed = com.zalmoxis.app.knowledge.RssAtomOpmlParser.parseFeedItems(raw)
                if (feed.isNotEmpty()) {
                    feed.joinToString("\n\n") { "${it.title} (${it.link})\n${it.summary}" }
                } else raw
            }.getOrNull()
            "enex" -> runCatching {
                com.zalmoxis.app.knowledge.NotesTakeoutImporter.parseEvernoteEnex(bytes.toString(Charsets.UTF_8))
                    .joinToString("\n\n") { "# ${it.title}\nTags: ${it.tags.joinToString(", ")}\n${it.body}" }
            }.getOrNull()
            "csv", "tsv" -> runCatching {
                val text = bytes.toString(Charsets.UTF_8)
                val profile = com.zalmoxis.app.knowledge.TabularDataProfiler.profileCsvOrTsv(text, if (ext == "tsv") '\t' else ',')
                "Tabular profile: ${profile.rowCount} rows, columns=${profile.columns.keys.joinToString(", ")}\n$text"
            }.getOrNull()
            "jsonl" -> runCatching {
                val text = bytes.toString(Charsets.UTF_8)
                val profile = com.zalmoxis.app.knowledge.TabularDataProfiler.profileJsonl(text)
                "JSONL profile: ${profile.rowCount} rows, keys=${profile.columns.keys.joinToString(", ")}\n$text"
            }.getOrNull()
            "html", "htm" -> runCatching {
                org.jsoup.Jsoup.parse(bytes.toString(Charsets.UTF_8)).apply { select("script,style,nav,iframe").remove() }.text()
            }.getOrNull()
            else -> runCatching { bytes.toString(Charsets.UTF_8) }.getOrNull()
        }?.takeIf { it.isNotBlank() }
    }

    private fun readIndexedTextSync(context: Context, source: KnowledgeSource): String? {
        if (!source.searchable) return null
        val receipt = runCatching {
            JSONObject(File(metadata(context), "${source.id}.json").readText())
        }.getOrNull() ?: return null
        val sourceFile = File(sources(context), receipt.optString("stored_name"))
        if (!sourceFile.isFile) return null
        val extractedCache = File(sources(context), source.id + ".extracted.txt")
        if (extractedCache.isFile) return runCatching { extractedCache.readText().take(64000) }.getOrNull()
        val ocr = File(sources(context), source.id + ".ocr.txt")
        if (ocr.isFile) return runCatching { ocr.readText().take(64000) }.getOrNull()
        return runCatching { extractStructuredText(source.name, sourceFile.readBytes()) }.getOrNull()
    }

    private fun isText(name: String, mime: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return mime.startsWith("text/") ||
            mime == "application/pdf" ||
            mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
            ext in setOf(
                "txt", "md", "markdown", "csv", "json", "xml", "eml", "mbox", "docx", "pdf",
                "vtt", "srt", "pptx", "xlsx", "epub", "html", "htm", "tsv", "jsonl",
                "zip", "ics", "vcf", "opml", "rss", "atom", "enex", "bib", "tex", "qif",
            )
    }
}

@Composable
internal fun KnowledgeWorkspace(
    busy: Boolean,
    onBusyChange: (Boolean) -> Unit,
    onStatus: (String) -> Unit,
    onCommitmentsUpdated: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val memoryStore = remember(context) { LocalMemoryCore(context) }
    var items by remember { mutableStateOf(emptyList<KnowledgeSource>()) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("All") }
    var matches by remember { mutableStateOf(emptyList<KnowledgeMatch>()) }
    var correctionTarget by remember { mutableStateOf<ReachClaimIndex.Observation?>(null) }
    var correctionFrom by remember { mutableStateOf("") }
    var correctionUntil by remember { mutableStateOf("") }
    var correctionNote by remember { mutableStateOf("") }
    var correctionError by remember { mutableStateOf("") }
    var correctionRevision by remember { mutableStateOf(0) }
    var claimGroups by remember { mutableStateOf(emptyList<ReachClaimIndex.Group>()) }
    var claimReviewRevision by remember { mutableStateOf(0) }
    var reviewedOnly by rememberSaveable { mutableStateOf(false) }
    var mentions by remember { mutableStateOf(emptyList<ReachKnowledgeHistory.Mention>()) }
    var sourceEdges by remember { mutableStateOf(emptyList<ReachKnowledgeIndex.Edge>()) }
    var pendingDelete by remember { mutableStateOf<KnowledgeSource?>(null) }
    var sourceDetails by remember { mutableStateOf<KnowledgeSource?>(null) }
    var sourcePreview by remember { mutableStateOf("") }
    var sourceExportTarget by remember { mutableStateOf<KnowledgeSource?>(null) }
    var selectedConceptSourceIds by remember { mutableStateOf(emptySet<String>()) }

    var activeSubTab by rememberSaveable { mutableStateOf("sources") }
    var retrievalOptionsOpen by rememberSaveable { mutableStateOf(false) }
    var wikiConcepts by remember { mutableStateOf(emptyList<com.zalmoxis.app.knowledge.KnowledgeConcept>()) }
    var newConceptTitle by rememberSaveable { mutableStateOf("") }
    var newConceptSummary by rememberSaveable { mutableStateOf("") }

    suspend fun refresh() {
        items = withContext(Dispatchers.IO) { LocalKnowledgeVault.list(context) }
        matches = LocalKnowledgeVault.search(context, query)
        wikiConcepts = memoryStore.listWikiConcepts(
            MemoryScopePolicy.PERSONAL_USER,
            MemoryScopePolicy.PERSONAL_CLIENT,
        )
    }
    LaunchedEffect(Unit) { runCatching { refresh() } }
    LaunchedEffect(query, items) {
        delay(250)
        matches = LocalKnowledgeVault.search(context, query)
    }

    LaunchedEffect(items, claimReviewRevision) { sourceEdges = LocalKnowledgeVault.related(context); mentions = ReachKnowledgeHistory.rebuild(context); claimGroups=ReachClaimIndex.rebuild(context) }

    var embeddingInstalled by remember { mutableStateOf(ReachNeuralEmbedding.available(context)) }
    val embeddingPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            try { ReachNeuralEmbedding.install(context,uri); embeddingInstalled=true; onStatus("Local neural embedding model validated and installed."); refresh() }
            catch(e: kotlinx.coroutines.CancellationException) { throw e }
            catch(_: Exception) { onStatus("Incompatible embedding model; lexical retrieval remains available.") }
        }
    }
    val collectionExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri!=null) scope.launch {
            try { onStatus("Exported "+LocalKnowledgeVault.exportResearch(context,uri)+" research sources.") }
            catch(e: kotlinx.coroutines.CancellationException) { throw e }
            catch(_: Exception) { onStatus("Research collection export failed.") }
        }
    }
    val originalSourceExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val source = sourceExportTarget
        sourceExportTarget = null
        if (uri != null && source != null) scope.launch {
            onBusyChange(true)
            try {
                val bytes = LocalKnowledgeVault.exportOriginal(context, source, uri)
                onStatus("Exported original source ${source.name} (${bytes} bytes) after SHA-256 verification.")
            } catch (error: Exception) {
                onStatus(error.message ?: "Could not export the original source.")
            } finally { onBusyChange(false) }
        }
    }

    fun openSourceDetails(source: KnowledgeSource) {
        sourceDetails = source
        sourcePreview = "Loading local preview…"
        scope.launch {
            sourcePreview = LocalKnowledgeVault.readIndexedText(context, source)?.take(1200)
                ?: "No text preview is available for this source."
        }
    }

    val collectionImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            try { onStatus("Imported "+LocalKnowledgeVault.importResearchCollection(context,uri)+" unverified research sources."); refresh() }
            catch(e: kotlinx.coroutines.CancellationException) { throw e }
            catch(_: Exception) { onStatus("Invalid or incomplete research collection.") }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            onBusyChange(true)
            onStatus("Importing selected sources into private storage…")
            scope.launch {
                try {
                    var count = 0
                    var failures = 0
                    var proposedCommitments = 0
                    val existingCommitments = memoryStore.listCommitments(
                        MemoryScopePolicy.PERSONAL_USER,
                        MemoryScopePolicy.PERSONAL_CLIENT,
                        includeClosed = false,
                    ).toMutableList()

                    uris.forEach { uri ->
                        val imported = runCatching { LocalKnowledgeVault.import(context, uri) }
                        imported.onSuccess { source ->
                            count += 1
                            // Run local zero-cloud document ingestion & extract candidate obligations
                            val text = LocalKnowledgeVault.readIndexedText(context, source)
                            if (!text.isNullOrBlank()) {
                                val ingestion = DocumentIngestionPolicy.parsePlainTextOrMarkdown(text, source.name)
                                val candidates = CommitmentEngine.extractFromDocument(ingestion, sourceRef = source.name)
                                candidates.forEach { candidate ->
                                    val conflict = CommitmentEngine.detectDuplicateOrConflict(candidate, existingCommitments)
                                    val saved = memoryStore.saveCommitment(
                                        MemoryScopePolicy.PERSONAL_USER,
                                        MemoryScopePolicy.PERSONAL_CLIENT,
                                        proposal = if (conflict != null) {
                                            candidate.copy(uncertaintyNote = conflict.reason)
                                        } else candidate,
                                        conflictWithId = conflict?.existingId,
                                    )
                                    existingCommitments += saved
                                    proposedCommitments += 1
                                }
                            }
                        }.onFailure { failures += 1 }
                    }
                    refresh()
                    if (proposedCommitments > 0) onCommitmentsUpdated()
                    val commitmentNotice = if (proposedCommitments > 0) {
                        " $proposedCommitments candidate commitment(s) queued in Today for your review."
                    } else ""
                    onStatus(
                        "$count source(s) saved locally; $failures failed.$commitmentNotice " +
                            "Only supported text/Markdown/EML files are indexed locally."
                    )
                } catch (error: Exception) {
                    onStatus(error.message ?: "Could not import selected sources.")
                } finally { onBusyChange(false) }
            }
        }
    }

    val visibleReviewCount = claimGroups.sumOf { group ->
        group.observations.count { observation ->
            val decision = ReachClaimReview.decision(context, observation)
            if (reviewedOnly) decision != ClaimReviewDecision.PENDING
            else ReachClaimReview.shouldShowInNeedsReview(decision)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Column {
                Text("Knowledge", style = MaterialTheme.typography.headlineMedium)
                Text(
                    when (activeSubTab) {
                        "wiki" -> "${wikiConcepts.size} saved knowledge pages"
                        "memory" -> "Personal memory"
                        "review" -> if (reviewedOnly) "$visibleReviewCount reviewed observations" else "$visibleReviewCount observations to review"
                        "related" -> "${sourceEdges.size} local source connections"
                        else -> "${items.size} saved sources"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (activeSubTab == "sources") {
                Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !busy) { Text("＋ Add") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = activeSubTab == "sources",
                onClick = { activeSubTab = "sources" },
                label = { Text("Library") },
            )
            FilterChip(
                selected = activeSubTab == "wiki",
                onClick = { activeSubTab = "wiki" },
                label = { Text("Pages") },
            )
            FilterChip(
                selected = activeSubTab == "memory",
                onClick = { activeSubTab = "memory" },
                label = { Text("Memory") },
            )
            FilterChip(
                selected = activeSubTab == "review",
                onClick = { activeSubTab = "review" },
                label = { Text("Needs review") },
            )
            FilterChip(
                selected = activeSubTab == "related",
                onClick = { activeSubTab = "related" },
                label = { Text("Connections") },
            )
        }

        if (activeSubTab == "related") {
            Text("Connections inferred from shared terms in locally indexed sources. Review each source; a connection is not a verified relationship.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (sourceEdges.isEmpty()) {
                Text("No source connections are available yet. Import searchable sources to build local connections.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            sourceEdges.forEach { edge ->
                val from = items.firstOrNull { it.id == edge.sourceId }
                val to = items.firstOrNull { it.id == edge.targetId }
                if (from != null && to != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${from.name} ↔ ${to.name}", style = MaterialTheme.typography.titleSmall)
                            Text("Shared indexed terms: ${edge.sharedTerms.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { openSourceDetails(from) }) { Text("Source details") }
                                TextButton(onClick = { openSourceDetails(to) }) { Text("Related source details") }
                            }
                        }
                    }
                }
            }
        }

        if (activeSubTab == "review") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !reviewedOnly, onClick = { reviewedOnly = false }, label = { Text("Needs review") })
                FilterChip(selected = reviewedOnly, onClick = { reviewedOnly = true }, label = { Text("Reviewed") })
            }
        }

        if (activeSubTab == "wiki") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Create a local concept page", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = newConceptTitle,
                        onValueChange = { newConceptTitle = it.take(120) },
                        label = { Text("Concept title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newConceptSummary,
                        onValueChange = { newConceptSummary = it.take(2000) },
                        label = { Text("Summary") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Link sources (optional; only selected sources are attached)", style = MaterialTheme.typography.labelMedium)
                    if (items.isEmpty()) {
                        Text("Import a source to attach it to this page.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items.forEach { source ->
                                FilterChip(
                                    selected = source.id in selectedConceptSourceIds,
                                    onClick = {
                                        selectedConceptSourceIds = if (source.id in selectedConceptSourceIds) {
                                            selectedConceptSourceIds - source.id
                                        } else selectedConceptSourceIds + source.id
                                    },
                                    label = { Text(source.name.take(32)) },
                                )
                            }
                        }
                    }
                    Button(
                        enabled = !busy && newConceptTitle.isNotBlank() && newConceptSummary.isNotBlank(),
                        onClick = {
                            scope.launch {
                                val linkedShas = selectedKnowledgeSourceHashes(items, selectedConceptSourceIds)
                                val concept = com.zalmoxis.app.knowledge.KnowledgeConcept(
                                    id = "concept-${UUID.randomUUID()}",
                                    title = newConceptTitle.trim(),
                                    summary = newConceptSummary.trim(),
                                    linkedSourceSha256s = linkedShas,
                                    lastUpdatedMillis = System.currentTimeMillis(),
                                    version = 1,
                                )
                                memoryStore.saveWikiConcept(
                                    MemoryScopePolicy.PERSONAL_USER,
                                    MemoryScopePolicy.PERSONAL_CLIENT,
                                    concept,
                                )
                                newConceptTitle = ""
                                newConceptSummary = ""
                                selectedConceptSourceIds = emptySet()
                                refresh()
                                onStatus("Saved concept page '${concept.title}' to local SQLite.")
                            }
                        },
                    ) { Text("Save concept page") }
                }
            }
            com.zalmoxis.app.ui.KnowledgePagesWiki(
                concepts = wikiConcepts,
                sourceNamesBySha = items.associate { it.sha256 to it.name },
                onSourceSelected = { sha -> items.firstOrNull { it.sha256 == sha }?.let { openSourceDetails(it) } },
                onConceptSelected = { onStatus("Selected concept: ${it.title}") },
                onConsolidateRequested = { concept, updateText ->
                    scope.launch {
                        val updated = com.zalmoxis.app.knowledge.KnowledgeEvolutionEngine.consolidateConcepts(
                            baseConcept = concept,
                            additionalSummary = updateText,
                            newSourceSha = items.firstOrNull()?.sha256 ?: "user-update",
                        )
                        memoryStore.saveWikiConcept(
                            MemoryScopePolicy.PERSONAL_USER,
                            MemoryScopePolicy.PERSONAL_CLIENT,
                            updated,
                        )
                        refresh()
                        onStatus("Consolidated '${concept.title}' to revision ${updated.version} (persisted locally).")
                    }
                },
            )

            // Phase 5: Knowledge Evolution & Maintenance
            var evolutionReport by remember { mutableStateOf("") }
            val tree = remember(wikiConcepts) { com.zalmoxis.app.knowledge.MemoryTreeBuilder.buildTree(wikiConcepts) }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Knowledge Evolution & Maintenance", style = MaterialTheme.typography.titleSmall)
                    Text(
                        tree.label + if (tree.children.isNotEmpty()) " · ${tree.children.size} topic branches" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val issues = com.zalmoxis.app.knowledge.StalenessAndContradictionDetector.scan(wikiConcepts)
                                evolutionReport = if (issues.isEmpty()) {
                                    "Knowledge Lint: 0 issues detected across ${wikiConcepts.size} page(s)."
                                } else {
                                    "Knowledge Lint (${issues.size} issue(s)):\n" +
                                        issues.take(5).joinToString("\n") { "• [${it.severity}] ${it.description}" }
                                }
                                onStatus("Knowledge lint scan complete (${issues.size} issues).")
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Lint Wiki") }
                        Button(
                            onClick = {
                                scope.launch {
                                    val active = memoryStore.listNodes(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT)
                                    val hist = memoryStore.listHistoricalNodes(MemoryScopePolicy.PERSONAL_USER, MemoryScopePolicy.PERSONAL_CLIENT)
                                    val dream = com.zalmoxis.app.knowledge.DreamCycleWorker.runDreamCycle(active.size, hist.size)
                                    val md = com.zalmoxis.app.knowledge.AiMemoryMarkdownExporter.exportMarkdownArchive(wikiConcepts)
                                    val issues = com.zalmoxis.app.knowledge.StalenessAndContradictionDetector.scan(wikiConcepts)
                                    val html = com.zalmoxis.app.knowledge.GenerativeUiArtifactBuilder.buildKnowledgeHtml(wikiConcepts, issues)
                                    withContext(Dispatchers.IO) {
                                        val outDir = File(context.filesDir, "artifacts").apply { mkdirs() }
                                        File(outDir, "knowledge_wiki.md").writeText(md)
                                        File(outDir, "knowledge_report.html").writeText(html)
                                    }
                                    evolutionReport = "Dream Cycle: ${dream.consolidatedNodesCount} consolidated, " +
                                        "${dream.purgedHistoricalCount} historical pruned (~${dream.memorySavingsBytes} B).\n" +
                                        "Exported knowledge_wiki.md & knowledge_report.html locally."
                                    onStatus("Dream Cycle & Markdown/HTML Knowledge export complete.")
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Dream & Export") }
                    }
                    if (evolutionReport.isNotBlank()) {
                        Text(evolutionReport, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else if (activeSubTab == "memory") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Personal memory", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Review information Zalmoxis has stored about you. You can inspect and manage it here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    MemoryFactsPanel()
                }
            }
        } else if (activeSubTab == "review") {
            Text(
                "These are extracted observations and possible conflicts. They are unverified until you review them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (visibleReviewCount == 0) {
                Text(
                    if (reviewedOnly) "No reviewed observations yet. Confirmed and dismissed items will appear here and can be reopened."
                    else "Nothing needs review yet. Imported and researched material will appear here when the system detects observations or possible conflicts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            claimGroups.forEach { group ->
                val visibleObservations = group.observations.filter { observation ->
                    val decision = ReachClaimReview.decision(context, observation)
                    if (reviewedOnly) decision != ClaimReviewDecision.PENDING
                    else ReachClaimReview.shouldShowInNeedsReview(decision)
                }
                if (visibleObservations.isNotEmpty()) Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(group.statement, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${group.observations.size} source observation(s) · unverified",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        group.possibleConflicts.forEach { conflict ->
                            Text("Possible conflict: $conflict", color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        visibleObservations.take(3).forEach { obs ->
                            Text(
                                "Source: " + (items.firstOrNull { it.id == obs.sourceId }?.name ?: "Saved source"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val decision = ReachClaimReview.decision(context, obs)
                            Text(
                                when (decision) {
                                    ClaimReviewDecision.PENDING -> "Awaiting your review"
                                    ClaimReviewDecision.CONFIRMED -> "User review decision: confirmed · source remains unverified"
                                    ClaimReviewDecision.DISMISSED -> "User dismissed this observation · source remains unchanged"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (decision == ClaimReviewDecision.PENDING) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(enabled = !busy, onClick = {
                                        try {
                                            ReachClaimReview.setDecision(context, obs.sourceId, obs.sha, obs.statement, ClaimReviewDecision.CONFIRMED)
                                            claimReviewRevision++
                                            onStatus("Saved your confirmation of this observation; its source remains unverified.")
                                        } catch (error: Exception) { onStatus(error.message ?: "Could not save your review decision.") }
                                    }) { Text("Confirm observation") }
                                    TextButton(enabled = !busy, onClick = {
                                        try {
                                            ReachClaimReview.setDecision(context, obs.sourceId, obs.sha, obs.statement, ClaimReviewDecision.DISMISSED)
                                            claimReviewRevision++
                                            onStatus("Dismissed this observation from review; source provenance is unchanged.")
                                        } catch (error: Exception) { onStatus(error.message ?: "Could not save your review decision.") }
                                    }) { Text("Dismiss") }
                                }
                            } else {
                                TextButton(enabled = !busy, onClick = {
                                    if (ReachClaimReview.reopen(context, obs.sourceId, obs.sha, obs.statement)) {
                                        claimReviewRevision++
                                        onStatus("Reopened this source observation for review.")
                                    } else onStatus("Could not reopen this review item.")
                                }) { Text("Reopen") }
                            }
                            TextButton(
                                enabled = !busy,
                                onClick = {
                                    correctionTarget = obs
                                    correctionFrom = ""
                                    correctionUntil = ""
                                    correctionNote = ""
                                    correctionError = ""
                                },
                            ) { Text("Annotate") }
                        }
                    }
                }
            }
            if (mentions.isNotEmpty() || sourceEdges.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Related information", style = MaterialTheme.typography.titleSmall)
                
                        sourceEdges.take(5).forEach { edge ->
                            val from = items.firstOrNull { it.id == edge.sourceId }?.name.orEmpty()
                            val to = items.firstOrNull { it.id == edge.targetId }?.name.orEmpty()
                            if (from.isNotBlank() && to.isNotBlank()) Text("$from ↔ $to")
                        }
                    }
                }
            }
            correctionTarget?.let { target ->
                AlertDialog(
                    onDismissRequest = { correctionTarget = null },
                    title = { Text("Review observed statement") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(target.statement)
                            Text("Dates and notes are your annotations; they do not independently verify this statement.")
                            OutlinedTextField(value = correctionFrom, onValueChange = { correctionFrom = it.take(10) }, label = { Text("Valid from YYYY-MM-DD (optional)") })
                            OutlinedTextField(value = correctionUntil, onValueChange = { correctionUntil = it.take(10) }, label = { Text("Valid through YYYY-MM-DD (optional)") })
                            OutlinedTextField(value = correctionNote, onValueChange = { correctionNote = it.take(500) }, label = { Text("Review note") })
                            if (correctionError.isNotBlank()) Text(correctionError, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            try {
                                val from = ReachValidity.parseDate(correctionFrom)
                                val until = ReachValidity.parseDate(correctionUntil)?.plus(86399999L)
                                ReachValidity.append(context, target.sourceId, target.statement, from, until, correctionNote.trim())
                                correctionRevision++
                                correctionTarget = null
                            } catch (_: Exception) { correctionError = "Check dates, note and source availability." }
                        }) { Text("Save review") }
                    },
                    dismissButton = { TextButton(onClick = { correctionTarget = null }) { Text("Cancel") } },
                )
            }
        } else if (activeSubTab != "related") {
        Text(
            "Your private library, searchable on this device. Text and Markdown sources up to 2 MB are indexed.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Search text and Markdown sources") }, enabled = !busy, singleLine = true,
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("All", "Documents", "Books", "Notes", "Research").forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter) },
                )
            }
        }
        Row {
            TextButton(enabled = !busy,onClick = { collectionExport.launch("zalmoxis-research.json") }) { Text("Export research") }
            TextButton(enabled = !busy,onClick = { collectionImport.launch(arrayOf("application/json")) }) { Text("Import research") }
        }
        TextButton(onClick = { retrievalOptionsOpen = !retrievalOptionsOpen }) {
            Text(if (retrievalOptionsOpen) "Hide retrieval options" else "Retrieval options")
        }
        if (retrievalOptionsOpen) {
            Text(
                if (embeddingInstalled) "Optional local neural retrieval model installed."
                else "Lexical retrieval is active. A local neural model is optional.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
                TextButton(onClick = { embeddingPicker.launch(arrayOf("*/*")) }) { Text("Import embedding model") }
                TextButton(
                    enabled = embeddingInstalled,
                    onClick = { ReachNeuralEmbedding.clear(context); embeddingInstalled = false; scope.launch { refresh() } },
                ) { Text("Remove model") }
            }
        }
        Text("Research imports remain unverified and retain their source history.")

        correctionTarget?.let { target ->
            AlertDialog(onDismissRequest={ correctionTarget=null },
                title={ Text("Review observed statement") },
                text={
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(target.statement)
                        Text("Dates and notes are user annotations, not automatically verified facts.")
                        OutlinedTextField(value=correctionFrom,onValueChange={ correctionFrom=it.take(10) },label={ Text("Valid from YYYY-MM-DD (optional)") })
                        OutlinedTextField(value=correctionUntil,onValueChange={ correctionUntil=it.take(10) },label={ Text("Valid through YYYY-MM-DD (optional)") })
                        OutlinedTextField(value=correctionNote,onValueChange={ correctionNote=it.take(500) },label={ Text("Correction or review note") })
                        if(correctionError.isNotBlank()) Text(correctionError,color=MaterialTheme.colorScheme.error)
                    }
                },
                confirmButton={
                    TextButton(onClick={
                        try {
                            val from=ReachValidity.parseDate(correctionFrom)
                            val until=ReachValidity.parseDate(correctionUntil)?.plus(86399999L)
                            ReachValidity.append(context,target.sourceId,target.statement,from,until,correctionNote.trim())
                            correctionRevision++; correctionTarget=null
                        } catch(_: Exception) { correctionError="Check dates, note and source availability." }
                    }) { Text("Save revision") }
                },
                dismissButton={ TextButton(onClick={ correctionTarget=null }) { Text("Cancel") } })
        }


        val filteredItems = items.filter { matchesKnowledgeCategory(it, selectedFilter) }
        val filteredMatches = matches.filter { matchesKnowledgeCategory(it.source, selectedFilter) }
        if (query.isNotBlank()) {
            Text("${filteredMatches.size} matching source(s)", style = MaterialTheme.typography.labelMedium)
            filteredMatches.forEach { match ->
                Surface(
                    modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(match.source.name, style = MaterialTheme.typography.titleSmall)
                        Text(match.excerpt, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Source ID ${match.source.id.take(8)} · SHA-256 ${match.source.sha256.take(16)}…",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Text("SAVED SOURCES · ${filteredItems.size}", style = MaterialTheme.typography.labelMedium)
        filteredItems.forEach { source ->
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(
                            when (source.name.substringAfterLast('.', "").lowercase()) {
                                "pdf" -> "▣"
                                "epub" -> "▤"
                                "md", "markdown" -> "✎"
                                else -> "▧"
                            },
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(source.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { openSourceDetails(source) }, enabled = !busy) { Text("Details") }
                    }
                    val imported = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT)
                        .format(java.util.Date(source.importedAtMillis))
                    val extractionState = if (source.searchable) "Text indexed locally" else "Stored locally · text extraction unavailable"
                    Text(
                        "$extractionState · ${source.sizeBytes} bytes · ${source.mimeType}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Imported $imported · SHA-256 ${source.sha256.take(16)}…",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (source.draft) {
                        Text(
                            "UNVERIFIED AI DRAFT · inspect before using as a fact",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        source.citedUrls.forEach { link ->
                            Text(link, color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (source.originUrl != null) {
                        val versions = ReachKnowledgeIndex.versions(items,source.originUrl)
                        if (versions.size > 1) {
                            Text("Source history: "+versions.size+" versions; captured dates are not fact-validity dates.")
                            TextButton(enabled = !busy,onClick = { ReachKnowledgeHistory.select(context,source); scope.launch { refresh(); onStatus("Selected this source version for retrieval.") } }) { Text("Use this version") }
                            TextButton(enabled = !busy,onClick = { ReachKnowledgeHistory.reset(context,source.originUrl); scope.launch { refresh(); onStatus("Restored latest captured version.") } }) { Text("Use latest version") }
                        }
                        if (ReachKnowledgeIndex.stale(source,System.currentTimeMillis())) Text("Source may be stale; review before relying on it.")
                        Text(
                            "Online source: ${source.originUrl}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "Untrusted external content · ${source.originAdapter ?: "unknown adapter"} · " +
                                "Fetched ${source.fetchedAtMillis?.let { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date(it)) } ?: "unknown"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { pendingDelete = source }, enabled = !busy) { Text("Delete source") }
                }
            }
        }
        if (filteredItems.isEmpty()) Text(
            if (items.isEmpty()) "No sources yet. Use Add to create your private knowledge library."
            else "No sources in this category.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        }
    }

    sourceDetails?.let { source ->
        AlertDialog(
            onDismissRequest = { sourceDetails = null },
            title = { Text("Source details") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(source.name, style = MaterialTheme.typography.titleSmall)
                    Text("Type: ${source.mimeType} · ${source.sizeBytes} bytes")
                    Text("Imported: " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date(source.importedAtMillis)))
                    Text("Source ID: ${source.id}")
                    Text("SHA-256: ${source.sha256}", style = MaterialTheme.typography.bodySmall)
                    source.originUrl?.let { Text("Origin: $it", style = MaterialTheme.typography.bodySmall) }
                    source.originAdapter?.let { Text("Adapter: $it", style = MaterialTheme.typography.bodySmall) }
                    source.fetchedAtMillis?.let { Text("Captured: " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date(it))) }
                    if (source.tainted) Text("External or generated content remains untrusted.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    if (source.draft) Text("AI-generated draft · unverified.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    Text("Local text preview", style = MaterialTheme.typography.labelMedium)
                    Text(sourcePreview, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    sourceDetails = null
                    sourceExportTarget = source
                    originalSourceExport.launch(source.name)
                }) { Text("Export original file") }
            },
            dismissButton = { TextButton(onClick = { sourceDetails = null }) { Text("Close") } },
        )
    }

    pendingDelete?.let { source ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete source?") },
            text = { Text("This removes the original file and its local receipt from this device.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    pendingDelete = null
                    onBusyChange(true)
                    onStatus("Deleting source and verifying removal…")
                    scope.launch {
                        try {
                            val removed = LocalKnowledgeVault.delete(context, source)
                            refresh()
                            onStatus(if (removed) "Source deleted and removal verified." else "Could not verify source deletion.")
                        } catch (error: Exception) {
                            onStatus(error.message ?: "Could not delete source.")
                        } finally { onBusyChange(false) }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}
