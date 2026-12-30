package dev.easynews

import android.app.Application
import android.webkit.CookieManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.LocalDate
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

fun encode(stories: List<Story>) = JSONArray(stories.map {
    JSONObject().put("url", it.url).put("date", it.entry.date.toString())
        .put("title", it.title).put("excerpt", it.excerpt)
}).toString()

fun decode(data: String): List<Story> = runCatching {
    val array = JSONArray(data)
    List(array.length()) { i ->
        val item = array.getJSONObject(i)
        val entry = Entry(item.getString("url"), LocalDate.parse(item.getString("date")))
        Story(entry, item.getString("title"), item.getString("excerpt"))
    }.filter { isArticle(it.url) }
}.getOrDefault(emptyList())

internal fun syncError(error: IOException): String = when (error) {
    is SSLPeerUnverifiedException -> "The server certificate doesn’t match the address. Check Settings → News source."
    is SSLHandshakeException -> "HTTPS verification failed. Check the server certificate and your app’s TLS settings."
    is UnknownHostException -> "Couldn’t find the server. Check the hostname in Settings → News source."
    is SocketTimeoutException, is ConnectException ->
        "Couldn’t reach the server. Check the address, port and Tailscale connection."
    else -> "Couldn’t sync. Check the server address and feed."
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark");

    fun isDark(systemDark: Boolean) = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

class NewsModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("reader", 0)
    private val source = NewsSource { url -> CookieManager.getInstance().getCookie(url) }
    private var refreshJob: Job? = null
    var apiBase by mutableStateOf(prefs.getString("apiBase", null).orEmpty())
        private set
    var latest by mutableStateOf(decode(prefs.getString("latest", null).orEmpty()))
        private set
    var saved by mutableStateOf(decode(prefs.getString("saved", null).orEmpty()))
        private set
    var refreshing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var selected by mutableStateOf<Story?>(null)
    var furigana by mutableStateOf(prefs.getBoolean("furigana", true))
        private set
    var keepScreenOn by mutableStateOf(prefs.getBoolean("keepScreenOn", false))
        private set
    var size by mutableStateOf(prefs.getInt("size", 21))
        private set
    var theme by mutableStateOf(
        ThemeMode.entries.find { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM
    )
        private set
    var opened by mutableStateOf(prefs.getStringSet("opened", emptySet()).orEmpty())
        private set

    init { refresh() }

    fun changeTheme(mode: ThemeMode) {
        theme = mode
        prefs.edit { putString("theme", mode.name) }
    }

    fun changeSource(base: String) {
        require(base.isEmpty() || newsEndpoint(base) != null)
        if (base == apiBase) return
        refreshJob?.cancel()
        refreshing = false
        apiBase = base
        latest = emptyList()
        prefs.edit {
            if (base.isEmpty()) remove("apiBase") else putString("apiBase", base)
            remove("latest")
        }
        refresh()
    }

    private suspend fun directFeed(): List<Story> {
        val top = source.topNews()
        if (top.isNotEmpty()) return top
        val entries = source.latest()
        val firstLoad = latest.isEmpty()
        val stories = source.headlines(entries, latest) { batch ->
            if (firstLoad) latest = batch
        }
        if (stories.size < entries.size) message = "Some headlines couldn’t load."
        return stories
    }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        message = null
        val base = apiBase
        refreshJob = viewModelScope.launch {
            try {
                val stories = if (base.isEmpty()) directFeed() else {
                    val articles = source.articles(base)
                    rememberArticles(articles)
                    articles.map { it.story }
                }
                if (stories.isEmpty()) throw IOException("No stories")
                latest = stories
                prefs.edit { putString("latest", encode(latest)) }
                trimCache()
            } catch (error: IOException) {
                message = when {
                    base.isNotEmpty() -> syncError(error)
                    latest.isEmpty() -> "Couldn’t load NHK news. Check your connection."
                    else -> "Showing cached headlines. Couldn’t reach NHK."
                }
            } finally {
                if (base == apiBase) refreshing = false
            }
        }
    }

    suspend fun download(story: Story): String? {
        val html = if (apiBase.isEmpty()) source.article(story.url)
            else source.archivedArticle(apiBase, story.entry)
        if (html != null) rememberArticles(listOf(Article(story, html)))
        return html
    }

    fun bookmark(story: Story) {
        saved = if (isSaved(story)) saved.filterNot { it.url == story.url }
            else (saved + story).sortedByDescending { it.entry.date }
        prefs.edit { putString("saved", encode(saved)) }
        trimCache()
    }

    fun isSaved(story: Story) = saved.any { it.url == story.url }

    fun body(story: Story) = prefs.getString(story.url, null)

    private fun rememberArticles(articles: List<Article>) {
        opened = opened + articles.map { it.story.url }
        prefs.edit {
            articles.forEach { putString(it.story.url, it.body) }
            putStringSet("opened", opened)
        }
    }

    private fun trimCache() {
        val retained = (latest + saved + listOfNotNull(selected)).map { it.url }.toSet()
        prefs.edit {
            (opened - retained).forEach { remove(it) }
            opened = opened.intersect(retained)
            putStringSet("opened", opened)
        }
    }

    fun configure(readings: Boolean = furigana, fontSize: Int = size, keepAwake: Boolean = keepScreenOn) {
        furigana = readings
        size = fontSize.coerceIn(16, 32)
        keepScreenOn = keepAwake
        prefs.edit {
            putBoolean("furigana", furigana)
            putInt("size", size)
            putBoolean("keepScreenOn", keepScreenOn)
        }
    }
}
