package com.zalmoxis.app

import java.security.MessageDigest
import java.util.regex.Pattern

/**
 * Local-first document ingestion and information extraction policy.
 * Zero-cloud, on-device parsing for TXT, MD, EML, DOCX text, and OCR payloads.
 */
enum class DocumentClass {
    INVOICE_BILL,
    LEGAL_CONTRACT,
    CORRESPONDENCE,
    MEETING_NOTES,
    TECHNICAL_SPEC,
    PERSONAL_NOTE
}

data class ExtractedAmount(
    val currency: String,
    val value: Double,
    val rawText: String,
)

data class ExtractedObligation(
    val obligationText: String,
    val obligationType: String, // "PAYMENT", "DELIVERY", "COMPLIANCE", "GENERAL"
    val deadlineText: String? = null,
    val deadlineIso: String? = null,
)

data class ExtractedEntity(
    val type: String, // "EMAIL", "ORGANIZATION", "REFERENCE_ID"
    val value: String,
)

data class IngestionResult(
    val documentSha256: String,
    val filename: String,
    val mimeType: String,
    val documentClass: DocumentClass,
    val extractedText: String,
    val entities: List<ExtractedEntity>,
    val amounts: List<ExtractedAmount>,
    val dates: List<String>,
    val obligations: List<ExtractedObligation>,
    val metadata: Map<String, String> = emptyMap(),
    val ingestionTimestamp: Long = System.currentTimeMillis(),
)

object DocumentIngestionPolicy {

    private val CLASS_KEYWORDS = mapOf(
        DocumentClass.INVOICE_BILL to listOf(
            "invoice", "bill to", "remit to", "amount due", "due date", "total due",
            "subtotal", "tax invoice", "balance due", "payment terms", "receipt"
        ),
        DocumentClass.LEGAL_CONTRACT to listOf(
            "agreement", "contract", "parties hereto", "whereas", "terms and conditions",
            "indemnification", "confidentiality", "non-disclosure", "jurisdiction",
            "shall not", "covenant", "severability"
        ),
        DocumentClass.MEETING_NOTES to listOf(
            "meeting minutes", "attendees", "agenda", "action items", "adjournment",
            "recap", "discussion summary", "notes from meeting", "decisions made"
        ),
        DocumentClass.CORRESPONDENCE to listOf(
            "dear", "sincerely", "regards", "best regards", "subject:", "from:",
            "to:", "forwarded message", "wrote:", "re:"
        ),
        DocumentClass.TECHNICAL_SPEC to listOf(
            "specification", "architecture", "api", "schema", "protocol",
            "requirements", "implementation", "rfc", "data structure", "endpoint"
        ),
    )

    private val CURRENCY_SYMBOLS = mapOf(
        "$" to "USD",
        "€" to "EUR",
        "£" to "GBP",
        "¥" to "JPY",
        "RON" to "RON",
        "USD" to "USD",
        "EUR" to "EUR",
        "GBP" to "GBP",
        "CAD" to "CAD",
        "AUD" to "AUD",
        "CHF" to "CHF",
    )

    fun computeSha256(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(data)
        return hash.joinToString("") { "%02x".format(it) }
    }

    fun parsePlainTextOrMarkdown(content: String, filename: String): IngestionResult {
        val bytes = content.toByteArray(Charsets.UTF_8)
        val sha256 = computeSha256(bytes)
        val ext = filename.substringAfterLast('.', "").lowercase()
        val mime = if (ext == "md" || ext == "markdown") "text/markdown" else "text/plain"

        val docClass = classify(content, filename, emptyMap())
        val entities = extractEntities(content)
        val amounts = extractAmounts(content)
        val dates = extractDates(content)
        val obligations = extractObligations(content)

        return IngestionResult(
            documentSha256 = sha256,
            filename = filename,
            mimeType = mime,
            documentClass = docClass,
            extractedText = content,
            entities = entities,
            amounts = amounts,
            dates = dates,
            obligations = obligations,
        )
    }

    fun parseDocxBytes(bytes: ByteArray, filename: String): IngestionResult {
        val sha256 = computeSha256(bytes)
        val extracted = extractDocxText(bytes)
        val docClass = classify(extracted, filename, emptyMap())
        return IngestionResult(
            documentSha256 = sha256,
            filename = filename,
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            documentClass = docClass,
            extractedText = extracted,
            entities = extractEntities(extracted),
            amounts = extractAmounts(extracted),
            dates = extractDates(extracted),
            obligations = extractObligations(extracted),
            metadata = mapOf("format" to "docx"),
        )
    }

