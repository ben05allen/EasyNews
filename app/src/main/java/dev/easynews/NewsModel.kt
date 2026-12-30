package dev.easynews

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate

fun encode(stories: List<Story>) = JSONArray(stories.map {
    JSONObject().put("url", it.url).put("date", it.date.toString())
        .put("title", it.title).put("excerpt", it.excerpt)
}).toString()

fun decode(data: String): List<Story> = runCatching {
    val array = JSONArray(data)
    (0 until array.length()).mapNotNull { i ->
        val item = array.getJSONObject(i)
        val url = articleKey(item.getString("url")) ?: return@mapNotNull null
        Story(url, LocalDate.parse(item.getString("date")), item.getString("title"), item.getString("excerpt"))
    }
}.getOrDefault(emptyList())

// Feed order includes the time of publication. Keep that order within each Tokyo date.
internal fun mergeHistory(feed: List<Story>, previous: List<Story>, today: LocalDate): List<Story> {
    val window = today.minusDays(89)..today
    return (feed + previous).distinctBy { it.url }
        .filter { it.date in window }
        .sortedByDescending { it.date }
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
    private val source = NewsSource()
    private var bodies by mutableStateOf(prefs.all.mapNotNull { (key, value) ->
        if (value is String && articleKey(key) != null) key to value else null
    }.toMap())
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

    init {
        // Drop obsolete connection settings and the old duplicate list of cached URLs.
        prefs.edit { remove("apiBase"); remove("opened") }
        val recent = mergeHistory(emptyList(), latest, LocalDate.now(tokyo))
        if (recent != latest) {
            latest = recent
            updateCache()
        }
        refresh()
    }

    fun changeTheme(mode: ThemeMode) {
        theme = mode
        prefs.edit { putString("theme", mode.name) }
    }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        message = null
        viewModelScope.launch {
            try {
                val articles = source.articles()
                latest = mergeHistory(articles.map { it.story }, latest, LocalDate.now(tokyo))
                updateCache(articles)
            } catch (_: IOException) {
                message = if (latest.isEmpty()) "Couldn’t load NHK Easier. Check your connection."
                    else "Couldn’t refresh. Showing downloaded articles."
            } finally {
                refreshing = false
            }
        }
    }

    fun bookmark(story: Story) {
        saved = if (isSaved(story)) saved.filterNot { it.url == story.url }
            else (saved + story).sortedByDescending { it.date }
        updateCache()
    }

    fun isSaved(story: Story) = saved.any { it.url == story.url }

    fun body(story: Story) = bodies[story.url]

    private fun updateCache(articles: List<Article> = emptyList()) {
        val retained = (latest + saved + listOfNotNull(selected)).map { it.url }.toSet()
        val incoming = articles.filter { it.story.url in retained }.associate { it.story.url to it.body }
        val removed = bodies.keys - retained
        bodies = (bodies - removed) + incoming
        prefs.edit {
            putString("latest", encode(latest))
            putString("saved", encode(saved))
            removed.forEach { remove(it) }
            incoming.forEach { (url, body) -> putString(url, body) }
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
