package dev.easynews

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate

class NewsTest {
    private val entry = Entry(HOME + "20260401de123/20260401de123.html", LocalDate.of(2026, 4, 1))
    private val story = Story(entry, "山で <春> & 花", "雪がとけました。")

    @Test fun articleThemeFollowsSystemUnlessOverridden() {
        for (systemDark in listOf(false, true)) {
            assertEquals(systemDark, ThemeMode.SYSTEM.isDark(systemDark))
            val light = articleDocument(story, "<p>雪</p>", true, ThemeMode.LIGHT.isDark(systemDark))
            val dark = articleDocument(story, "<p>雪</p>", true, ThemeMode.DARK.isDark(systemDark))
            assertTrue(light.contains("color: #172e3c"))
            assertTrue(dark.contains("color: #f9f4e9"))
        }
    }

    @Test fun parsesBothIdFormatsAndRejectsUnrelatedUrls() {
        val old = HOME + "ne20260331123/ne20260331123.html"
        fun row(url: String, date: String) = "<url><loc>$url</loc><lastmod>$date</lastmod></url>"
        val xml = "<urlset>" +
            row(old, "2026-03-31") +
            row(HOME + "article/disaster.html", "2026-04-01") +
            row("https://example.org/news/easy/a/a.html", "2026-04-01") +
            row(HOME + "test/test.html", "not a date") +
            row(entry.url, "2026-04-01T09:00:00+09:00") +
            row(entry.url, "2026-03-31") + "</urlset>"
        assertEquals(listOf(entry, Entry(old, entry.date.minusDays(1))), parseIndex(xml))
        assertFalse(isArticle(HOME + "a/b.html"))
    }

    @Test fun previewsRemainHeadlinesOnly() {
        val page = """
            <meta property="og:title" content="山で &lt;春&gt; &amp; 花 | NHKやさしいことばニュース">
            <meta property="og:description" content="雪がとけました。...">
            <p>NHK ONEのご利用にあたって</p>
        """
        assertEquals(story, parseHeadline(entry, page))
        assertNull(readerBody(page))
        assertNull(readerBody("<div id='js-article-body'><p></p></div>"))
        assertNull(parseHeadline(entry, "<html><p>Unavailable</p></html>"))
    }

    @Test fun preservesReadingsAndDropsScriptsAndControls() {
        val html = """
            <p>Outside</p>
            <div id="js-article-body">
              <p onclick="bad()"><ruby>雪<rt>ゆき</rt></ruby>がとけました。</p>
              <button>Control</button><p><a href="https://example.org">花</a><script>bad()</script></p>
            </div>
        """
        val body = requireNotNull(readerBody(html))
        assertTrue(body.contains("<ruby>雪<rt>ゆき</rt></ruby>"))
        assertTrue(body.contains("<p>花</p>"))
        listOf("href", "bad", "onclick", "Control", "Outside").forEach { assertFalse(body.contains(it)) }
        val doc = articleDocument(story, body, false, false)
        assertTrue(doc.contains("山で &lt;春&gt; &amp; 花"))
    }

    @Test fun togglingFuriganaKeepsRubySpaceInTheSameDocument() {
        val body = "<p><ruby>雪<rt>ゆき</rt></ruby></p>"
        val visible = articleDocument(story, body, true, false)
        val hidden = articleDocument(story, body, false, false)
        assertEquals(visible, hidden.replace("class=\"hide-readings\"", "class=\"\""))
        assertTrue(hidden.contains(".hide-readings rt { visibility: hidden }"))
        assertTrue(hidden.contains(body))
        assertTrue(hidden.contains("default-src 'none'"))
        assertTrue(furiganaScript(false).endsWith("('hide-readings', true)"))
        assertTrue(furiganaScript(true).endsWith("('hide-readings', false)"))
    }

    @Test fun cacheRoundTrip() {
        assertEquals(listOf(story), decode(encode(listOf(story))))
        assertEquals(emptyList<Story>(), decode("invalid"))
    }

    @Test fun liveIndexAndHeadlines() {
        assumeTrue(System.getenv("EASY_NEWS_LIVE") == "1")
        runBlocking {
            val source = NewsSource()
            val entries = source.latest()
            assertTrue(entries.isNotEmpty())
            val stories = source.headlines(entries.take(3), emptyList())
            assertEquals(entries.take(3), stories.map { it.entry })
            assertTrue(stories.all { it.title.isNotBlank() && it.excerpt.isNotBlank() })
        }
    }
}
