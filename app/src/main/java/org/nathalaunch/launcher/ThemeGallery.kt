package org.nathalaunch.launcher

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.util.Locale

@Composable
fun ThemeSettings() {
    val vm = model
    val host = activity
    var personal by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val saved = vm.setup.savedThemes
    val themes = if (personal) saved else builtInThemes
    val builtInState = rememberLazyGridState()
    val personalState = rememberLazyGridState()
    val dir = directory
    val favorites = remember(dir) { dir.favorites.ifEmpty { dir.visible }.take(5) }
    PrimaryTabRow(selectedTabIndex = if (personal) 1 else 0) {
        Tab(selected = !personal, onClick = { personal = false }, text = { Text("Built-in") })
        Tab(selected = personal, onClick = { personal = true }, text = { Text("My themes") })
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(126.dp),
        state = if (personal) personalState else builtInState,
        modifier = Modifier.fillMaxSize().semantics { contentDescription = "Theme gallery" },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 36.dp),
    ) {
        if (personal) item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Option(Icons.Outlined.Add, "Save current theme") { editing = "" }
                Option(Icons.Outlined.Tune, "Customize current look") { vm.open(Page.Look) }
                Option(Icons.Outlined.SaveAlt, "Export current theme") { host.files.export(true) }
                Option(Icons.Outlined.FolderOpen, "Load theme file") { host.files.choose("theme") }
                if (saved.isEmpty()) Hint("Save your current look here to come back to it later.")
                Spacer(Modifier.height(12.dp))
            }
        }
        items(themes.entries.toList(), key = { (name, _) -> "$personal/$name" }) { (name, look) ->
            val target = if (personal) look else vm.look.withPreset(look)
            ThemeCard(name, target, favorites, target == vm.look, personal,
                apply = { vm.appearance { target }; vm.home() },
                rename = { editing = name }, remove = { removing = name })
        }
    }

    editing?.let { previous ->
        val saving = previous.isEmpty()
        var name by rememberSaveable(previous) { mutableStateOf(previous) }
        val key = name.trim()
        val taken = saved.keys.any { it != previous && it.equals(key, ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (saving) "Save theme" else "Rename theme") },
            text = {
                Column {
                    OutlinedTextField(name, { if (it.length <= 60) name = it }, singleLine = true,
                        label = { Text("Theme name") }, isError = taken,
                        supportingText = { if (taken) Text("This name is already in use.") })
                }
            },
            confirmButton = {
                TextButton(enabled = key.isNotEmpty() && !taken && previous != key, onClick = {
                    if (saving) vm.saveTheme(key)
                    else vm.update { setup ->
                        val look = setup.savedThemes[previous] ?: return@update setup
                        setup.copy(savedThemes = (setup.savedThemes - previous) + (key to look))
                    }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }

    removing?.let { name ->
        AlertDialog(
            onDismissRequest = { removing = null }, title = { Text("Delete $name?") },
            text = { Text("Your current Home screen will stay as it is.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.update { it.copy(savedThemes = it.savedThemes - name) }
                    removing = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ThemeCard(
    name: String, look: Look, favorites: List<Entry>, active: Boolean, editable: Boolean,
    apply: () -> Unit, rename: () -> Unit, remove: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.padding(bottom = 10.dp).clip(shape)
        .semantics { contentDescription = name; selected = active }
        .clickable(onClickLabel = "Apply theme", role = Role.Button, onClick = apply)) {
        Box(Modifier.fillMaxWidth().aspectRatio(.715f).clip(shape)
            .then(if (active) Modifier.border(2.dp, accent, shape) else Modifier)) {
            ThemePreview(look, favorites)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 45.dp).padding(start = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f).padding(vertical = 8.dp),
                fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (active) Icon(Icons.Outlined.CheckCircle, null,
                Modifier.padding(end = 4.dp).size(20.dp), tint = accent)
            if (editable) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Manage $name") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; rename() })
                        DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; remove() })
                    }
                }
            }
        }
    }
}

/** A small, noninteractive Home. Reuse the user's icons, clock styling and real scene renderer. */
@Composable
private fun ThemePreview(look: Look, favorites: List<Entry>) {
    val context = LocalContext.current
    val version = model.artVersion
    val family = remember(look.font, look.fontId, version) { context.family(look) }
    val color = remember(look) { look.tint(context) }
    val foreground = look.foreground()
    val now = LocalDaily.current.now
    val hours24 = activity.hours24(look.format)
    val (clock, date) = remember(now / 60000, look.clock, hours24) {
        val time = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        val separator = if (look.clock == ClockStyle.Stacked) "\n" else ":"
        val format = (if (hours24) "HH" else "h") + separator + "mm"
        time.format(DateTimeFormatter.ofPattern(format)) to
            time.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEE MMM d")))
    }
    val base = if (look.background == Background.System && !look.lightText) Color(0xffe6edf0) else look.background.base()
    BoxWithConstraints(Modifier.fillMaxSize().background(base).clearAndSetSemantics {}) {
        val scale = Density(constraints.maxWidth / 360f, 1f)
        CompositionLocalProvider(LocalDensity provides scale, LocalFace provides family,
            LocalAccent provides color, LocalInk provides foreground) {
            Backdrop(look, version)
            Column(Modifier.fillMaxSize().padding(start = 39.dp, end = 34.dp, top = 48.dp)) {
                if (look.clock != ClockStyle.Hidden) {
                    Text(clock, fontSize = look.clockSize.sp, fontFamily = look.clock.family(family),
                        fontWeight = look.clock.weight(), color = foreground, letterSpacing = (-1).sp,
                        lineHeight = (if (look.clock == ClockStyle.Stacked) .93 else 1.15).em)
                }
                if (look.showDate) Text(date, fontSize = 17.sp, color = foreground, fontFamily = family,
                    fontWeight = FontWeight.Medium, maxLines = 1)
                Spacer(Modifier.height(24.dp))
                favorites.forEach { entry ->
                    Row(Modifier.height(look.rowHeight.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (look.icons != IconStyle.Hidden) {
                            AppIcon(entry, look.iconSize.dp, look = look)
                            Spacer(Modifier.width(16.dp))
                        }
                        if (look.labels) Text(entry.title, fontFamily = family, fontSize = look.fontSize.sp,
                            color = foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (look.quickButton) Icon(actionIcon(model.behavior.quickTap), null,
                Modifier.align(Alignment.BottomEnd).padding(end = 34.dp, bottom = 25.dp)
                    .size(47.dp).background(color, CircleShape).padding(11.dp),
                tint = if (look.lightText) Color(0xff102528) else Color.White)
        }
    }
}
