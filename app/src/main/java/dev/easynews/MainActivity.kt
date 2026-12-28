package dev.easynews

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.format.DateTimeFormatter
import java.util.Locale

val paper = lightColorScheme(
    surface = Color(0xFFFCFAF5), onSurface = Color(0xFF172E3C),
    primary = Color(0xFFB74126), onSurfaceVariant = Color(0xFF516773),
    outlineVariant = Color(0xFFE1DED6), surfaceVariant = Color(0xFFF8ECE0)
)
val night = darkColorScheme(
    surface = Color(0xFF13232C), onSurface = Color(0xFFF9F4E9),
    primary = Color(0xFFFF997E), onSurfaceVariant = Color(0xFFB1C5CC),
    outlineVariant = Color(0xFF364650), surfaceVariant = Color(0xFF273944)
)
val dateLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) night else paper) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 700.dp).fillMaxSize()) { EasyNews() }
                    }
                }
            }
        }
    }
}

@Composable
fun EasyNews(model: NewsModel = viewModel()) {
    var showSaved by rememberSaveable { mutableStateOf(false) }
    val recentList = rememberLazyListState()
    val savedList = rememberLazyListState()
    val reading = model.selected
    if (reading != null) {
        BackHandler { model.selected = null }
        Reader(model, reading)
        return
    }

    var settings by rememberSaveable { mutableStateOf(false) }
    if (settings) SourceDialog(model.apiBase, { settings = false }) { base ->
        settings = false
        showSaved = false
        model.changeSource(base)
    }
    BackHandler(enabled = showSaved) { showSaved = false }
    val colors = MaterialTheme.colorScheme
    val stories = if (showSaved) model.saved else model.latest
    Column {
        Box(Modifier.fillMaxWidth().background(colors.surfaceVariant)) {
            Landscape(Modifier.align(Alignment.BottomEnd).width(168.dp).height(94.dp))
            Column(Modifier.padding(start = 20.dp, top = 20.dp, bottom = 22.dp)) {
                Text("Easy News", fontSize = 32.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif, letterSpacing = (-1).sp)
                Text("NHK やさしいことばニュース", fontSize = 11.sp,
                    fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant)
            }
        }
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Latest", "Saved").forEachIndexed { index, label ->
                val active = showSaved == (index == 1)
                Box(Modifier.selectable(active, role = Role.Tab, onClick = { showSaved = index == 1 })
                    .heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
                    Text(label, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp),
                        color = if (active) colors.primary else colors.onSurfaceVariant)
                    if (active) Spacer(Modifier.align(Alignment.BottomCenter).height(3.dp)
                        .width(50.dp).background(colors.primary))
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton({ settings = true }) {
                Text("Source")
            }
            IconButton({ model.refresh() }, enabled = !model.refreshing) {
                if (model.refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, "Refresh headlines")
            }
        }
        HorizontalDivider()
        if (!showSaved) model.message?.let {
            Row(Modifier.fillMaxWidth().background(colors.surfaceVariant).padding(start = 18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(it, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton({ model.refresh() }) { Text("Retry") }
            }
        }
        if (stories.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when {
                        showSaved -> "No saved articles yet"
                        model.refreshing -> "Loading headlines…"
                        else -> "No headlines available"
                    }, fontFamily = FontFamily.Serif, fontSize = 22.sp)
                    if (showSaved) Text("Tap a bookmark to save an article here.",
                        Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant, fontSize = 14.sp)
                }
            }
        }
        LazyColumn(state = if (showSaved) savedList else recentList,
            contentPadding = PaddingValues(bottom = 24.dp)) {
            stories.groupBy { it.entry.date }.forEach { (date, group) ->
                item(key = date.toString()) {
                    Text(date.format(dateLabel).uppercase(Locale.ENGLISH),
                        Modifier.padding(start = 20.dp, top = 24.dp, bottom = 4.dp),
                        fontWeight = FontWeight.Bold, fontSize = 12.sp,
                        letterSpacing = 1.4.sp, color = colors.primary)
                }
                items(group, key = { it.url }) { story ->
                    val lead = story == stories.first()
                    Row(Modifier.fillMaxWidth().clickable { model.selected = story }
                        .padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 8.dp)) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            Text(story.title, style = LocalTextStyle.current.copy(localeList = LocaleList("ja")),
                                fontSize = if (lead) 21.sp else 18.sp,
                                lineHeight = if (lead) 32.sp else 28.sp,
                                fontWeight = FontWeight.Bold)
                            if (lead && story.excerpt.isNotBlank()) {
                                Text(story.excerpt, Modifier.padding(top = 8.dp),
                                    color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(localeList = LocaleList("ja")),
                                    fontSize = 14.sp, lineHeight = 23.sp)
                            }
                            if (story.url in model.opened) Text("Available offline",
                                Modifier.padding(top = 6.dp), fontSize = 12.sp, color = colors.onSurfaceVariant)
                        }
                        Bookmark(model, story)
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp))
                }
            }
        }
    }
}

