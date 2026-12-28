package dev.easynews

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import org.jsoup.safety.Safelist
import java.io.IOException
import java.time.LocalDate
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
    body.select("button, script, style, noscript, iframe").remove()
    val paragraphs = body.select("p").filter { it.text().isNotBlank() }
    if (paragraphs.isEmpty()) return null
    return Jsoup.clean(
        paragraphs.joinToString("") { it.outerHtml() },
        Safelist.none().addTags("p", "br", "ruby", "rb", "rt", "rp")
    )
}

class NewsSource {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    private suspend fun fetch(url: String) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("NHK returned HTTP ${response.code}")
            response.body?.string() ?: throw IOException("Empty response")
        }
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
