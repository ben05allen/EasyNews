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

class NewsModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("reader", 0)
    private val source = NewsSource()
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
    var size by mutableStateOf(prefs.getInt("size", 21))
        private set
    var opened by mutableStateOf(prefs.getStringSet("opened", emptySet()).orEmpty())
        private set

    init { refresh() }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        message = null
        viewModelScope.launch {
            try {
                val entries = source.latest()
                val firstLoad = latest.isEmpty()
                val stories = source.headlines(entries, latest) { batch ->
                    if (firstLoad) latest = batch
                }
                if (stories.isEmpty()) throw IOException("No stories")
                latest = stories
                prefs.edit { putString("latest", encode(latest)) }
                trimCache()
                if (stories.size < entries.size) message = "Some headlines couldn’t load."
            } catch (_: IOException) {
                message = if (latest.isEmpty()) "Couldn’t load NHK news. Check your connection."
                    else "Showing cached headlines. Couldn’t reach NHK."
            } finally {
                refreshing = false
            }
        }
    }

    fun bookmark(story: Story) {
        saved = if (isSaved(story)) saved.filterNot { it.url == story.url }
            else (saved + story).sortedByDescending { it.entry.date }
        prefs.edit { putString("saved", encode(saved)) }
        trimCache()
    }

    fun isSaved(story: Story) = saved.any { it.url == story.url }

    fun body(story: Story) = prefs.getString(story.url, null)

    fun rememberBody(story: Story, body: String) {
        opened = opened + story.url
        prefs.edit {
            putString(story.url, body)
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

    fun configure(readings: Boolean = furigana, fontSize: Int = size) {
        furigana = readings
        size = fontSize.coerceIn(16, 32)
        prefs.edit {
            putBoolean("furigana", furigana)
            putInt("size", size)
        }
    }
}
