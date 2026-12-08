package com.zalmoxis.app.knowledge

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/**
 * 60-Point Mega Expansion — Section 1 (#1–#12): Deep Knowledge Ingestion & Specialized Formats.
 */

// #1: BibTeX / RIS / LaTeX parser
data class AcademicReference(val key: String, val title: String, val author: String, val year: String)

object AcademicFormatParser {
    private val bibEntryRegex = Regex("""@\w+\{([^,]+),(.*?)\n\}""", setOf(RegexOption.DOT_MATCHES_ALL))
    private fun extractBibField(body: String, field: String): String =
        Regex("""$field\s*=\s*[\{\"]([^\}\"]+)[\}\"]""", RegexOption.IGNORE_CASE).find(body)?.groupValues?.get(1)?.trim().orEmpty()

    fun parseBibTex(bib: String): List<AcademicReference> =
        bibEntryRegex.findAll(bib).map { m ->
            val body = m.groupValues[2]
            AcademicReference(m.groupValues[1].trim(), extractBibField(body, "title"), extractBibField(body, "author"), extractBibField(body, "year"))
        }.toList()

    fun stripLatexCommands(tex: String): String =
        tex.replace(Regex("""\\[a-zA-Z]+\*?\{([^}]*)\}"""), "$1")
            .replace(Regex("""\\[a-zA-Z]+"""), " ")
            .replace(Regex("""\s+"""), " ").trim()
}

// #2: Financial OFX / QIF parser
data class FinancialTransaction(val date: String, val amount: String, val memo: String)

object FinancialStatementImporter {
    fun parseQif(qif: String): List<FinancialTransaction> {
        val out = mutableListOf<FinancialTransaction>()
        var date = ""; var amount = ""; var memo = ""
        for (raw in qif.lines()) {
            val line = raw.trim()
            when {
                line == "^" -> { if (amount.isNotEmpty()) out.add(FinancialTransaction(date, amount, memo)); date = ""; amount = ""; memo = "" }
                line.startsWith("D") -> date = line.drop(1)
                line.startsWith("T") -> amount = line.drop(1)
                line.startsWith("M") || line.startsWith("P") -> memo = line.drop(1)
            }
        }
        return out
    }
}

// #3: Health & Lab FHIR JSON parser (on-device only)
data class FhirObservationSummary(val codeText: String, val valueText: String)

object HealthFhirImporter {
    fun parseObservationJson(jsonText: String): FhirObservationSummary? {
        val obj = runCatching { Json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return null
        if (obj["resourceType"]?.jsonPrimitive?.contentOrNull != "Observation") return null
        val code = (obj["code"] as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull ?: "Observation"
        val valQty = obj["valueQuantity"] as? JsonObject
        val value = if (valQty != null) {
            "${valQty["value"]?.jsonPrimitive?.contentOrNull.orEmpty()} ${valQty["unit"]?.jsonPrimitive?.contentOrNull.orEmpty()}".trim()
        } else {
            obj["valueString"]?.jsonPrimitive?.contentOrNull.orEmpty()
        }
        return FhirObservationSummary(code, value)
    }
}

// #4: WebDAV / Nextcloud / Syncthing sync config
data class WebDavSyncConfig(val endpointUrl: String, val remoteFolder: String, val localVaultPath: String, val tlsOnly: Boolean = true)

// #5: Screenshot auto-watcher filter
object ScreenshotAutoWatcher {
    fun isScreenshotFile(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.US)
        return (lower.contains("screenshot") || lower.contains("screen_shot")) &&
            (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg"))
    }
}

// #6: ISBN / QR barcode parser
object IsbnBarcodeParser {
    fun normalizeIsbn(raw: String): String? {
        val digits = raw.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase(Locale.US)
        return if (digits.length == 10 || digits.length == 13) digits else null
    }
}

// #7: Git commit & PR history miner
data class GitCommitEntry(val hash: String, val author: String, val message: String)

object GitHistoryMiner {
    fun parseOnelineOrLog(logText: String): List<GitCommitEntry> =
        logText.lines().mapNotNull { line ->
            val parts = line.trim().split("|", limit = 3)
            if (parts.size < 3) null else GitCommitEntry(parts[0].trim(), parts[1].trim(), parts[2].trim())
        }
}

// #8: Notion / Jira / Linear JSON issue importer
data class ImportedWorkIssue(val key: String, val title: String, val status: String)

object WorkIssueExportImporter {
    fun parseIssueList(jsonText: String): List<ImportedWorkIssue> {
        val arr = runCatching { Json.parseToJsonElement(jsonText).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val key = obj["key"]?.jsonPrimitive?.contentOrNull ?: obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: obj["summary"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val status = obj["status"]?.jsonPrimitive?.contentOrNull ?: "open"
            ImportedWorkIssue(key, title, status)
        }
    }
}

// #9: Browser History domain grouper
object BrowserHistoryGrouper {
    fun groupUrlsByHost(urls: List<String>): Map<String, List<String>> =
        urls.groupBy { url ->
            url.removePrefix("https://").removePrefix("http://").substringBefore('/').lowercase(Locale.US)
        }
}

// #10: Handwritten / SVG ink text extractor
object InkSvgTextExtractor {
    fun extractTextElements(svg: String): List<String> =
        Regex("""<text[^>]*>(.*?)</text>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(svg).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
}

// #11: Podcast chapter & transcript marker parser
data class PodcastChapter(val timestamp: String, val title: String)

object PodcastChapterParser {
    fun parseChapters(text: String): List<PodcastChapter> =
        Regex("""(?m)^(\d{1,2}:\d{2}(?::\d{2})?)\s+(.+)$""").findAll(text)
            .map { PodcastChapter(it.groupValues[1], it.groupValues[2].trim()) }.toList()
}

// #12: Legal & Contract Clause detector
data class LegalClauseHit(val clauseType: String, val excerpt: String)

object LegalClauseDetector {
    private val clauseKeywords = mapOf(
        "auto_renewal" to listOf("auto-renew", "automatically renew", "notice of non-renewal"),
        "termination" to listOf("terminate for convenience", "termination notice"),
        "indemnity" to listOf("indemnify", "hold harmless"),
    )

    fun detectClauses(contractText: String): List<LegalClauseHit> =
        contractText.split('.', '\n').flatMap { sentence ->
            val s = sentence.trim()
            clauseKeywords.entries.filter { (_, kws) -> kws.any { s.contains(it, ignoreCase = true) } }
                .map { (type, _) -> LegalClauseHit(type, s) }
        }
}
