package dev.easynews

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import org.jsoup.safety.Safelist
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

const val HOME = "https://news.web.nhk/news/easy/"
private val articlePath = Regex("""([a-zA-Z0-9_-]+)/\1\.html""")

data class Entry(val url: String, val date: LocalDate)
data class Story(val entry: Entry, val title: String, val excerpt: String) {
    val url get() = entry.url
}

fun isArticle(url: String) = url.startsWith(HOME) && articlePath.matches(url.removePrefix(HOME))

fun parseIndex(xml: String): List<Entry> =
    Jsoup.parse(xml, "", Parser.xmlParser()).select("url").mapNotNull { item ->
        val url = item.selectFirst("loc")?.text() ?: return@mapNotNull null
        if (!isArticle(url)) return@mapNotNull null
        val date = item.selectFirst("lastmod")?.text()?.take(10) ?: return@mapNotNull null
        runCatching { Entry(url, LocalDate.parse(date)) }.getOrNull()
    }.sortedByDescending { it.date }.distinctBy { it.url }

fun parseHeadline(entry: Entry, html: String): Story? {
    val doc = Jsoup.parse(html.substringBefore("</head>"))
    fun meta(name: String) = doc.selectFirst("meta[property=og:$name]")?.attr("content").orEmpty()
    val title = meta("title").ifBlank { doc.title() }.substringBeforeLast("|").trim()
    if (title.isBlank() || title.startsWith("NHKやさしいことばニュース")) return null
    val excerpt = meta("description").replace(Regex("""\s+"""), " ").trim().removeSuffix("...")
    return Story(entry, title, excerpt)
}

// Only keep the text and its readings. Site controls, links and scripts stay in the original page.
fun readerBody(html: String): String? {
    val body = Jsoup.parseBodyFragment(html).selectFirst("#js-article-body, .article-body") ?: return null
    return cleanParagraphs(body)
}

fun cleanParagraphs(body: Element): String? {
    body.select("button, script, style, noscript, iframe").remove()
    val paragraphs = body.select("p").filter { it.text().isNotBlank() }
    if (paragraphs.isEmpty()) return null
    return Jsoup.clean(
        paragraphs.joinToString("") { it.outerHtml() },
        Safelist.none().addTags("p", "br", "ruby", "rb", "rt", "rp")
    )
}

class NewsSource(
    client: OkHttpClient = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build(),
    private val session: (String) -> String? = { null }
) {
    // Keep NHK session cookies on their original host, including on redirects.
    private val http = client.newBuilder().followRedirects(false).build()

    private class HttpFailure(val status: Int) : IOException("HTTP $status")

    private suspend fun fetch(url: String, cookie: String? = null) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
        if (url.startsWith(HOME) && !cookie.isNullOrBlank()) request.header("Cookie", cookie)
        http.newCall(request.build()).execute().use { response ->
            if (!response.isSuccessful) throw HttpFailure(response.code)
            response.body?.string() ?: throw IOException("Empty response")
        }
    }

    suspend fun topNews(): List<Story> = withContext(Dispatchers.IO) {
        val url = HOME + "top-list.json"
        val cookie = session(url)
        if (cookie.isNullOrBlank()) return@withContext emptyList()
        try {
            parseTopNews(fetch(url, cookie))
        } catch (_: IOException) {
            // An expired session still permits browsing the public index.
            emptyList()
        }
    }

    suspend fun article(url: String): String? = withContext(Dispatchers.IO) {
        require(isArticle(url))
        try {
            readerBody(fetch(url, session(url)))
        } catch (failure: HttpFailure) {
            if (failure.status in 300..399 || failure.status == 401 || failure.status == 403) null
            else throw failure
        }
    }

    suspend fun articles(base: String, now: Instant = Instant.now()): List<Article> =
        withContext(Dispatchers.IO) {
            val url = apiRequest(base, now.minus(14, ChronoUnit.DAYS), now)
            parseArticles(fetch(url)).take(12)
        }

    suspend fun archivedArticle(base: String, entry: Entry): String? = withContext(Dispatchers.IO) {
        val start = entry.date.atStartOfDay(ZoneId.of("Asia/Tokyo")).toInstant()
        val url = apiRequest(base, start, start.plus(1, ChronoUnit.DAYS))
        parseArticles(fetch(url)).firstOrNull { it.story.url == entry.url }?.body
    }

    suspend fun latest() = withContext(Dispatchers.Default) {
        parseIndex(fetch(HOME + "sitemap/sitemap.xml")).take(12)
    }

    suspend fun headlines(
        entries: List<Entry>,
        cached: List<Story>,
        onProgress: (List<Story>) -> Unit = {}
    ): List<Story> = coroutineScope {
        val known = cached.associateBy { it.entry }
        val results = mutableListOf<Story>()
        for (batch in entries.chunked(3)) {
            results += batch.map { entry ->
                async(Dispatchers.Default) {
                    known[entry] ?: try {
                        parseHeadline(entry, fetch(entry.url))
                    } catch (_: IOException) {
                        null
                    }
                }
            }.awaitAll().filterNotNull()
            onProgress(results.toList())
        }
        results
    }
}
