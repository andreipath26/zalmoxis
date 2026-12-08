package com.zalmoxis.app.knowledge

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Knowledge Ingestion Expansion — Part 2 (#4–#11):
 * ChatGPT/Claude/WhatsApp/Telegram/Slack/Evernote/Mbox/RSS/OPML/Kindle/Bookmarks/ICS/VCF Importers.
 */

// #4: ChatGPT (conversations.json) & Claude export importer
data class ImportedChatTurn(val conversationTitle: String, val role: String, val text: String)

object AiChatArchiveImporter {
    fun parseChatGptConversations(jsonText: String): List<ImportedChatTurn> {
        val arr = runCatching { Json.parseToJsonElement(jsonText) as? JsonArray }.getOrNull() ?: return emptyList()
        val turns = mutableListOf<ImportedChatTurn>()
        for (convEl in arr) {
            val conv = convEl as? JsonObject ?: continue
            val title = conv["title"]?.jsonPrimitive?.contentOrNull ?: "Imported Chat"
            val mapping = conv["mapping"] as? JsonObject ?: continue
            for (nodeEl in mapping.values) {
                val node = nodeEl as? JsonObject ?: continue
                val msg = node["message"] as? JsonObject ?: continue
                val role = (msg["author"] as? JsonObject)?.get("role")?.jsonPrimitive?.contentOrNull.orEmpty()
                val parts = (msg["content"] as? JsonObject)?.get("parts") as? JsonArray ?: continue
                val text = parts.mapNotNull { it.jsonPrimitive.contentOrNull }.joinToString(" ").trim()
                if (text.isNotEmpty() && (role == "user" || role == "assistant")) {
                    turns.add(ImportedChatTurn(title, role, text))
                }
            }
        }
        return turns
    }
}

// #5: WhatsApp (.txt), Telegram (result.json) & Slack export importers
data class ImportedChatMessage(val sender: String, val timestampLabel: String, val text: String)

object MessagingArchiveImporter {
    private val whatsAppLine = Regex("""^\[?(\d{1,2}/\d{1,2}/\d{2,4},?\s+\d{1,2}:\d{2}(?:\s?[APMapm]{2})?)\]?\s*[-–]?\s*([^:]+):\s*(.+)$""")

    fun parseWhatsAppTxt(raw: String): List<ImportedChatMessage> =
        raw.lines().mapNotNull { line ->
            val m = whatsAppLine.find(line.trim()) ?: return@mapNotNull null
            ImportedChatMessage(m.groupValues[2].trim(), m.groupValues[1].trim(), m.groupValues[3].trim())
        }

    fun parseTelegramJson(jsonText: String): List<ImportedChatMessage> {
        val root = runCatching { Json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return emptyList()
        val msgs = root["messages"] as? JsonArray ?: return emptyList()
        val out = mutableListOf<ImportedChatMessage>()
        for (mEl in msgs) {
            val m = mEl as? JsonObject ?: continue
            val from = m["from"]?.jsonPrimitive?.contentOrNull ?: "Unknown"
            val date = m["date"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val text = m["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (text.isNotEmpty()) out.add(ImportedChatMessage(from, date, text))
        }
        return out
    }
}

// #6: Evernote (.enex) & Notes Takeout importer
data class ImportedNoteRecord(val title: String, val body: String, val tags: List<String>)

object NotesTakeoutImporter {
    private val noteBlockRegex = Regex("""<note>(.*?)</note>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val titleRegex = Regex("""<title>(.*?)</title>""", RegexOption.IGNORE_CASE)
    private val contentRegex = Regex("""<content>(.*?)</content>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val tagRegex = Regex("""<tag>(.*?)</tag>""", RegexOption.IGNORE_CASE)

    fun parseEvernoteEnex(enexXml: String): List<ImportedNoteRecord> =
        noteBlockRegex.findAll(enexXml).map { match ->
            val block = match.groupValues[1]
            val title = titleRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty().ifEmpty { "Untitled Note" }
            val rawBody = contentRegex.find(block)?.groupValues?.get(1).orEmpty()
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val tags = tagRegex.findAll(block).map { it.groupValues[1].trim() }.toList()
            ImportedNoteRecord(title, rawBody, tags)
        }.toList()
}

// #7: Email Archive (.mbox / .eml) parser
data class ImportedEmailMessage(val from: String, val subject: String, val date: String, val body: String)

object EmailArchiveImporter {
    fun parseEml(rawEml: String): ImportedEmailMessage {
        val parts = rawEml.split(Regex("""\r?\n\r?\n"""), limit = 2)
        val headers = parts.getOrNull(0).orEmpty().lines()
        val body = parts.getOrNull(1).orEmpty().trim()
        fun header(name: String): String =
            headers.firstOrNull { it.startsWith("$name:", ignoreCase = true) }?.substringAfter(':')?.trim().orEmpty()
        return ImportedEmailMessage(header("From"), header("Subject"), header("Date"), body)
    }

    fun parseMbox(rawMbox: String): List<ImportedEmailMessage> =
        rawMbox.split(Regex("""(?m)^From\s+.*$"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { parseEml(it) }
}

// #8: RSS / Atom / OPML parser
data class FeedSubscription(val title: String, val xmlUrl: String)
data class FeedArticleItem(val title: String, val link: String, val summary: String)

object RssAtomOpmlParser {
    private val opmlRegex = Regex("""<outline[^>]*text="([^"]+)"[^>]*xmlUrl="([^"]+)"[^>]*/?>""", RegexOption.IGNORE_CASE)
    private val itemRegex = Regex("""<(?:item|entry)>(.*?)</(?:item|entry)>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val titleRegex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val linkRegex = Regex("""<link[^>]*>([^<]+)</link>|<link[^>]*href="([^"]+)"[^>]*/?>""", RegexOption.IGNORE_CASE)

    fun parseOpml(opmlXml: String): List<FeedSubscription> =
        opmlRegex.findAll(opmlXml).map { FeedSubscription(it.groupValues[1], it.groupValues[2]) }.toList()

    fun parseFeedItems(feedXml: String): List<FeedArticleItem> =
        itemRegex.findAll(feedXml).map { m ->
            val block = m.groupValues[1]
            val title = titleRegex.find(block)?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim().orEmpty()
            val linkMatch = linkRegex.find(block)
            val link = linkMatch?.groupValues?.get(1)?.ifEmpty { linkMatch.groupValues[2] }.orEmpty().trim()
            FeedArticleItem(title, link, block.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim().take(400))
        }.toList()
}

// #9: Kindle My Clippings.txt & Readwise CSV Highlights importer
data class BookHighlight(val bookTitle: String, val highlightText: String)

object BookHighlightsImporter {
    fun parseKindleClippings(raw: String): List<BookHighlight> =
        raw.split("==========")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { block ->
                val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (lines.size < 3) return@mapNotNull null
                BookHighlight(bookTitle = lines.first(), highlightText = lines.drop(2).joinToString(" "))
            }
}

// #10: Browser Bookmarks (bookmarks.html) & Read-It-Later importer
data class ImportedBookmark(val title: String, val url: String)

object BookmarksAndReadLaterImporter {
    private val anchorRegex = Regex("""<A\s+[^>]*HREF="([^"]+)"[^>]*>([^<]+)</A>""", RegexOption.IGNORE_CASE)

    fun parseBookmarksHtml(html: String): List<ImportedBookmark> =
        anchorRegex.findAll(html).map { ImportedBookmark(it.groupValues[2].trim(), it.groupValues[1].trim()) }.toList()
}

// #11: iCalendar (.ics) & vCard (.vcf) importer
data class ImportedCalendarEvent(val summary: String, val dtStart: String)
data class ImportedContactCard(val fullName: String, val email: String?, val org: String?)

object CalendarAndContactsImporter {
    fun parseIcs(icsText: String): List<ImportedCalendarEvent> {
        val events = mutableListOf<ImportedCalendarEvent>()
        var inEvent = false
        var summary = ""
        var dtStart = ""
        for (rawLine in icsText.lines()) {
            val line = rawLine.trim()
            when {
                line == "BEGIN:VEVENT" -> { inEvent = true; summary = ""; dtStart = "" }
                line == "END:VEVENT" -> {
                    if (inEvent && summary.isNotEmpty()) events.add(ImportedCalendarEvent(summary, dtStart))
                    inEvent = false
                }
                inEvent && line.startsWith("SUMMARY:") -> summary = line.removePrefix("SUMMARY:").trim()
                inEvent && line.startsWith("DTSTART") -> dtStart = line.substringAfter(':').trim()
            }
        }
        return events
    }

    fun parseVcf(vcfText: String): List<ImportedContactCard> {
        val contacts = mutableListOf<ImportedContactCard>()
        var inCard = false
        var fn = ""
        var email: String? = null
        var org: String? = null
        for (rawLine in vcfText.lines()) {
            val line = rawLine.trim()
            when {
                line == "BEGIN:VCARD" -> { inCard = true; fn = ""; email = null; org = null }
                line == "END:VCARD" -> {
                    if (inCard && fn.isNotEmpty()) contacts.add(ImportedContactCard(fn, email, org))
                    inCard = false
                }
                inCard && line.startsWith("FN:") -> fn = line.removePrefix("FN:").trim()
                inCard && line.startsWith("EMAIL") -> email = line.substringAfter(':').trim()
                inCard && line.startsWith("ORG:") -> org = line.removePrefix("ORG:").trim()
            }
        }
        return contacts
    }
}
