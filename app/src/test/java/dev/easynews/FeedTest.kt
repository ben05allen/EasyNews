package dev.easynews

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

class FeedTest {
    private val id = "20260401de123"
    private val key = "https://news.web.nhk/news/easy/$id/$id.html"
    private val original = key.replace("news.web.nhk", "www3.nhk.or.jp")
    private val description = """
        &lt;img src="https://example.org/photo.jpg"&gt;
        &lt;p&gt;&lt;ruby&gt;春&lt;rt&gt;はる&lt;/rt&gt;&lt;/ruby&gt;です。&lt;/p&gt;
        &lt;p&gt;花が咲きました。&lt;/p&gt;
        &lt;audio src="https://example.org/audio.mp3"&gt;&lt;/audio&gt;
        &lt;ul&gt;&lt;li&gt;&lt;a href="$original"&gt;Original&lt;/a&gt;&lt;/li&gt;&lt;/ul&gt;
    """
    private fun item(
        title: String = "春の山",
        date: String = "Tue, 31 Mar 2026 16:00:00 +0000",
        html: String = description
    ) = """<item><title>$title</title><pubDate>$date</pubDate><description>$html</description></item>"""

    private fun feed(vararg items: String) = """<?xml version="1.0" encoding="utf-8"?>
        <rss version="2.0"><channel><title>News</title>${items.joinToString("")}</channel></rss>"""

    @Test fun readsEscapedHtmlAndUsesExistingBookmarkKeys() {
        val article = parseFeed(feed(item())).single()
        assertEquals(Story(key, LocalDate.of(2026, 4, 1), "春の山", "春です。"), article.story)
        assertTrue(article.body.contains("<ruby>春<rt>はる</rt></ruby>"))
        assertTrue(article.body.contains("花が咲きました。"))
        listOf("Original", "audio", "img", "https:").forEach { assertFalse(article.body.contains(it)) }
    }

    @Test fun cleansCdataAndRetainsOnlyTextAndReadings() {
        val html = """<![CDATA[<script>bad()</script><p onclick="bad()"><a href="javascript:bad()">雪</a><br>
            <ruby>山<rp>(</rp><rt>やま</rt><rp>)</rp></ruby><button>Control</button></p>
            <a href="$key">Original</a>]]>"""
        val article = parseFeed(feed(item(html = html))).single()
        assertEquals("雪 山", article.story.excerpt)
        assertTrue(article.body.contains("<rt>やま</rt>"))
        assertTrue(article.body.contains("<br>"))
        listOf("bad", "Control", "href", "onclick", "script").forEach { assertFalse(article.body.contains(it)) }
    }

    @Test fun sortsByPublicationTimeAndDeduplicatesAcrossDomains() {
        val newer = "Wed, 1 Apr 2026 20:10:00 +0900"
        val middle = item("Middle", "Wed, 1 Apr 2026 14:05:00 +0900", description.replace(id, "ne01"))
        val articles = parseFeed(feed(item(), middle, item("Newest", newer, description.replace(original, key))))
        assertEquals(listOf("Newest", "Middle"), articles.map { it.story.title })
    }

    @Test fun skipsInvalidStoriesAndRejectsUnrelatedLinks() {
        val articles = parseFeed(feed(
            item(title = ""), item(date = "unknown"), item(html = "<![CDATA[<a href='$key'>Story</a>]]>"),
            item(html = description.replace("www3.nhk.or.jp", "example.org")),
            item(html = description.replace("$id.html", "other.html")), item("Valid")
        ))
        assertEquals("Valid", articles.single().story.title)
    }

    @Test fun failedOrTruncatedFeedCannotReplaceCachedStories() {
        listOf("", "<html>Unavailable</html>", feed(), feed(item()).dropLast(12)).forEach {
            assertThrows(IOException::class.java) { parseFeed(it) }
        }
    }

    private fun source(responseText: String, code: Int = 200): NewsSource {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("https://nhkeasier.com/feed/", request.url.toString())
            assertNull(request.header("Cookie"))
            Response.Builder().request(request).code(code).message("Test").protocol(Protocol.HTTP_1_1)
                .body(responseText.toResponseBody()).build()
        }.build()
        return NewsSource(client)
    }

    @Test fun downloadsFullFeedInOneRequest() = runBlocking {
        val items = (1..15).map { item(html = description.replace(id, "article$it")) }
        val articles = source(feed(*items.toTypedArray())).articles()
        assertEquals(15, articles.size)
        assertTrue(articles.all { it.body.contains("<rt>") })
    }

    @Test fun rejectsFailedAndOversizedResponses() {
        assertThrows(IOException::class.java) { runBlocking { source(feed(item()), 503).articles() } }
        val oversized = feed(item()) + " ".repeat(4 * 1024 * 1024)
        assertThrows(IOException::class.java) { runBlocking { source(oversized).articles() } }
    }

    @Test fun liveFeedHasFullArticlesWithReadings() {
        assumeTrue(System.getenv("EASY_NEWS_LIVE") == "1")
        val articles = runBlocking { NewsSource().articles() }
        assertTrue(articles.isNotEmpty())
        assertTrue(articles.all { it.story.title.isNotBlank() && it.body.contains("<p>") })
        assertTrue(articles.any { it.body.contains("<rt>") })
    }
}
