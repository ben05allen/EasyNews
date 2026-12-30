import unittest
from datetime import timedelta

from easynews import PrivateServer, date_range, parse_feed

SAMPLE = b"""<rss><channel>
<item><title>Example</title><pubDate>Thu, 01 Jan 2026 09:00:00 +0900</pubDate>
<description><![CDATA[
<img src="/photo"><p class="story"><ruby>Snow<rt>reading</rt></ruby> &amp; ice</p>
<p>Second paragraph</p>
<a href="https://www3.nhk.or.jp/news/easy/test1/test1.html">Original</a>
]]></description></item>
<item><title>Preview only</title></item>
</channel></rss>"""


class FeedTests(unittest.TestCase):
    def test_preserves_ruby_and_excludes_media(self):
        story, = parse_feed(SAMPLE)
        self.assertEqual(story["newsId"], "test1")
        self.assertEqual(story["bodyWithoutHtml"], "Snow & ice\nSecond paragraph")
        self.assertEqual(story["publishedAtUtc"], "2026-01-01T00:00:00Z")
        self.assertIn("<rt>reading</rt>", story["body"])
        self.assertNotIn("<img", story["body"])
        self.assertNotIn("Original", story["body"])

    def test_does_not_replace_feed_with_empty_data(self):
        with self.assertRaises(ValueError):
            parse_feed(b"<rss><channel/></rss>")

    def test_restricts_clients_to_phone_and_host(self):
        with PrivateServer(("127.0.0.1", 0), None) as server:
            server.allowed = {"192.0.2.1", "192.0.2.2"}
            for address in server.allowed:
                self.assertTrue(server.verify_request(None, (address, 1234)))
            with self.assertLogs(level="WARNING"):
                self.assertFalse(server.verify_request(None, ("192.0.2.3", 1234)))

    def test_date_window(self):
        start, end = date_range("startDate=2026-01-01T00%3A00%3A00Z&endDate=2026-01-15T00:00:00Z")
        self.assertEqual(end - start, timedelta(days=14))
        with self.assertRaises(ValueError):
            date_range("startDate=2026-01-01T00:00:00Z&endDate=2026-02-01T00:00:00Z")
