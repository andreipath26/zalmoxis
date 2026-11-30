"""
Zalmoxis Core Research Connectors
Local, API-key-free parsers for public web and scholarly research:
- RSS / Atom feed parser
- arXiv research paper abstract extractor
- YouTube transcript / VTT caption extractor
- Web article HTML stripper
"""

import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from typing import Any, Dict, List, Optional


@dataclass
class ResearchItem:
    title: str
    url: str
    summary: str
    source_type: str
    published_date: Optional[str] = None


class RssFeedParser:
    @classmethod
    def parse_feed_xml(cls, xml_text: str) -> List[ResearchItem]:
        items = []
        try:
            root = ET.fromstring(xml_text)
            # Support RSS 2.0 (<channel><item>) and Atom (<feed><entry>)
            rss_items = root.findall(".//item")
            if rss_items:
                for it in rss_items:
                    title = it.findtext("title") or "Untitled"
                    link = it.findtext("link") or ""
                    desc = it.findtext("description") or ""
                    pub = it.findtext("pubDate")
                    items.append(ResearchItem(title=title.strip(), url=link.strip(), summary=desc.strip(), source_type="rss_feed", published_date=pub))
            else:
                atom_entries = root.findall(".//{http://www.w3.org/2005/Atom}entry") or root.findall(".//entry")
                for entry in atom_entries:
                    title = entry.findtext("{http://www.w3.org/2005/Atom}title") or entry.findtext("title") or "Untitled"
                    link_elem = entry.find("{http://www.w3.org/2005/Atom}link")
                    if link_elem is None:
                        link_elem = entry.find("link")
                    link = link_elem.attrib.get("href", "") if link_elem is not None else ""
                    summary = entry.findtext("{http://www.w3.org/2005/Atom}summary") or entry.findtext("summary") or ""
                    items.append(ResearchItem(title=title.strip(), url=link.strip(), summary=summary.strip(), source_type="atom_feed"))
        except Exception:
            pass
        return items


class ArxivResearchParser:
    @classmethod
    def parse_arxiv_entry(cls, xml_entry_text: str) -> Optional[ResearchItem]:
        items = RssFeedParser.parse_feed_xml(xml_entry_text)
        if items:
            item = items[0]
            item.source_type = "arxiv_paper"
            return item
        return None


class YouTubeTranscriptExtractor:
    VTT_TIMESTAMP_REGEX = re.compile(r"\d{2}:\d{2}:\d{2}\.\d{3}\s*-->\s*\d{2}:\d{2}:\d{2}\.\d{3}")

    @classmethod
    def clean_vtt_transcript(cls, vtt_text: str) -> str:
        lines = vtt_text.splitlines()
        text_lines = []
        for line in lines:
            trimmed = line.strip()
            if not trimmed or trimmed == "WEBVTT" or cls.VTT_TIMESTAMP_REGEX.match(trimmed) or trimmed.isdigit():
                continue
            text_lines.append(trimmed)

        # Remove consecutive duplicate lines common in live captions
        deduped = []
        for line in text_lines:
            if not deduped or deduped[-1] != line:
                deduped.append(line)

        return " ".join(deduped)


class WebArticleScraper:
    TAG_REGEX = re.compile(r"<[^>]+>")
    SCRIPT_STYLE_REGEX = re.compile(r"<(script|style)[^>]*>.*?</\1>", re.DOTALL | re.IGNORECASE)

    @classmethod
    def extract_article_text(cls, html_content: str) -> str:
        # Strip script and style blocks
        clean = cls.SCRIPT_STYLE_REGEX.sub("", html_content)
        # Strip remaining tags
        text = cls.TAG_REGEX.sub(" ", clean)
        # Normalize whitespace
        return re.sub(r"\s+", " ", text).strip()
