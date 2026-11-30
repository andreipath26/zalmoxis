# Ingestion and Document Extraction Contract

## 1. Purpose & Guarantees
The Zalmoxis Ingestion Pipeline provides deterministic, local-first document parsing, classification, and structured information extraction for personal knowledge and memory formation.

All ingestion executes completely on-device without telemetry, cloud dependencies, or external API transmissions.

## 2. Supported Formats
1. **Plain Text & Markdown (`.txt`, `.md`, `.markdown`)**: Direct utf-8 extraction with structure parsing (headers, lists, tables).
2. **Portable Document Format (`.pdf`)**: Text streams, font-encoded character extraction, and positional line layout reconstruction.
3. **Word Processing Documents (`.docx`)**: OpenXML package extraction parsing `word/document.xml` paragraphs, tables, and runs.
4. **Email & Messages (`.eml`, `.msg`, RFC 822 / MIME format)**: Header parsing (From, To, Date, Subject, Message-ID), multipart boundary traversal, plaintext/html body extraction, and attachment metadata.
5. **Image & OCR (`.png`, `.jpg`, `.jpeg`, `.webp`)**: Text recognition bounding boxes, confidence scoring, and line reading order.

## 3. Classification Taxonomies
Every ingested document is classified into one of the following canonical document classes:
- `INVOICE_BILL`: Financial demands, billing notices, payment receipts with due dates and balances.
- `LEGAL_CONTRACT`: Agreements, terms, leases, NDAs containing formal clauses and legal obligations.
- `CORRESPONDENCE`: Emails, letters, chat exports, memos between individuals or organizations.
- `MEETING_NOTES`: Summaries, action items, attendee lists, agendas.
- `TECHNICAL_SPEC`: Architecture docs, manuals, code documentation, engineering plans.
- `PERSONAL_NOTE`: General notes, lists, reflections, journal entries.

## 4. Structured Extraction Targets
The pipeline extracts structured entities and invariants:
- **Entities**: Organizations, Persons, Locations, Account/Reference numbers.
- **Amounts**: Currency symbol/code, numeric quantity, VAT/tax, total payable.
- **Dates**: Absolute timestamps (ISO 8601), relative date references resolved against document date.
- **Obligations**: Specific affirmative or negative duties ("must pay", "shall provide", "agrees not to").
- **Deadlines**: Concrete calendar limits tied to an obligation ("by December 15, 2026").

## 5. Provenance & Digest
Every ingested artifact receives:
1. `document_sha256`: SHA-256 of the raw file bytes.
2. `extracted_at`: Unix millisecond timestamp.
3. `ingestion_receipt`: Cryptographic signature / hash link connecting the memory node to the source document.
