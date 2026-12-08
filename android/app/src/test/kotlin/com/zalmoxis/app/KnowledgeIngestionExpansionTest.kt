package com.zalmoxis.app

import com.zalmoxis.app.knowledge.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class KnowledgeIngestionExpansionTest {

    private fun buildZip(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun officeTabularEncryptedPdfAndSafeZip() {
        val docxBytes = buildZip(mapOf("word/document.xml" to "<w:p><w:t>Hello Zalmoxis DOCX</w:t></w:p>"))
        assertTrue(OfficeDocumentParser.extractTextFromOfficeZip("spec.docx", docxBytes).contains("Hello Zalmoxis DOCX"))

        val profile = TabularDataProfiler.profileCsvOrTsv("amount,date,note\n42.50,2026-12-08,Lunch")
        assertEquals(1, profile.rowCount)
        assertEquals("numeric", profile.columns["amount"])
        assertEquals("date", profile.columns["date"])

        assertTrue(EncryptedPdfDetector.isEncryptedPdf("%PDF-1.7\n1 0 obj<</Encrypt 2 0 R>>".toByteArray()))
        assertFalse(EncryptedPdfDetector.isEncryptedPdf("%PDF-1.7\n1 0 obj<</Type/Catalog>>".toByteArray()))

        val safeZip = buildZip(mapOf("notes/a.md" to "# Hello"))
        assertEquals(1, SafeZipArchiveExtractor.extract(safeZip).size)

        val evilZip = buildZip(mapOf("../../etc/passwd" to "bad"))
        var blocked = false
        try {
            SafeZipArchiveExtractor.extract(evilZip)
        } catch (_: IllegalArgumentException) {
            blocked = true
        }
        assertTrue(blocked)
    }

    @Test
    fun codebaseMediaAndSemanticChunking() {
        assertTrue(CodebaseAndOpenApiIngestor.shouldIgnore("build/tmp/a.kt", listOf("build/")))
        assertEquals(listOf("greet"), CodebaseAndOpenApiIngestor.extractSymbols("A.kt", "fun greet() = 1").map { it.symbolName })
        assertEquals(listOf("/v1/sync"), CodebaseAndOpenApiIngestor.extractOpenApiEndpoints("paths:\n  /v1/sync:\n    post:"))

        assertTrue(MediaTranscriptMetadataIngestor.isSupportedMedia("call.m4a"))
        val rec = MediaTranscriptMetadataIngestor.createRecord("call.m4a", 90, "Action: ship")
        assertEquals("audio", rec.mediaType)

        val chunks = SemanticDocumentChunker.chunkMarkdown("# Intro\nHello world\n# Next\nMore text")
        assertEquals(2, chunks.size)
        assertEquals("Intro", chunks[0].heading)

        val reg = IncrementalHashRegistry()
        val data = "same".toByteArray()
        assertTrue(reg.shouldReindex("a.md", data))
        assertFalse(reg.shouldReindex("a.md", data))
    }

    @Test
    fun personalTakeoutFeedsHighlightsAndCalendar() {
        val gptJson = """[{"title":"Plan","mapping":{"1":{"message":{"author":{"role":"user"},"content":{"parts":["Ship v1"]}}}}}]"""
        assertEquals(1, AiChatArchiveImporter.parseChatGptConversations(gptJson).size)

        val wa = MessagingArchiveImporter.parseWhatsAppTxt("[12/08/26, 10:00 AM] Alice: Send the contract")
        assertEquals("Alice", wa.first().sender)

        val tg = MessagingArchiveImporter.parseTelegramJson("""{"messages":[{"from":"Bob","date":"2026-12-08","text":"Confirmed"}]}""")
        assertEquals("Bob", tg.first().sender)

        val enex = NotesTakeoutImporter.parseEvernoteEnex("<en-export><note><title>Idea</title><content><en-note>Build offline</en-note></content><tag>ai</tag></note></en-export>")
        assertEquals("Idea", enex.first().title)
        assertEquals(listOf("ai"), enex.first().tags)

        val mbox = EmailArchiveImporter.parseMbox("From a@b.com Mon Dec 8\nFrom: a@b.com\nSubject: Hi\nDate: Today\n\nBody text")
        assertEquals("Hi", mbox.first().subject)

        val opml = RssAtomOpmlParser.parseOpml("""<outline text="Tech" xmlUrl="https://example.com/rss.xml"/>""")
        assertEquals("https://example.com/rss.xml", opml.first().xmlUrl)
        val items = RssAtomOpmlParser.parseFeedItems("<rss><channel><item><title>Post</title><link>https://example.com/1</link></item></channel></rss>")
        assertEquals("Post", items.first().title)

        val kindle = BookHighlightsImporter.parseKindleClippings("Deep Work\n- Highlight\n\nFocus matters.\n==========")
        assertEquals("Deep Work", kindle.first().bookTitle)

        val bms = BookmarksAndReadLaterImporter.parseBookmarksHtml("""<A HREF="https://zalmoxis.local">Zalmoxis</A>""")
        assertEquals("Zalmoxis", bms.first().title)

        val events = CalendarAndContactsImporter.parseIcs("BEGIN:VEVENT\nSUMMARY:Review\nDTSTART:20261209T090000Z\nEND:VEVENT")
        assertEquals("Review", events.first().summary)

        val contacts = CalendarAndContactsImporter.parseVcf("BEGIN:VCARD\nFN:Alice Smith\nEMAIL:alice@acme.com\nORG:Acme\nEND:VCARD")
        assertEquals("Alice Smith", contacts.first().fullName)
    }
}
