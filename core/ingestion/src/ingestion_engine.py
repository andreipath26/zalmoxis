"""
Zalmoxis Core Document Ingestion & Information Extraction Engine
Supports local-first extraction for TXT, MD, PDF, DOCX, EML, and OCR payloads.
Extracts classification, entities, amounts, dates, obligations, and deadlines.
"""

import email
import hashlib
import json
import re
import sys
import xml.etree.ElementTree as ET
import zipfile
import zlib
from dataclasses import asdict, dataclass, field
from datetime import datetime, timezone
from email import policy
from typing import Any, Dict, List, Optional


@dataclass
class ExtractedAmount:
    currency: str
    value: float
    raw_text: str


@dataclass
class ExtractedObligation:
    obligation_text: str
    obligation_type: str  # "PAYMENT", "DELIVERY", "COMPLIANCE", "GENERAL"
    deadline_text: Optional[str] = None
    deadline_iso: Optional[str] = None


@dataclass
class IngestionResult:
    document_sha256: str
    filename: str
    mime_type: str
    document_class: str
    extracted_text: str
    entities: List[Dict[str, str]] = field(default_factory=list)
    amounts: List[ExtractedAmount] = field(default_factory=list)
    dates: List[str] = field(default_factory=list)
    obligations: List[ExtractedObligation] = field(default_factory=list)
    metadata: Dict[str, Any] = field(default_factory=dict)
    ingestion_timestamp: int = field(default_factory=lambda: int(datetime.now(timezone.utc).timestamp() * 1000))

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)


