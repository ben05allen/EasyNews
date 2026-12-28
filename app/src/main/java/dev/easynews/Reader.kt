package dev.easynews

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.*
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import org.json.JSONTokener
import org.jsoup.nodes.Entities

@Composable
fun Reader(model: NewsModel, story: Story) {
    val context = LocalContext.current
    var body by remember(story.url) { mutableStateOf(model.body(story)) }
    var original by rememberSaveable(story.url) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val reading = body != null && !original
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton({ model.selected = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            if (reading) {
                TextButton({ model.configure(fontSize = model.size - 2) }, enabled = model.size > 16) {
                    Text("A−")
                }
                TextButton({ model.configure(fontSize = model.size + 2) }, enabled = model.size < 32) {
                    Text("A+")
                }
            } else {
                IconButton({ attempt++ }) { Icon(Icons.Default.Refresh, "Reload article") }
                TextButton({ browse(context, story.url.toUri()) }) { Text("Browser") }
            }
            Spacer(Modifier.weight(1f))
            if (body != null) TextButton({ original = !original }) {
                Text(if (reading) "NHK" else "Reader")
            }
            Bookmark(model, story)
        }
        HorizontalDivider()
        if (reading) {
            ArticleText(story, body!!, model.size, model.furigana, Modifier.weight(1f))
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Furigana  ·  ふりがな", Modifier.weight(1f))
                Switch(model.furigana, { model.configure(readings = it) })
            }
        } else {
            key(attempt) {
                SourcePage(story, onRetry = { attempt++ }) {
                    model.rememberBody(story, it)
                    body = it
                }
            }
        }
    }
}

private fun browse(context: Context, uri: Uri) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No browser installed", Toast.LENGTH_SHORT).show()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SourcePage(story: Story, onRetry: () -> Unit, onBody: (String) -> Unit) {
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        if (failed) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Couldn’t open the NHK article.")
                TextButton(onRetry) { Text("Try again") }
            }
            return@Box
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.domStorageEnabled = true
                    // NHK ONE runs its own confirmation flow. No native JavaScript bridge.
                    settings.javaScriptEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (!request.isForMainFrame) return false
                            val uri = request.url
                            if (uri.scheme != "https") return true
                            val host = uri.host.orEmpty()
                            if (host == "web.nhk" || host.endsWith(".web.nhk") || host.endsWith(".nhk.or.jp")) {
                                return false
                            }
                            browse(context, uri)
                            return true
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) failed = true
                        }

                        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                            if (request.isForMainFrame && response.statusCode >= 500) failed = true
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            loading = false
                            if (url.substringBefore('?').substringBefore('#') != story.url || failed) return
                            view.evaluateJavascript("""
                                (function() {
                                  var body = document.querySelector('#js-article-body, .article-body');
                                  return body ? body.outerHTML : null;
                                })()
                            """.trimIndent()) { value ->
                                if (value == null || value == "null" || view.url != url) return@evaluateJavascript
                                val html = JSONTokener(value).nextValue() as? String ?: return@evaluateJavascript
                                readerBody(html)?.let(onBody)
                            }
                        }
                    }
                    loadUrl(story.url)
                }
            },
            onRelease = { it.destroy() }
        )
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

fun articleDocument(story: Story, body: String, readings: Boolean, dark: Boolean): String {
    val ink = if (dark) "#f9f4e9" else "#172e3c"
    val accent = if (dark) "#ff997e" else "#b74126"
    return """
        <!doctype html><html lang="ja"><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'">
        <style>
            body { margin: 24px 6% 48px; color: $ink; font: 20px/2 sans-serif; overflow-wrap: anywhere }
            header { font-size: 0.69em; color: $accent; font-weight: bold }
            h1 { font-size: 1.26em; line-height: 1.55; margin: .55em 0 1em }
            p { margin: 0 0 1em }
            rt { color: $accent; font-size: .52em; ${if (readings) "" else "display:none"} }
            rp { display:none }
        </style></head><body>
        <header>NHK やさしいことばニュース · ${story.entry.date}</header>
        <h1>${Entities.escape(story.title)}</h1>
        $body
        </body></html>
    """.trimIndent()
}

@Composable
private fun ArticleText(story: Story, body: String, size: Int, readings: Boolean, modifier: Modifier) {
    val dark = isSystemInDarkTheme()
    val surface = MaterialTheme.colorScheme.surface.toArgb()
    val html = remember(story, body, readings, dark) { articleDocument(story, body, readings, dark) }
    var position by rememberSaveable(story.url) { mutableIntStateOf(0) }
    var restoring by remember { mutableStateOf(false) }
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            WebView(context).apply {
                settings.blockNetworkLoads = true
                settings.allowContentAccess = false
                settings.allowFileAccess = false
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
            view.setBackgroundColor(surface)
            view.settings.textZoom = size * 5
            if (view.tag != html) {
                view.tag = html
                restoring = true
                view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
        onRelease = { it.destroy() }
    )
}
