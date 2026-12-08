package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentIngestionPhase2Test {

    @Test
    fun `parseDocxBytes extracts word document xml text and obligations`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>Vendor Agreement for Acme Corp.</w:t></w:r></w:p>
                <w:p><w:r><w:t>Client shall pay $1,250.00 by 2026-12-20.</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(xml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val result = DocumentIngestionPolicy.parseDocxBytes(baos.toByteArray(), "vendor_contract.docx")
        assertTrue(result.extractedText.contains("Vendor Agreement for Acme Corp."))
        assertTrue(result.extractedText.contains("shall pay"))
        assertEquals(DocumentClass.LEGAL_CONTRACT, result.documentClass)
        assertTrue(result.obligations.isNotEmpty())
        assertEquals("PAYMENT", result.obligations.first().obligationType)
    }

    @Test
    fun `parsePdfBytes extracts literal Tj and TJ text operators`() {
        val fakePdf = """
            %PDF-1.4
            1 0 obj << /Type /Catalog >> endobj
            BT /F1 12 Tf 72 720 Td (Invoice #402 due by 2026-12-31) Tj ET
            BT [(Total amount: ) (\$500.00)] TJ ET
        """.trimIndent().toByteArray(Charsets.ISO_8859_1)

        val result = DocumentIngestionPolicy.parsePdfBytes(fakePdf, "invoice_402.pdf")
        assertTrue(result.extractedText.contains("Invoice #402"))
        assertTrue(result.extractedText.contains("\$500.00"))
        assertEquals(DocumentClass.INVOICE_BILL, result.documentClass)
        assertTrue(result.amounts.any { it.rawText.contains("500.00") })
    }
}
