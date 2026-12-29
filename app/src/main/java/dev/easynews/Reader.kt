package dev.easynews

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.*
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import java.io.IOException
import org.jsoup.nodes.Entities

@Composable
fun Reader(model: NewsModel, story: Story) {
    val context = LocalContext.current
    var body by remember(story.url) { mutableStateOf(model.body(story)) }
    var setup by rememberSaveable(story.url) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(body == null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(story.url, attempt, setup) {
        if (setup || body != null) return@LaunchedEffect
        loading = true
        error = null
        try {
            body = model.download(story)
            if (body == null && model.apiBase.isNotEmpty()) error = "This article is missing from the API."
        } catch (_: IOException) {
            error = "Couldn’t download this article. Check your connection."
        } finally {
            loading = false
        }
    }
    BackHandler(enabled = setup) { setup = false }
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (setup) setup = false else model.selected = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            if (body != null) {
                TextButton({ model.configure(fontSize = model.size - 2) }, enabled = model.size > 16) {
                    Text("A−")
                }
                TextButton({ model.configure(fontSize = model.size + 2) }, enabled = model.size < 32) {
                    Text("A+")
                }
            }
            Spacer(Modifier.weight(1f))
            if (setup) {
                TextButton({ setup = false; attempt++ }) { Text("Continue to article") }
            } else {
                TextButton({ browse(context, story.url.toUri()) }) { Text("NHK ↗") }
            }
            Bookmark(model, story)
        }
        HorizontalDivider()
        if (body != null) {
            ArticleText(story, body!!, model.size, model.furigana, model.keepScreenOn, Modifier.weight(1f))
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                ReaderSwitch("Furigana", model.furigana, Modifier.weight(1f)) { model.configure(readings = it) }
                ReaderSwitch("Keep screen on", model.keepScreenOn, Modifier.weight(1.3f)) {
                    model.configure(keepAwake = it)
                }
            }
        } else if (setup) {
            NhkSetup()
        } else {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(story.entry.date.toString(), color = MaterialTheme.colorScheme.primary)
                Text(story.title, style = MaterialTheme.typography.headlineSmall)
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    Text(error ?: "NHK hasn’t provided the full text. Review NHK ONE in the app, then tap Continue to article.")
                    if (model.apiBase.isEmpty()) {
                        Button({ setup = true }) { Text("Open NHK ONE") }
                    }
                    TextButton({ attempt++ }) { Text("Try again") }
                }
            }
        }
    }
}

@Composable
private fun ReaderSwitch(label: String, checked: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    Row(modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange)
        .heightIn(min = 48.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 4.dp), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onCheckedChange = null)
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
private fun NhkSetup() {
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        if (failed) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Couldn’t open NHK ONE.")
                TextButton({ loading = true; failed = false }) { Text("Try again") }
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
                        }
                    }
                    loadUrl(HOME)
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
        <header>NHK やさしいことばニュース · ${story.entry.date}</header>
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
    story: Story, body: String, size: Int, readings: Boolean, keepScreenOn: Boolean, modifier: Modifier
) {
    val dark = isSystemInDarkTheme()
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
