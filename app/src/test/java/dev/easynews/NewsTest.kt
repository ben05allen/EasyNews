package dev.easynews

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class NewsTest {
    private val story = Story("https://news.web.nhk/news/easy/20260401de123/20260401de123.html",
        LocalDate.of(2026, 4, 1), "山で <春> & 花", "雪がとけました。")

    @Test fun articleThemeFollowsSystemUnlessOverridden() {
        for (systemDark in listOf(false, true)) {
            assertEquals(systemDark, ThemeMode.SYSTEM.isDark(systemDark))
            val light = articleDocument(story, "<p>雪</p>", true, ThemeMode.LIGHT.isDark(systemDark))
            val dark = articleDocument(story, "<p>雪</p>", true, ThemeMode.DARK.isDark(systemDark))
            assertTrue(light.contains("color: #172e3c"))
            assertTrue(dark.contains("color: #f9f4e9"))
        }
    }

    @Test fun escapesHeadline() {
        val doc = articleDocument(story, "<p>雪</p>", true, false)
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

    @Test fun readsBookmarksFromOlderVersions() {
        val saved = """[{"url":"${story.url}","date":"2026-04-01","title":"山で <春> & 花","excerpt":"雪がとけました。"}]"""
        assertEquals(story, decode(saved).single())
    }
}
