package dev.easynews

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

class FeedTest {
    private val now = Instant.parse("2026-04-02T12:34:00.123Z")
    private val api = "https://reader.example/easy"
    private val id = "20260401de123"
    private val url = "$HOME$id/$id.html"
    private val row = """
        {"newsId":"$id","title":"春の山","outline":"山の話です。",
         "publishedAtUtc":"2026-03-31T16:00:00Z",
         "body":"<p onclick='bad()'><ruby>春<rt>はる</rt></ruby>です。</p><p>花が咲きました。</p>"}
    """.trimIndent()

    private fun stub(respond: (Request) -> String) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            Response.Builder().request(request).code(200).message("OK").protocol(Protocol.HTTP_1_1)
                .body(respond(request).toResponseBody()).build()
        }.build()

    @Test fun requestsCompleteStoriesInOneCallWithoutSharingNhkCookies() = runBlocking {
        var calls = 0
        val client = stub { request ->
            calls++
            assertEquals("reader.example", request.url.host)
            assertEquals("/easy/news", request.url.encodedPath)
            assertEquals("2026-03-19T12:34:00.123Z", request.url.queryParameter("startDate"))
            assertEquals(now.toString(), request.url.queryParameter("endDate"))
            assertNull(request.header("Cookie"))
            "[$row]"
        }
        val source = NewsSource(client) { error("The API must not access NHK cookies") }
        val article = source.articles(api, now).single()
        assertEquals(1, calls)
        assertEquals(url, article.story.url)
        assertEquals(LocalDate.of(2026, 4, 1), article.story.entry.date)
        assertTrue(article.body.contains("<rt>はる</rt>"))
        assertTrue(article.body.contains("花が咲きました。"))
        assertFalse(article.body.contains("onclick"))
    }

    @Test fun downloadsFromLocalApiAndFindsSavedStoryByTokyoDate() = runBlocking {
        MockWebServer().use { server ->
            repeat(2) { server.enqueue(MockResponse().setBody("[$row]")) }
            val address = server.url("/").toString()
            val source = NewsSource()
            val article = source.articles(address, now).single()
            assertEquals(article.body, source.archivedArticle(address, article.story.entry))
            assertEquals("/news", server.takeRequest().requestUrl!!.encodedPath)
            val archive = server.takeRequest().requestUrl!!
            assertEquals("2026-03-31T15:00:00Z", archive.queryParameter("startDate"))
            assertEquals("2026-04-01T15:00:00Z", archive.queryParameter("endDate"))
        }
    }

    @Test fun distinguishesCertificateFailuresFromNetworkErrors() {
        assertTrue(syncError(javax.net.ssl.SSLHandshakeException("failed")).contains("certificate"))
        assertTrue(syncError(javax.net.ssl.SSLPeerUnverifiedException("failed")).contains("address"))
        assertTrue(syncError(java.net.ConnectException()).contains("Tailscale"))
    }

    @Test fun manualAddressDefaultsToDirectAndAcceptsPrivateServerInput() {
        assertEquals("", serverAddress("  "))
        assertEquals(api, serverAddress(" $api "))
        for (second in listOf(64, 127)) {
            val host = "100.$second.0.1"
            assertEquals("https://$host:8081", serverAddress(" $host "))
        }
        for (invalid in listOf("100.63.0.1", "100.128.0.1", "100.64.0.256", "100.64.0.x")) {
            assertNull(newsEndpoint(serverAddress(invalid)))
        }
    }

    @Test fun normalizesAndValidatesApiAddress() {
        assertEquals(newsEndpoint(api), newsEndpoint("$api/news/"))
        assertEquals("https://reader.example/news", newsEndpoint("https://reader.example")?.toString())
        listOf("http://reader.example", "https://user:pass@reader.example", "$api?param=1",
            "$api#fragment", "invalid").forEach { assertNull(newsEndpoint(it)) }
    }

    @Test fun rejectsEmptyAndInvalidRowsAndEscapesPlainText() {
        val plain = """{"newsId":"ne12","title":"山","publishedAtUtc":"2026-04-01T10:00:00Z","bodyWithoutHtml":"<b>山</b>"}"""
        val badId = row.replace(id, "../invalid")
        val outlineOnly = plain.replace("bodyWithoutHtml", "outline")
        val articles = parseArticles("[null,{},$badId,$outlineOnly,$plain,$row,$row]")
        assertEquals(2, articles.size)
        assertEquals("<p>&lt;b&gt;山&lt;/b&gt;</p>", articles.first().body)
    }

    @Test(expected = IOException::class)
    fun rejectsNonJsonResponse() {
        parseArticles("<html>Service unavailable</html>")
    }

    @Test fun directRequestsUseSessionAndReturnOnlyArticleText() = runBlocking {
        val client = stub { request ->
            assertEquals("session=sample", request.header("Cookie"))
            when (request.url.toString()) {
                HOME + "top-list.json" -> """
                    [{"news_id":"$id","title":"山の春","news_prearranged_time":"2026-04-01 10:00:00",
                      "outline_with_ruby":"<ruby>山<rt>やま</rt></ruby>です。"}]
                """
                url -> "<html><body><nav>Menu</nav><div id='js-article-body'><p>山です。</p></div></body></html>"
                else -> error("Unexpected request")
            }
        }
        val source = NewsSource(client) { "session=sample" }
        val item = source.topNews().single()
        assertEquals("山です。", item.excerpt)
        assertEquals("<p>山です。</p>", source.article(item.url))
    }

    @Test fun confirmationPageDoesNotBecomeAnArticle() = runBlocking {
        val source = NewsSource(stub { "<html><p>NHK ONE</p></html>" })
        assertTrue(source.topNews().isEmpty())
        assertNull(source.article(url))
    }
}