class DocumentIngestionEngine:
    """Deterministic, zero-cloud on-device document ingestion engine."""

    # Currencies supported
    CURRENCY_SYMBOLS = {
        "$": "USD",
        "€": "EUR",
        "£": "GBP",
        "¥": "JPY",
        "RON": "RON",
        "USD": "USD",
        "EUR": "EUR",
        "GBP": "GBP",
        "CAD": "CAD",
        "AUD": "AUD",
        "CHF": "CHF",
    }

    # Classification indicators
    CLASS_KEYWORDS = {
        "INVOICE_BILL": [
            "invoice", "bill to", "remit to", "amount due", "due date", "total due",
            "subtotal", "tax invoice", "balance due", "payment terms", "receipt"
        ],
        "LEGAL_CONTRACT": [
            "agreement", "contract", "parties hereto", "whereas", "terms and conditions",
            "indemnification", "confidentiality", "non-disclosure", "jurisdiction",
            "shall not", "covenant", "severability"
        ],
        "MEETING_NOTES": [
            "meeting minutes", "attendees", "agenda", "action items", "adjournment",
            "recap", "discussion summary", "notes from meeting", "decisions made"
        ],
        "CORRESPONDENCE": [
            "dear", "sincerely", "regards", "best regards", "subject:", "from:",
            "to:", "forwarded message", "wrote:", "re:"
        ],
        "TECHNICAL_SPEC": [
            "specification", "architecture", "api", "schema", "protocol",
            "requirements", "implementation", "rfc", "data structure", "endpoint"
        ],
    }

    def ingest_bytes(self, data: bytes, filename: str, mime_type: Optional[str] = None) -> IngestionResult:
        sha256 = hashlib.sha256(data).hexdigest()
        ext = filename.lower().rsplit(".", 1)[-1] if "." in filename else ""

        extracted_text = ""
        meta: Dict[str, Any] = {}

        if ext in ("txt", "md", "markdown", "log"):
            extracted_text = self._parse_plaintext(data)
            detected_mime = "text/plain" if ext != "md" else "text/markdown"
        elif ext == "pdf":
            extracted_text, meta = self._parse_pdf(data)
            detected_mime = "application/pdf"
        elif ext == "docx":
            extracted_text, meta = self._parse_docx(data)
            detected_mime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        elif ext in ("eml", "msg"):
            extracted_text, meta = self._parse_eml(data)
            detected_mime = "message/rfc822"
        elif ext in ("png", "jpg", "jpeg", "webp"):
            # Image payload: if raw string is provided as text metadata, or image bytes
            extracted_text = meta.get("ocr_text", "")
            detected_mime = f"image/{ext}"
        else:
            # Fallback to UTF-8 decoding
            try:
                extracted_text = data.decode("utf-8", errors="replace")
                detected_mime = mime_type or "application/octet-stream"
            except Exception:
                extracted_text = ""
                detected_mime = mime_type or "application/octet-stream"

        actual_mime = mime_type or detected_mime
        doc_class = self._classify(extracted_text, filename, meta)
        entities = self._extract_entities(extracted_text)
        amounts = self._extract_amounts(extracted_text)
        dates = self._extract_dates(extracted_text)
        obligations = self._extract_obligations(extracted_text)

        return IngestionResult(
            document_sha256=sha256,
            filename=filename,
            mime_type=actual_mime,
            document_class=doc_class,
            extracted_text=extracted_text,
            entities=entities,
            amounts=amounts,
            dates=dates,
            obligations=obligations,
            metadata=meta,
        )

    def ingest_ocr_text(self, ocr_text: str, filename: str, image_bytes: Optional[bytes] = None) -> IngestionResult:
        sha256 = hashlib.sha256(image_bytes if image_bytes else ocr_text.encode("utf-8")).hexdigest()
        meta = {"source": "ocr_vision", "has_image_bytes": image_bytes is not None}
        doc_class = self._classify(ocr_text, filename, meta)
        entities = self._extract_entities(ocr_text)
        amounts = self._extract_amounts(ocr_text)
        dates = self._extract_dates(ocr_text)
        obligations = self._extract_obligations(ocr_text)

        return IngestionResult(
            document_sha256=sha256,
            filename=filename,
            mime_type="image/ocr-text",
            document_class=doc_class,
            extracted_text=ocr_text,
            entities=entities,
            amounts=amounts,
            dates=dates,
            obligations=obligations,
            metadata=meta,
        )

    def _parse_plaintext(self, data: bytes) -> str:
        for enc in ("utf-8", "utf-16", "latin-1", "ascii"):
            try:
                return data.decode(enc)
            except UnicodeDecodeError:
                continue
        return data.decode("utf-8", errors="replace")

    def _parse_docx(self, data: bytes) -> tuple[str, Dict[str, Any]]:
        import io
        text_parts = []
        meta = {}
        with io.BytesIO(data) as buf:
            with zipfile.ZipFile(buf, "r") as z:
                if "word/document.xml" in z.namelist():
                    xml_content = z.read("word/document.xml")
                    tree = ET.fromstring(xml_content)
                    # Namespace for Word
                    namespaces = {"w": "http://schemas.openxmlformats.org/wordprocessingml/2006/main"}
                    for p in tree.iter("{http://schemas.openxmlformats.org/wordprocessingml/2006/main}p"):
                        p_texts = [
                            node.text for node in p.iter("{http://schemas.openxmlformats.org/wordprocessingml/2006/main}t")
                            if node.text
                        ]
                        if p_texts:
                            text_parts.append("".join(p_texts))
                if "docProps/core.xml" in z.namelist():
                    try:
                        core_xml = z.read("docProps/core.xml")
                        core_tree = ET.fromstring(core_xml)
                        for elem in core_tree:
                            tag = elem.tag.split("}")[-1]
                            if elem.text:
                                meta[tag] = elem.text
                    except Exception:
                        pass
        return "\n\n".join(text_parts), meta

    def _parse_eml(self, data: bytes) -> tuple[str, Dict[str, Any]]:
        msg = email.message_from_bytes(data, policy=policy.default)
        meta = {
            "from": msg.get("from", ""),
            "to": msg.get("to", ""),
            "subject": msg.get("subject", ""),
            "date": msg.get("date", ""),
            "message_id": msg.get("message-id", ""),
        }
        body_parts = []
        if msg.is_multipart():
            for part in msg.walk():
                content_type = part.get_content_type()
                content_disposition = str(part.get_content_disposition())
                if content_type == "text/plain" and "attachment" not in content_disposition:
                    payload = part.get_payload(decode=True)
                    if payload:
                        body_parts.append(payload.decode(part.get_content_charset() or "utf-8", errors="replace"))
        else:
            payload = msg.get_payload(decode=True)
            if payload:
                body_parts.append(payload.decode(msg.get_content_charset() or "utf-8", errors="replace"))

        full_text = f"From: {meta['from']}\nTo: {meta['to']}\nSubject: {meta['subject']}\nDate: {meta['date']}\n\n" + "\n".join(body_parts)
        return full_text.strip(), meta

    def _parse_pdf(self, data: bytes) -> tuple[str, Dict[str, Any]]:
        meta: Dict[str, Any] = {}
        extracted_strings = []

        # Find decompressed text streams or FlateDecode streams
        stream_matches = list(re.finditer(b"stream[\r\n]+(.*?)[\r\n]+endstream", data, re.DOTALL))
        for m in stream_matches:
            stream_bytes = m.group(1)
            # Try decompressing
            decompressed = None
            try:
                decompressed = zlib.decompress(stream_bytes)
            except Exception:
                try:
                    decompressed = zlib.decompress(stream_bytes, -15)
                except Exception:
                    decompressed = stream_bytes

            if decompressed:
                # Extract text within ( ... ) Tj or [ ... ] TJ
                text_matches = re.findall(rb"\((.*?)\)\s*Tj", decompressed)
                for tm in text_matches:
                    try:
                        extracted_strings.append(tm.decode("latin-1", errors="replace"))
                    except Exception:
                        pass
                array_matches = re.findall(rb"\[(.*?)\]\s*TJ", decompressed)
                for am in array_matches:
                    inner_texts = re.findall(rb"\((.*?)\)", am)
                    for it in inner_texts:
                        try:
                            extracted_strings.append(it.decode("latin-1", errors="replace"))
                        except Exception:
                            pass

        # If no streams yielded text, fallback to ASCII/Latin-1 strings inside parentheses
        if not extracted_strings:
            paren_matches = re.findall(rb"\(([A-Za-z0-9 .,:;!?/\\-_#%&*+=@'\"()]+)\)", data)
            for pm in paren_matches:
                if len(pm) > 3:
                    extracted_strings.append(pm.decode("latin-1", errors="replace"))

        text = " ".join(extracted_strings).strip()
        return text, meta

    def _classify(self, text: str, filename: str, meta: Dict[str, Any]) -> str:
        text_lower = text.lower()
        fn_lower = filename.lower()

        scores = {k: 0 for k in self.CLASS_KEYWORDS}

        # Filename heuristics
        if any(w in fn_lower for w in ["invoice", "factura", "bill", "receipt"]):
            scores["INVOICE_BILL"] += 5
        if any(w in fn_lower for w in ["contract", "agreement", "nda", "terms"]):
            scores["LEGAL_CONTRACT"] += 5
        if any(w in fn_lower for w in ["minute", "meeting", "notes", "agenda"]):
            scores["MEETING_NOTES"] += 5
        if any(w in fn_lower for w in ["spec", "architecture", "rfc", "design"]):
            scores["TECHNICAL_SPEC"] += 5

        # Metadata heuristics
        if "subject" in meta and "from" in meta:
            scores["CORRESPONDENCE"] += 6

        # Content keyword matching
        for cls_name, keywords in self.CLASS_KEYWORDS.items():
            for kw in keywords:
                if kw in text_lower:
                    scores[cls_name] += 1

        best_class = max(scores, key=lambda k: scores[k])
        if scores[best_class] >= 2:
            return best_class
        return "PERSONAL_NOTE"

    def _extract_entities(self, text: str) -> List[Dict[str, str]]:
        entities = []
        seen = set()

        # Email addresses
        emails = re.findall(r"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Z|a-z]{2,7}\b", text)
        for em in emails:
            if em not in seen:
                seen.add(em)
                entities.append({"type": "EMAIL", "value": em})

        # Organizations (Inc, LLC, Ltd, Corp, SRL, SA, GmbH, AG)
        org_pattern = r"\b([A-Z][A-Za-z0-9&.\s]{1,40}\b(?:Inc|LLC|Ltd|Corp|Corporation|SRL|S\.R\.L\.|SA|GmbH|AG))\b"
        orgs = re.findall(org_pattern, text)
        for o in orgs:
            clean_org = o.strip()
            if clean_org not in seen and len(clean_org) > 3:
                seen.add(clean_org)
                entities.append({"type": "ORGANIZATION", "value": clean_org})

        # Reference numbers: Invoice #, Contract #, Account #, Receipt #, Reference #
        ref_patterns = [
            r"\b(?:Invoice|Contract|Reference|Ref|Account|Order|Policy|Receipt)\b(?:\s+(?:Number|No\.?))?\s*[:#]\s*([A-Za-z0-9-_]{3,24})",
            r"\b(?:Invoice|Contract|Reference|Ref|Account|Order|Policy|Receipt)\s+([A-Z0-9]{2,10}-[A-Z0-9-_]{2,20})\b",
            r"\b(?:Invoice|Contract|Reference|Ref|Account|Order|Policy|Receipt)\s+(?:No\.?|Number)\s+([0-9]{3,20})\b",
        ]
        for pat in ref_patterns:
            matches = re.findall(pat, text, re.IGNORECASE)
            for r in matches:
                clean_r = r.strip()
                if clean_r not in seen and len(clean_r) >= 3:
                    seen.add(clean_r)
                    entities.append({"type": "REFERENCE_ID", "value": clean_r})

        return entities

    def _extract_amounts(self, text: str) -> List[ExtractedAmount]:
        amounts = []
        seen = set()

        # Regex for currency patterns: e.g. $1,234.56, € 450, 1200.00 USD, 500 RON
        amount_patterns = [
            r"([$€£¥])\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{2})?|[0-9]+(?:\.[0-9]{2})?)",
            r"([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{2})?|[0-9]+(?:\.[0-9]{2})?)\s*(USD|EUR|GBP|RON|CAD|AUD|CHF)",
        ]

        for pat in amount_patterns:
            matches = re.finditer(pat, text, re.IGNORECASE)
            for m in matches:
                g1, g2 = m.groups()
                if g1 in self.CURRENCY_SYMBOLS:
                    curr_str = self.CURRENCY_SYMBOLS[g1]
                    val_str = g2.replace(",", "")
                else:
                    curr_str = g2.upper()
                    val_str = g1.replace(",", "")
                try:
                    val = float(val_str)
                    raw = m.group(0)
                    key = (curr_str, val)
                    if key not in seen:
                        seen.add(key)
                        amounts.append(ExtractedAmount(currency=curr_str, value=val, raw_text=raw))
                except ValueError:
                    continue

        return amounts

    def _extract_dates(self, text: str) -> List[str]:
        dates = []
        seen = set()

        # ISO 8601 YYYY-MM-DD
        iso_matches = re.findall(r"\b(20[2-9][0-9]-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12][0-9]|3[01]))\b", text)
        for d in iso_matches:
            if d not in seen:
                seen.add(d)
                dates.append(d)

        # DD/MM/YYYY or MM/DD/YYYY
        slash_matches = re.findall(r"\b([0-3]?[0-9]/[0-1]?[0-9]/20[2-9][0-9])\b", text)
        for d in slash_matches:
            if d not in seen:
                seen.add(d)
                dates.append(d)

        # Month DD, YYYY e.g. "November 30, 2026" or "Nov 30, 2026"
        month_matches = re.findall(
            r"\b(?:January|February|March|April|May|June|July|August|September|October|November|December|Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\.?\s+[0-3]?[0-9],?\s+20[2-9][0-9]\b",
            text,
            re.IGNORECASE,
        )
        for d in month_matches:
            if d not in seen:
                seen.add(d)
                dates.append(d)

        return dates

    def _extract_obligations(self, text: str) -> List[ExtractedObligation]:
        obligations = []
        sentences = [s.strip() for s in re.split(r"(?:[\r\n]+|(?<=[.!?])\s+)", text) if s.strip()]

        obligation_keywords = [
            ("shall pay", "PAYMENT"),
            ("must pay", "PAYMENT"),
            ("due by", "PAYMENT"),
            ("payment due", "PAYMENT"),
            ("remit by", "PAYMENT"),
            ("agrees to provide", "DELIVERY"),
            ("shall deliver", "DELIVERY"),
            ("shall submit", "DELIVERY"),
            ("agrees to maintain", "COMPLIANCE"),
            ("shall not disclose", "COMPLIANCE"),
            ("shall comply", "COMPLIANCE"),
            ("must complete", "GENERAL"),
            ("deadline is", "GENERAL"),
        ]

        for s in sentences:
            cleaned = s.strip()
            s_lower = cleaned.lower()
            for kw, o_type in obligation_keywords:
                if kw in s_lower:
                    # Check for deadline in sentence
                    date_in_s = self._extract_dates(cleaned)
                    dl_text = date_in_s[0] if date_in_s else None

                    obligations.append(ExtractedObligation(
                        obligation_text=cleaned,
                        obligation_type=o_type,
                        deadline_text=dl_text,
                        deadline_iso=dl_text if (dl_text and re.match(r"^20\d\d-\d\d-\d\d$", dl_text)) else None,
                    ))
                    break

        return obligations
