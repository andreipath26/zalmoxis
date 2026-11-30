import unittest
from core.research.connectors.research_connectors import (
    ArxivResearchParser,
    RssFeedParser,
    WebArticleScraper,
    YouTubeTranscriptExtractor,
)


class TestResearchConnectors(unittest.TestCase):
    def test_rss_feed_parser(self):
        rss_xml = """<?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0">
          <channel>
            <title>AI Research Dispatch</title>
            <item>
              <title>Advances in On-Device LLM Quantization</title>
              <link>https://example.com/on-device-quant</link>
              <description>Comprehensive overview of 4-bit and 2-bit quantization techniques.</description>
              <pubDate>Mon, 30 Nov 2026 12:00:00 GMT</pubDate>
            </item>
          </channel>
        </rss>"""
        items = RssFeedParser.parse_feed_xml(rss_xml)
        self.assertEqual(len(items), 1)
        self.assertEqual(items[0].title, "Advances in On-Device LLM Quantization")
        self.assertEqual(items[0].url, "https://example.com/on-device-quant")
        self.assertEqual(items[0].source_type, "rss_feed")

    def test_arxiv_research_parser(self):
        atom_xml = """<?xml version="1.0" encoding="UTF-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom">
          <entry>
            <title>Graphiti: Knowledge Graphs for Episodic AI Memory</title>
            <link href="https://arxiv.org/abs/2410.12345"/>
            <summary>Autonomous agent memory evaluation across dynamic temporal environments.</summary>
          </entry>
        </feed>"""
        item = ArxivResearchParser.parse_arxiv_entry(atom_xml)
        self.assertNotNull = item is not None
        self.assertTrue(self.assertNotNull)
        self.assertEqual(item.source_type, "arxiv_paper")
        self.assertIn("Graphiti", item.title)

    def test_youtube_vtt_transcript_cleaner(self):
        vtt = """WEBVTT
Kind: captions
Language: en

00:00:01.000 --> 00:00:03.500
Welcome to the Zalmoxis local AI tutorial.

00:00:03.500 --> 00:00:06.000
In this session we cover private memory graphs.
In this session we cover private memory graphs.
"""
        cleaned = YouTubeTranscriptExtractor.clean_vtt_transcript(vtt)
        self.assertNotIn("WEBVTT", cleaned)
        self.assertNotIn("00:00:01.000", cleaned)
        self.assertIn("Welcome to the Zalmoxis local AI tutorial.", cleaned)
        self.assertIn("private memory graphs.", cleaned)

    def test_web_article_scraper(self):
        html = """
        <html>
          <head><title>Test Article</title><style>.hidden { display: none; }</style></head>
          <body>
            <script>console.log("analytics");</script>
            <header><nav><a href="/">Home</a></nav></header>
            <article>
              <h1>Air-Gapped AI Systems</h1>
              <p>Tactical edge deployments require zero network dependencies and deterministic hardware wipe protocols.</p>
            </article>
          </body>
        </html>
        """
        text = WebArticleScraper.extract_article_text(html)
        self.assertNotIn("console.log", text)
        self.assertNotIn("display: none", text)
        self.assertIn("Air-Gapped AI Systems", text)
        self.assertIn("Tactical edge deployments", text)


if __name__ == "__main__":
    unittest.main()
