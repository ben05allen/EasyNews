package dev.easynews

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri

private const val REPOSITORY = "https://github.com/ben05allen/EasyNews"

@Composable
fun SettingsScreen(model: NewsModel, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    BackHandler(onBack = onBack)

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(colors.surfaceVariant).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Settings", fontSize = 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SectionTitle("Reading")
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Text size", Modifier.weight(1f))
                TextSizeButtons(model, showSize = true)
            }
            FuriganaSwitch(model)
            PreferenceSwitch("Keep screen on", model.keepScreenOn, "Only while reading an article") {
                model.configure(keepAwake = it)
            }

            SectionTitle("Theme")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = model.theme == mode,
                        onClick = { model.changeTheme(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = colors.primary, activeContentColor = colors.onPrimary
                        ),
                        icon = {}
                    ) { Text(mode.label) }
                }
            }

            SectionTitle("About")
            Text("Easy News · Version ${BuildConfig.VERSION_NAME}", Modifier.padding(start = 20.dp, top = 8.dp))
            Text("News from NHK · RSS feed by NHK Easier",
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.padding(horizontal = 8.dp)) {
                TextButton({ browse(context, REPOSITORY.toUri()) }) { Text("GitHub ↗") }
                TextButton({ browse(context, "$REPOSITORY/blob/main/LICENSE".toUri()) }) { Text("MIT license ↗") }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold)
}

@Composable
fun TextSizeButtons(model: NewsModel, showSize: Boolean = false) {
    TextButton({ model.configure(fontSize = model.size - 2) }, enabled = model.size > 16) { Text("A−") }
    if (showSize) Text(model.size.toString(), fontWeight = FontWeight.Medium)
    TextButton({ model.configure(fontSize = model.size + 2) }, enabled = model.size < 32) { Text("A+") }
}

@Composable
fun FuriganaSwitch(model: NewsModel) {
    PreferenceSwitch("Furigana  ·  ふりがな", model.furigana) { model.configure(readings = it) }
}

@Composable
private fun PreferenceSwitch(label: String, checked: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
        .heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label)
            if (detail != null) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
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
