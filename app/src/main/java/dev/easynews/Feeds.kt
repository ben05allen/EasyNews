package dev.easynews

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Entities
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

data class Article(val story: Story, val body: String)

private val tokyo = ZoneId.of("Asia/Tokyo")

// A bare Tailscale IPv4 address uses the bundled server's HTTPS port.
fun serverAddress(input: String): String {
    val value = input.trim()
    val ip = value.split('.')
    if (ip.size != 4 || ip[0] != "100" || ip[1].toIntOrNull() !in 64..127) return value
    if (ip.any { it.toIntOrNull() !in 0..255 || it.toInt().toString() != it }) return value
    return "https://$value:8081"
}

fun newsEndpoint(base: String): HttpUrl? {
    val url = base.toHttpUrlOrNull() ?: return null
    if (!url.isHttps && url.host != "127.0.0.1" && url.host != "localhost") return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty() ||
        url.query != null || url.fragment != null) return null
    val path = url.encodedPath.trimEnd('/')
    val endpoint = if (path.endsWith("/news")) path else "$path/news"
    return url.newBuilder().encodedPath(endpoint).build()
}

fun apiRequest(base: String, start: Instant, end: Instant): String {
    val endpoint = newsEndpoint(base) ?: throw IOException("Invalid API address")
    return endpoint.newBuilder()
        .addQueryParameter("startDate", start.toString())
        .addQueryParameter("endDate", end.toString())
        .build().toString()
}

private fun <T> parseRows(data: String, parse: (JSONObject) -> T?): List<T> {
    val rows = try {
        JSONArray(data)
    } catch (e: JSONException) {
        throw IOException("Expected a JSON array of stories", e)
    }
    return (0 until rows.length()).mapNotNull { index ->
        try {
            parse(rows.optJSONObject(index) ?: return@mapNotNull null)
        } catch (_: DateTimeParseException) {
            null
        }
    }
}

private fun JSONObject.field(key: String) = (opt(key) as? String)?.trim().orEmpty()

private fun makeStory(id: String, date: LocalDate, title: String, excerpt: String): Story? {
    val url = "$HOME$id/$id.html"
    if (!isArticle(url) || title.isBlank()) return null
    return Story(Entry(url, date), title, excerpt)
}

fun parseTopNews(json: String): List<Story> = parseRows(json) { item ->
    val outline = Jsoup.parseBodyFragment(item.field("outline_with_ruby"))
    outline.select("rt, rp").remove()
    makeStory(item.field("news_id"), LocalDate.parse(item.field("news_prearranged_time").take(10)),
        item.field("title"), outline.text())
}.distinctBy { it.url }.sortedByDescending { it.entry.date }.take(12)

// nhk-easy-api returns the inner HTML of the article and a UTC timestamp.
fun parseArticles(json: String): List<Article> = parseRows(json) { item ->
    val published = Instant.parse(item.field("publishedAtUtc")).atZone(tokyo)
    val story = makeStory(item.field("newsId"), published.toLocalDate(), item.field("title"),
        item.field("outline")) ?: return@parseRows null
    val body = cleanParagraphs(Jsoup.parseBodyFragment(item.field("body")).body())
        ?: item.field("bodyWithoutHtml").takeIf { it.isNotBlank() }?.lines()
            ?.joinToString("") { "<p>${Entities.escape(it)}</p>" }
        ?: return@parseRows null
    Article(story, body)
}.distinctBy { it.story.url }.sortedByDescending { it.story.entry.date }