    fun parsePdfBytes(bytes: ByteArray, filename: String): IngestionResult {
        val sha256 = computeSha256(bytes)
        val extracted = extractPdfText(bytes)
        val docClass = classify(extracted, filename, emptyMap())
        return IngestionResult(
            documentSha256 = sha256,
            filename = filename,
            mimeType = "application/pdf",
            documentClass = docClass,
            extractedText = extracted,
            entities = extractEntities(extracted),
            amounts = extractAmounts(extracted),
            dates = extractDates(extracted),
            obligations = extractObligations(extracted),
            metadata = mapOf("format" to "pdf"),
        )
    }

    fun extractDocxText(bytes: ByteArray): String {
        val sb = StringBuilder()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xml = zis.readBytes().toString(Charsets.UTF_8)
                    val withBreaks = xml
                        .replace(Regex("</w:p>"), "\n")
                        .replace(Regex("<w:tab\\s*/>"), "\t")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&quot;", "\"")
                        .replace("&apos;", "'")
                    sb.append(withBreaks.replace(Regex("\n{3,}"), "\n\n").trim())
                    break
                }
                entry = zis.nextEntry
            }
        }
        return sb.toString()
    }

    fun extractPdfText(bytes: ByteArray): String {
        val raw = bytes.toString(Charsets.ISO_8859_1)
        val sb = StringBuilder()
        val tjRegex = Regex("""\(([^()\\]*(?:\\.[^()\\]*)*)\)\s*Tj""")
        for (match in tjRegex.findAll(raw)) {
            val decoded = match.groupValues[1]
                .replace("\\(", "(")
                .replace("\\)", ")")
                .replace("\\\\", "\\")
                .replace("\\n", "\n")
            if (decoded.isNotBlank()) sb.append(decoded).append(' ')
        }
        val tjArrayRegex = Regex("""\[([^\]]*)\]\s*TJ""")
        val innerParen = Regex("""\(([^()\\]*(?:\\.[^()\\]*)*)\)""")
        for (arrMatch in tjArrayRegex.findAll(raw)) {
            val line = StringBuilder()
            for (p in innerParen.findAll(arrMatch.groupValues[1])) {
                line.append(
                    p.groupValues[1]
                        .replace("\\(", "(")
                        .replace("\\)", ")")
                        .replace("\\\\", "\\")
                )
            }
            if (line.isNotBlank()) sb.append(line).append('\n')
        }
        return sb.toString().trim()
    }

    fun parseOcrText(ocrText: String, filename: String): IngestionResult {
        val bytes = ocrText.toByteArray(Charsets.UTF_8)
        val sha256 = computeSha256(bytes)
        val docClass = classify(ocrText, filename, emptyMap())
        val entities = extractEntities(ocrText)
        val amounts = extractAmounts(ocrText)
        val dates = extractDates(ocrText)
        val obligations = extractObligations(ocrText)

        return IngestionResult(
            documentSha256 = sha256,
            filename = filename,
            mimeType = "image/ocr-text",
            documentClass = docClass,
            extractedText = ocrText,
            entities = entities,
            amounts = amounts,
            dates = dates,
            obligations = obligations,
            metadata = mapOf("source" to "on_device_ocr"),
        )
    }

    fun parseEmlText(emlContent: String, filename: String): IngestionResult {
        val bytes = emlContent.toByteArray(Charsets.UTF_8)
        val sha256 = computeSha256(bytes)
        val headers = mutableMapOf<String, String>()
        val lines = emlContent.lines()
        var bodyStartIndex = lines.size

        for (i in lines.indices) {
            val line = lines[i]
            if (line.isBlank()) {
                bodyStartIndex = i + 1
                break
            }
            val colonIdx = line.indexOf(':')
            if (colonIdx > 0) {
                val key = line.substring(0, colonIdx).trim().lowercase()
                val value = line.substring(colonIdx + 1).trim()
                headers[key] = value
            }
        }

        val body = if (bodyStartIndex < lines.size) {
            lines.subList(bodyStartIndex, lines.size).joinToString("\n")
        } else {
            ""
        }

        val meta = mutableMapOf<String, String>()
        headers["from"]?.let { meta["from"] = it }
        headers["to"]?.let { meta["to"] = it }
        headers["subject"]?.let { meta["subject"] = it }
        headers["date"]?.let { meta["date"] = it }

        val docClass = classify(emlContent, filename, meta)
        val entities = extractEntities(emlContent)
        val amounts = extractAmounts(emlContent)
        val dates = extractDates(emlContent)
        val obligations = extractObligations(body.ifBlank { emlContent })

        return IngestionResult(
            documentSha256 = sha256,
            filename = filename,
            mimeType = "message/rfc822",
            documentClass = docClass,
            extractedText = emlContent,
            entities = entities,
            amounts = amounts,
            dates = dates,
            obligations = obligations,
            metadata = meta,
        )
    }

    fun classify(text: String, filename: String, meta: Map<String, String>): DocumentClass {
        val textLower = text.lowercase()
        val fnLower = filename.lowercase()
        val scores = mutableMapOf<DocumentClass, Int>()
        DocumentClass.values().forEach { scores[it] = 0 }

        if (listOf("invoice", "factura", "bill", "receipt").any { fnLower.contains(it) }) {
            scores[DocumentClass.INVOICE_BILL] = scores.getValue(DocumentClass.INVOICE_BILL) + 5
        }
        if (listOf("contract", "agreement", "nda", "terms").any { fnLower.contains(it) }) {
            scores[DocumentClass.LEGAL_CONTRACT] = scores.getValue(DocumentClass.LEGAL_CONTRACT) + 5
        }
        if (listOf("minute", "meeting", "notes", "agenda").any { fnLower.contains(it) }) {
            scores[DocumentClass.MEETING_NOTES] = scores.getValue(DocumentClass.MEETING_NOTES) + 5
        }
        if (listOf("spec", "architecture", "rfc", "design").any { fnLower.contains(it) }) {
            scores[DocumentClass.TECHNICAL_SPEC] = scores.getValue(DocumentClass.TECHNICAL_SPEC) + 5
        }

        if (meta.containsKey("subject") && meta.containsKey("from")) {
            scores[DocumentClass.CORRESPONDENCE] = scores.getValue(DocumentClass.CORRESPONDENCE) + 6
        }

        for ((cls, keywords) in CLASS_KEYWORDS) {
            for (kw in keywords) {
                if (textLower.contains(kw)) {
                    scores[cls] = scores.getValue(cls) + 1
                }
            }
        }

        val best = scores.maxByOrNull { it.value }
        return if (best != null && best.value >= 2) best.key else DocumentClass.PERSONAL_NOTE
    }

    fun extractEntities(text: String): List<ExtractedEntity> {
        val entities = mutableListOf<ExtractedEntity>()
        val seen = mutableSetOf<String>()

        // Emails
        val emailPattern = Pattern.compile("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,7}\\b")
        val emMatcher = emailPattern.matcher(text)
        while (emMatcher.find()) {
            val em = emMatcher.group()
            if (seen.add(em)) {
                entities.add(ExtractedEntity("EMAIL", em))
            }
        }

        // Organizations (e.g. Acme Services LLC)
        val orgPattern = Pattern.compile("\\b([A-Z][A-Za-z0-9&.\\s]{1,40}\\b(?:Inc|LLC|Ltd|Corp|Corporation|SRL|S\\.R\\.L\\.|SA|GmbH|AG))\\b")
        val orgMatcher = orgPattern.matcher(text)
        while (orgMatcher.find()) {
            val org = orgMatcher.group().trim()
            if (org.length > 3 && seen.add(org)) {
                entities.add(ExtractedEntity("ORGANIZATION", org))
            }
        }

        // References
        val refPatterns = listOf(
            Pattern.compile("\\b(?:Invoice|Contract|Reference|Ref|Account|Order|Policy|Receipt)\\b(?:\\s+(?:Number|No\\.?))?\\s*[:#]\\s*([A-Za-z0-9-_]{3,24})", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(?:Invoice|Contract|Reference|Ref|Account|Order|Policy|Receipt)\\s+([A-Z0-9]{2,10}-[A-Z0-9-_]{2,20})\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(?:Invoice|Contract|Reference|Ref|Account|Order|Policy|Receipt)\\s+(?:No\\.?|Number)\\s+([0-9]{3,20})\\b", Pattern.CASE_INSENSITIVE),
        )

        for (pattern in refPatterns) {
            val m = pattern.matcher(text)
            while (m.find()) {
                val ref = m.group(1)?.trim()
                if (ref != null && ref.length >= 3 && seen.add(ref)) {
                    entities.add(ExtractedEntity("REFERENCE_ID", ref))
                }
            }
        }

        return entities
    }

    fun extractAmounts(text: String): List<ExtractedAmount> {
        val amounts = mutableListOf<ExtractedAmount>()
        val seen = mutableSetOf<Pair<String, Double>>()

        val p1 = Pattern.compile("([$€£¥])\\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\\.[0-9]{2})?|[0-9]+(?:\\.[0-9]{2})?)")
        val m1 = p1.matcher(text)
        while (m1.find()) {
            val sym = m1.group(1) ?: "$"
            val numStr = (m1.group(2) ?: "0").replace(",", "")
            val curr = CURRENCY_SYMBOLS[sym] ?: "USD"
            val num = numStr.toDoubleOrNull() ?: continue
            if (seen.add(curr to num)) {
                amounts.add(ExtractedAmount(curr, num, m1.group()))
            }
        }

        val p2 = Pattern.compile("([0-9]{1,3}(?:,[0-9]{3})*(?:\\.[0-9]{2})?|[0-9]+(?:\\.[0-9]{2})?)\\s*(USD|EUR|GBP|RON|CAD|AUD|CHF)", Pattern.CASE_INSENSITIVE)
        val m2 = p2.matcher(text)
        while (m2.find()) {
            val numStr = (m2.group(1) ?: "0").replace(",", "")
            val curr = (m2.group(2) ?: "USD").uppercase()
            val num = numStr.toDoubleOrNull() ?: continue
            if (seen.add(curr to num)) {
                amounts.add(ExtractedAmount(curr, num, m2.group()))
            }
        }

        return amounts
    }

    fun extractDates(text: String): List<String> {
        val dates = mutableListOf<String>()
        val seen = mutableSetOf<String>()

        val isoPattern = Pattern.compile("\\b(20[2-9][0-9]-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12][0-9]|3[01]))\\b")
        val mIso = isoPattern.matcher(text)
        while (mIso.find()) {
            val d = mIso.group()
            if (seen.add(d)) dates.add(d)
        }

        val slashPattern = Pattern.compile("\\b([0-3]?[0-9]/[0-1]?[0-9]/20[2-9][0-9])\\b")
        val mSlash = slashPattern.matcher(text)
        while (mSlash.find()) {
            val d = mSlash.group()
            if (seen.add(d)) dates.add(d)
        }

        val monthPattern = Pattern.compile(
            "\\b(?:January|February|March|April|May|June|July|August|September|October|November|December|Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\\.?\\s+[0-3]?[0-9],?\\s+20[2-9][0-9]\\b",
            Pattern.CASE_INSENSITIVE
        )
        val mMonth = monthPattern.matcher(text)
        while (mMonth.find()) {
            val d = mMonth.group()
            if (seen.add(d)) dates.add(d)
        }

        return dates
    }

    fun extractObligations(text: String): List<ExtractedObligation> {
        val obligations = mutableListOf<ExtractedObligation>()
        val sentences = text.split(Regex("(?:[\\r\\n]+|(?<=[.!?])\\s+)"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val obligationKeywords = listOf(
            "shall pay" to "PAYMENT",
            "must pay" to "PAYMENT",
            "due by" to "PAYMENT",
            "payment due" to "PAYMENT",
            "remit by" to "PAYMENT",
            "agrees to provide" to "DELIVERY",
            "shall deliver" to "DELIVERY",
            "shall submit" to "DELIVERY",
            "agrees to maintain" to "COMPLIANCE",
            "shall not disclose" to "COMPLIANCE",
            "shall comply" to "COMPLIANCE",
            "must complete" to "GENERAL",
            "deadline is" to "GENERAL"
        )

        for (s in sentences) {
            val sLower = s.lowercase()
            for ((kw, oType) in obligationKeywords) {
                if (sLower.contains(kw)) {
                    val sDates = extractDates(s)
                    val dl = sDates.firstOrNull()
                    val dlIso = if (dl != null && dl.matches(Regex("^20\\d\\d-\\d\\d-\\d\\d$"))) dl else null
                    obligations.add(ExtractedObligation(s, oType, dl, dlIso))
                    break
                }
            }
        }

        return obligations
    }
}
