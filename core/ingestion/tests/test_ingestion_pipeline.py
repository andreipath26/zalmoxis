"""
Executable test suite for Zalmoxis Ingestion Engine.
Tests:
- TXT, Markdown ingestion and classification
- DOCX zipped XML generation and extraction
- EML email header and multipart parsing
- PDF raw/compressed stream parsing
- OCR text ingestion with amount, entity, obligation, and deadline extraction
- Hash provenance SHA-256 validation
"""

import email.message
import io
import os
import sys
import unittest
import zipfile
import zlib

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "../src")))
from ingestion_engine import DocumentIngestionEngine


class TestIngestionPipeline(unittest.TestCase):

    def setUp(self):
        self.engine = DocumentIngestionEngine()

    def test_markdown_technical_spec(self):
        content = """# Zalmoxis Architecture Specification
## API Endpoints and Schema
This specification outlines the protocol and data structure for on-device inference.
The architecture requires zero network round-trips.
Reference #SPEC-9021.
Contact: lead-architect@zalmoxis.local
"""
        res = self.engine.ingest_bytes(content.encode("utf-8"), "zalmoxis_spec.md")
        self.assertEqual(res.document_class, "TECHNICAL_SPEC")
        self.assertEqual(res.mime_type, "text/markdown")
        self.assertTrue(len(res.document_sha256) == 64)
        emails = [e["value"] for e in res.entities if e["type"] == "EMAIL"]
        self.assertIn("lead-architect@zalmoxis.local", emails)
        refs = [e["value"] for e in res.entities if e["type"] == "REFERENCE_ID"]
        self.assertIn("SPEC-9021", refs)

    def test_docx_invoice_extraction(self):
        # Construct a minimal in-memory .docx zip package
        docx_buffer = io.BytesIO()
        document_xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
    <w:body>
        <w:p><w:r><w:t>Acme Services LLC Tax Invoice</w:t></w:r></w:p>
        <w:p><w:r><w:t>Invoice #INV-2026-441</w:t></w:r></w:p>
        <w:p><w:r><w:t>Date: 2026-11-30</w:t></w:r></w:p>
        <w:p><w:r><w:t>Subtotal: $1,250.00</w:t></w:r></w:p>
        <w:p><w:r><w:t>Total Amount Due: $1,500.00</w:t></w:r></w:p>
        <w:p><w:r><w:t>Payment due by 2026-12-15 to avoid penalties.</w:t></w:r></w:p>
    </w:body>
</w:document>"""
        with zipfile.ZipFile(docx_buffer, "w") as z:
            z.writestr("word/document.xml", document_xml)

        res = self.engine.ingest_bytes(docx_buffer.getvalue(), "invoice_nov2026.docx")
        self.assertEqual(res.document_class, "INVOICE_BILL")
        orgs = [e["value"] for e in res.entities if e["type"] == "ORGANIZATION"]
        self.assertTrue(any("Acme Services LLC" in o for o in orgs))
        refs = [e["value"] for e in res.entities if e["type"] == "REFERENCE_ID"]
        self.assertIn("INV-2026-441", refs)

        # Check amounts
        amt_values = [a.value for a in res.amounts]
        self.assertIn(1250.00, amt_values)
        self.assertIn(1500.00, amt_values)

        # Check dates
        self.assertIn("2026-11-30", res.dates)
        self.assertIn("2026-12-15", res.dates)

        # Check obligations
        self.assertTrue(len(res.obligations) >= 1)
        self.assertEqual(res.obligations[0].obligation_type, "PAYMENT")
        self.assertEqual(res.obligations[0].deadline_iso, "2026-12-15")

    def test_eml_correspondence_parsing(self):
        eml_bytes = b"""From: andrei@zalmoxis.local
To: client@partner.org
Subject: Project Delivery Agreement
Date: Mon, 30 Nov 2026 10:00:00 +0000
Message-ID: <msg-12345@zalmoxis.local>
Content-Type: text/plain; charset="utf-8"

Dear Partner,

The team agrees to provide the staging release on 2026-12-05.
You shall pay the remaining balance of 4500 EUR upon delivery.

Best regards,
Andrei
"""
        res = self.engine.ingest_bytes(eml_bytes, "agreement.eml")
        self.assertEqual(res.document_class, "CORRESPONDENCE")
        self.assertEqual(res.metadata["subject"], "Project Delivery Agreement")
        self.assertEqual(res.metadata["from"], "andrei@zalmoxis.local")

        # Check obligations
        types = [o.obligation_type for o in res.obligations]
        self.assertIn("DELIVERY", types)
        self.assertIn("PAYMENT", types)

        amt_values = [(a.currency, a.value) for a in res.amounts]
        self.assertIn(("EUR", 4500.0), amt_values)

    def test_pdf_stream_decompression_and_extraction(self):
        # Create a synthetic PDF stream with FlateDecode text
        text_content = b"BT\n/F1 12 Tf\n(Contract between Apex Corp and Contractor) Tj\n(Contract #CON-7789) Tj\n(Shall not disclose confidential terms) Tj\nET"
        compressed = zlib.compress(text_content)
        pdf_raw = (
            b"%PDF-1.4\n1 0 obj\n<< /Length "
            + str(len(compressed)).encode("ascii")
            + b" /Filter /FlateDecode >>\nstream\n"
            + compressed
            + b"\nendstream\nendobj\ntrailer\n<< /Root 1 0 R >>\n%%EOF"
        )
        res = self.engine.ingest_bytes(pdf_raw, "vendor_contract.pdf")
        self.assertEqual(res.document_class, "LEGAL_CONTRACT")
        self.assertIn("Apex Corp", res.extracted_text)
        refs = [e["value"] for e in res.entities if e["type"] == "REFERENCE_ID"]
        self.assertIn("CON-7789", refs)
        obligations = [o for o in res.obligations if o.obligation_type == "COMPLIANCE"]
        self.assertTrue(len(obligations) >= 1)

    def test_ocr_receipt_ingestion(self):
        ocr_text = """SUPERMARKET EXPRESS SRL
Receipt #RCP-99120
Date: 2026-11-28
Items:
- Organic Coffee: 35.50 RON
- Sourdough Bread: 12.00 RON
Total: 47.50 RON
Payment: Card
Thank you for shopping!"""
        res = self.engine.ingest_ocr_text(ocr_text, "receipt_20261128.jpg")
        self.assertEqual(res.mime_type, "image/ocr-text")
        self.assertIn("SUPERMARKET EXPRESS SRL", [e["value"] for e in res.entities])
        self.assertIn("RCP-99120", [e["value"] for e in res.entities if e["type"] == "REFERENCE_ID"])
        amounts = {a.value: a.currency for a in res.amounts}
        self.assertIn(47.50, amounts)
        self.assertEqual(amounts[47.50], "RON")


if __name__ == "__main__":
    unittest.main()
