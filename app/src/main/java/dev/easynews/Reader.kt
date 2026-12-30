package dev.easynews

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.jsoup.nodes.Entities

@Composable
fun Reader(model: NewsModel, story: Story, dark: Boolean) {
    val body = model.body(story)
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton({ model.selected = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            if (body != null) TextSizeButtons(model)
            Spacer(Modifier.weight(1f))
            Bookmark(model, story)
        }
        HorizontalDivider()
        if (body != null) {
            ArticleText(story, body, model.size, model.furigana, model.keepScreenOn, dark, Modifier.weight(1f))
            HorizontalDivider()
            FuriganaSwitch(model)
        } else {
            // Older versions could bookmark just a headline.
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(story.date.toString(), color = MaterialTheme.colorScheme.primary)
                Text(story.title, style = MaterialTheme.typography.headlineSmall)
                if (story.excerpt.isNotBlank()) Text(story.excerpt)
                if (model.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                else {
                    Text(if (model.message != null) "Couldn’t refresh the feed. Only the headline is saved."
                        else "The full article isn’t in the current feed.")
                    TextButton({ model.refresh() }) { Text("Refresh feed") }
                }
            }
        }
    }
}

fun articleDocument(story: Story, body: String, readings: Boolean, dark: Boolean): String {
    val ink = if (dark) "#f9f4e9" else "#172e3c"
    val accent = if (dark) "#ff997e" else "#b74126"
    return """
        <!doctype html><html lang="ja" class="${if (readings) "" else "hide-readings"}"><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'">
        <style>
            body { margin: 24px 6% 48px; color: $ink; font: 20px/2 sans-serif; overflow-wrap: anywhere }
            header { font-size: 0.69em; color: $accent; font-weight: bold }
            h1 { font-size: 1.26em; line-height: 1.55; margin: .55em 0 1em }
            p { margin: 0 0 1em }
            rt { color: $accent; font-size: .52em }
            .hide-readings rt { visibility: hidden }
            rp { display:none }
        </style></head><body>
        <header>NHK やさしいことばニュース · ${story.date}</header>
        <h1>${Entities.escape(story.title)}</h1>
        $body
        </body></html>
    """.trimIndent()
}

internal fun furiganaScript(readings: Boolean) =
    "document.documentElement.classList.toggle('hide-readings', ${!readings})"

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ArticleText(
    story: Story, body: String, size: Int, readings: Boolean, keepScreenOn: Boolean,
    dark: Boolean, modifier: Modifier
) {
    val surface = MaterialTheme.colorScheme.surface.toArgb()
    // Seed the initial visibility once. Later toggles keep the document and line breaks intact.
    val html = remember(story, body, dark) { articleDocument(story, body, readings, dark) }
    var position by rememberSaveable(story.url) { mutableIntStateOf(0) }
    var restoring by remember { mutableStateOf(false) }
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            WebView(context).apply {
                settings.blockNetworkLoads = true
                settings.allowContentAccess = false
                settings.allowFileAccess = false
                // Only the app sets the CSS class. The document's CSP blocks article scripts.
                settings.javaScriptEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        view.scrollTo(0, position)
                        restoring = false
                    }
                }
                setOnScrollChangeListener { _, _, y, _, _ -> if (!restoring) position = y }
            }
        },
        update = { view ->
            view.keepScreenOn = keepScreenOn
            view.setBackgroundColor(surface)
            if (view.settings.textZoom != size * 5) view.settings.textZoom = size * 5
            if (view.tag != html) {
                view.tag = html
                restoring = true
                view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            } else if (!restoring) {
                view.evaluateJavascript(furiganaScript(readings), null)
            }
        },
        onRelease = { it.destroy() }
    )
}
