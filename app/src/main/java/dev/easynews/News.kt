package dev.easynews

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import org.jsoup.safety.Safelist
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit

private const val FEED = "https://nhkeasier.com/feed/"
private const val MAX_BYTES = 4L * 1024 * 1024
internal val tokyo = ZoneId.of("Asia/Tokyo")
private val original = Regex("""https://(?:www3\.nhk\.or\.jp|news\.web\.nhk)/news/easy/([A-Za-z0-9_-]+)/\1\.html""")
private val allowed = Safelist.none().addTags("p", "br", "ruby", "rb", "rt", "rp")

data class Story(val url: String, val date: LocalDate, val title: String, val excerpt: String)
data class Article(val story: Story, val body: String)

// The original URL is the cache key used by previous versions, never a download target.
internal fun articleKey(url: String): String? {
    val id = original.matchEntire(url)?.groupValues?.get(1) ?: return null
    return "https://news.web.nhk/news/easy/$id/$id.html"
}

private fun parseItem(item: Element): Pair<ZonedDateTime, Article>? {
    val title = item.selectFirst("title")?.text()?.takeIf { it.isNotBlank() } ?: return null
    val published = try {
        ZonedDateTime.parse(item.selectFirst("pubDate")?.text() ?: return null, DateTimeFormatter.RFC_1123_DATE_TIME)
            .withZoneSameInstant(tokyo)
    } catch (_: DateTimeParseException) {
        return null
    }
    val description = item.selectFirst("description")?.wholeText() ?: return null
    val content = Jsoup.parseBodyFragment(description).body()
    val url = content.select("a[href]").firstNotNullOfOrNull { articleKey(it.attr("href")) } ?: return null
    content.select("script, style, noscript, iframe, button, nav, audio, video, ul, ol").remove()
    val paragraphs = content.select("p").filter { it.text().isNotBlank() }
    val first = paragraphs.firstOrNull() ?: return null
    val body = Jsoup.clean(paragraphs.joinToString("") { it.outerHtml() }, allowed)
    first.select("rt, rp").remove()
    val story = Story(url, published.toLocalDate(), title, first.text())
    return published to Article(story, body)
}

internal fun parseFeed(xml: String): List<Article> {
    if (!xml.trimEnd().endsWith("</rss>")) throw IOException("Incomplete RSS feed")
    val items = Jsoup.parse(xml, "", Parser.xmlParser()).select("rss > channel > item")
    return items.mapNotNull(::parseItem).sortedByDescending { it.first }
        .map { it.second }.distinctBy { it.story.url }
        .ifEmpty { throw IOException("No complete articles in feed") }
}

class NewsSource(
    private val client: OkHttpClient = OkHttpClient.Builder().followRedirects(false)
        .callTimeout(25, TimeUnit.SECONDS).build()
) {
    suspend fun articles(): List<Article> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(FEED).header("User-Agent", "EasyNews/${BuildConfig.VERSION_NAME} (personal RSS reader)").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val source = response.body?.source() ?: throw IOException("Missing RSS feed")
            if (source.request(MAX_BYTES + 1)) throw IOException("RSS feed exceeded size limit")
            parseFeed(source.readUtf8())
        }
    }
}
