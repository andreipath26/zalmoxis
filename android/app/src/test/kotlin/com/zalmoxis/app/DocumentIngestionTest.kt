package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentIngestionTest {

    @Test
    fun testMarkdownSpecClassificationAndExtraction() {
        val content = """
            # Zalmoxis Runtime Architecture Specification
            Protocol and Schema for on-device execution.
            Contact: engineer@zalmoxis.ai
            Reference #SPEC-2026-X
        """.trimIndent()

        val res = DocumentIngestionPolicy.parsePlainTextOrMarkdown(content, "runtime_spec.md")
        assertEquals(DocumentClass.TECHNICAL_SPEC, res.documentClass)
        assertEquals("text/markdown", res.mimeType)
        assertTrue(res.entities.any { it.type == "EMAIL" && it.value == "engineer@zalmoxis.ai" })
        assertTrue(res.entities.any { it.type == "REFERENCE_ID" && it.value == "SPEC-2026-X" })
    }

    @Test
    fun testOcrReceiptWithAmountsAndEntities() {
        val ocr = """
            MEGA MARKET SRL
            Tax Receipt #RCP-88910
            Date: 2026-11-29
            Items:
            Espresso: 15.00 RON
            Total Amount Due: 15.00 RON
            Payment due by 2026-12-01.
        """.trimIndent()

        val res = DocumentIngestionPolicy.parseOcrText(ocr, "camera_capture.jpg")
        assertEquals(DocumentClass.INVOICE_BILL, res.documentClass)
        assertTrue(res.entities.any { it.type == "ORGANIZATION" && it.value.contains("MEGA MARKET SRL") })
        assertTrue(res.entities.any { it.type == "REFERENCE_ID" && it.value == "RCP-88910" })
        assertTrue(res.amounts.any { it.currency == "RON" && it.value == 15.0 })
        assertTrue(res.dates.contains("2026-11-29"))

        // Check obligation & deadline
        val paymentObligation = res.obligations.firstOrNull { it.obligationType == "PAYMENT" }
        assertNotNull(paymentObligation)
        assertEquals("2026-12-01", paymentObligation?.deadlineIso)
    }

    @Test
    fun testEmlCorrespondenceAndDeliveryObligation() {
        val eml = """
            From: coordinator@partner.org
            To: andrei@zalmoxis.local
            Subject: Deliverables and Milestones
            Date: 2026-11-25

            Hi Andrei,
            The contractor agrees to provide the build by 2026-12-10.
            You must pay $2,500.00 upon acceptance.
        """.trimIndent()

        val res = DocumentIngestionPolicy.parseEmlText(eml, "milestones.eml")
        assertEquals(DocumentClass.CORRESPONDENCE, res.documentClass)
        assertEquals("Deliverables and Milestones", res.metadata["subject"])
        assertTrue(res.amounts.any { it.currency == "USD" && it.value == 2500.0 })

        val deliv = res.obligations.firstOrNull { it.obligationType == "DELIVERY" }
        assertNotNull(deliv)
        assertEquals("2026-12-10", deliv?.deadlineIso)

        val pay = res.obligations.firstOrNull { it.obligationType == "PAYMENT" }
        assertNotNull(pay)
    }
}