@Composable
fun Bookmark(model: NewsModel, story: Story) {
    val saved = model.isSaved(story)
    val color = with(MaterialTheme.colorScheme) { if (saved) primary else onSurfaceVariant }
    IconButton({ model.bookmark(story) }, Modifier.semantics {
        contentDescription = if (saved) "Remove bookmark" else "Save article"
    }) {
        Canvas(Modifier.size(15.dp, 20.dp)) {
            val outline = Path().apply {
                moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height)
                lineTo(center.x, size.height * .76f); lineTo(0f, size.height); close()
            }
            drawPath(outline, color, style = if (saved) Fill else Stroke(1.6.dp.toPx()))
        }
    }
}

// A small woodblock-style landscape for the masthead.
@Composable
private fun Landscape(modifier: Modifier) {
    Canvas(modifier) {
        withTransform({ scale(size.width / 168, size.height / 94, Offset.Zero) }) {
            fun shape(color: Long, block: Path.() -> Unit) {
                drawPath(Path().apply(block), Color(color))
            }
            drawCircle(Color(0xFFEF704E), 23f, Offset(117f, 38f))
            drawLine(Color(0xFFFFEDDC), Offset(125f, 39f), Offset(155f, 39f), 2f)
            drawLine(Color(0xFFFFEDDC), Offset(134f, 44f), Offset(149f, 44f), 1f)
            shape(0xFF668D9D) {
                moveTo(0f, 94f); quadraticTo(49f, 71f, 77f, 35f); lineTo(93f, 35f)
                quadraticTo(124f, 73f, 168f, 84f); lineTo(168f, 94f)
            }
            shape(0xFF3C6072) {
                moveTo(52f, 94f); lineTo(90f, 39f); lineTo(93f, 35f)
                quadraticTo(124f, 73f, 168f, 84f); lineTo(168f, 94f)
            }
            shape(0xFFFFFBF1) {
                moveTo(58f, 56f); lineTo(77f, 35f); lineTo(93f, 35f); lineTo(116f, 59f)
                lineTo(97f, 49f); lineTo(99f, 56f); lineTo(88f, 46f); lineTo(76f, 62f)
                lineTo(79f, 48f); lineTo(68f, 56f); lineTo(70f, 50f)
            }
            shape(0xFF274654) {
                moveTo(16f, 94f); quadraticTo(55f, 72f, 88f, 82f)
                cubicTo(126f, 97f, 131f, 51f, 168f, 62f); lineTo(168f, 94f)
            }
            shape(0xFF172E3C) {
                moveTo(54f, 94f); quadraticTo(101f, 82f, 126f, 86f)
                quadraticTo(146f, 81f, 168f, 74f); lineTo(168f, 94f)
            }
        }
    }
}

@Composable
private fun SourceDialog(current: String, dismiss: () -> Unit, apply: (String) -> Unit) {
    var address by rememberSaveable { mutableStateOf(current) }
    val base = serverAddress(address)
    val valid = base.isEmpty() || newsEndpoint(base) != null
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("News source") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Enter a Tailscale IPv4 address or an HTTPS server URL. Leave it blank to use NHK directly.")
                OutlinedTextField(
                    value = address, onValueChange = { address = it }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    label = { Text("Server address") },
                    placeholder = { Text("https://news.example.com:8081") },
                    isError = !valid,
                    supportingText = {
                        when {
                            !valid -> Text("Enter a Tailscale IPv4 address or a valid HTTPS URL.")
                            base != address.trim() -> Text("Will use $base")
                            else -> Text("Saved on this device only.")
                        }
                    }
                )
                if (address.isNotEmpty()) TextButton({ address = "" }) { Text("Use NHK directly") }
            }
        },
        confirmButton = { TextButton({ apply(base) }, enabled = valid) { Text("Save") } },
        dismissButton = { TextButton(dismiss) { Text("Cancel") } }
    )
}
