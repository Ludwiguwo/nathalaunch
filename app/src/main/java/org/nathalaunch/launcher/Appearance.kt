package org.nathalaunch.launcher

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val looks = linkedMapOf(
    "Still water" to Look(),
    "Afterglow" to Look(background = Background.Dusk, icons = IconStyle.Symbols, font = FontStyle.Rounded),
    "Evergreen" to Look(background = Background.Pine, clock = ClockStyle.Classic, icons = IconStyle.Themed, font = FontStyle.Serif),
    "Midnight" to Look(background = Background.Ink, clock = ClockStyle.Digital, icons = IconStyle.Dots,
        font = FontStyle.Mono, rowHeight = 53),
    "Sandstone" to Look(background = Background.Paper, lightText = false, clock = ClockStyle.Bold, icons = IconStyle.Letters),
)

@Composable
private fun Swatch(title: String, look: Look, checked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (look.lightText) Color.White else Color(0xff31241b)
    val color = if (look.accent == 0) look.background.tint() else Color(look.accent)
    Column(modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(.79f).clip(RoundedCornerShape(20.dp))
            .border(if (checked) 3.dp else 0.dp, if (checked) accent else Color.Transparent, RoundedCornerShape(20.dp))) {
            val art by produceState<android.graphics.Bitmap?>(null, look.background) {
                value = withContext(Dispatchers.Default) {
                    if (look.background == Background.Ink) null else Scenery(look.background, 420, 625).draw()
                }
            }
            Box(Modifier.fillMaxSize().background(look.background.base()))
            art?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Column(Modifier.padding(start = 20.dp, top = 26.dp)) {
                Text("09:41", fontSize = 25.sp, color = ink, fontWeight = if (look.clock == ClockStyle.Bold) FontWeight.Bold else FontWeight.Light)
                Spacer(Modifier.height(8.dp))
                repeat(4) { i ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(23.dp)) {
                        Box(Modifier.size(if (look.icons == IconStyle.Dots) 5.dp else 12.dp).background(color, CircleShape))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.width((29 + i * 7).dp).height(3.dp).background(ink.copy(.82f), CircleShape))
                    }
                }
            }
            if (checked) Icon(Icons.Outlined.Check, "Selected",
                Modifier.align(Alignment.TopEnd).padding(10.dp).size(28.dp).background(accent, CircleShape).padding(4.dp),
                tint = MaterialTheme.colorScheme.onPrimary)
        }
        Text(title, Modifier.padding(start = 6.dp, top = 9.dp, bottom = 16.dp), fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ThemeSettings() {
    val vm = model
    val host = activity
    Hint("Choose a theme to change the wallpaper, icons, clock and typography together. Favorites stay in place.")
    looks.entries.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            pair.forEach { (name, look) ->
                Swatch(name, look, vm.look.background == look.background, Modifier.weight(1f)) {
                    vm.appearance { look }
                    vm.home()
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Option(Icons.Outlined.Tune, "Customize current look") { vm.open(Page.Look) }
    Option(Icons.Outlined.SaveAlt, "Export theme") { host.files.export(true) }
    Option(Icons.Outlined.FolderOpen, "Load theme file") { host.files.choose("theme") }
}

@Composable
fun AppearanceSettings() {
    val vm = model
    val look = vm.look
    Option(Icons.Outlined.Wallpaper, "Wallpaper", look.background.name) { vm.open(Page.Wallpaper) }
    Option(Icons.Outlined.Apps, "App icons", if (look.pack.isBlank()) look.icons.displayName() else "Installed icon pack") { vm.open(Page.Icons) }
    Option(Icons.Outlined.TextFields, "Font", look.font.name) { vm.open(Page.Font) }
    Option(Icons.Outlined.Schedule, "Clock and widgets") { vm.open(Page.Clock) }
    Caption("Colors")
    Option(Icons.Outlined.Brightness6, "Light text", "Turn off for darker text on light backgrounds.", look.lightText) {
        vm.appearance { it.copy(lightText = !it.lightText) }
    }
    val palette = linkedMapOf("Automatic" to Color.Transparent, "Mint" to Color(0xff8fe9ce),
        "Blue" to Color(0xff84c6ff), "Coral" to Color(0xffffa487), "Gold" to Color(0xffffd675),
        "Lilac" to Color(0xffc2aaff), "Rose" to Color(0xffff9bbd), "Neutral" to Color(0xffececec))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        palette.forEach { (name, color) ->
            Box(Modifier.size(42.dp).clip(CircleShape).background(if (name == "Automatic") MaterialTheme.colorScheme.surfaceVariant else color)
                .clickable { vm.appearance { it.copy(accent = if (name == "Automatic") 0 else color.toArgb()) } }
                .semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                if (name == "Automatic") Icon(Icons.Outlined.AutoAwesome, null, tint = accent)
                else if (look.accent == color.toArgb()) Icon(Icons.Outlined.Check, null, tint = Color.Black)
            }
        }
    }
    Caption("Layout")
    RangeSetting("Row spacing", look.rowHeight, 48..86, " dp") { n -> vm.appearance { it.copy(rowHeight = n) } }
    RangeSetting("Top space", look.topSpace, 0..70, "%") { n -> vm.appearance { it.copy(topSpace = n) } }
    Option(Icons.AutoMirrored.Outlined.ShortText, "Favorite labels", checked = look.labels) {
        if (look.icons == IconStyle.Hidden) vm.appearance { it.copy(labels = false, icons = IconStyle.Original) }
        else vm.appearance { it.copy(labels = !it.labels) }
    }
    Option(Icons.Outlined.SignalCellularAlt, "Show status bar", checked = look.statusBar) {
        vm.appearance { it.copy(statusBar = !it.statusBar) }
    }
    Caption("Alphabet")
    LetterSide.entries.forEach { side ->
        Option(Icons.Outlined.SortByAlpha, side.name, selected = look.alphabet == side) {
            vm.appearance { it.copy(alphabet = side) }
        }
    }
    Hint("Both edges work even when the letters are hidden.")
}

@Composable
fun ClockSettings() {
    val host = activity
    val vm = model
    val look = vm.look
    val b = vm.behavior
    val enabled = b.events && host.can(Manifest.permission.READ_CALENDAR)
    Option(Icons.Outlined.Widgets, "Widget stack", vm.setup.popup(HOME).widgets.size.toString() + " of 4 widgets") {
        vm.open(Page.WidgetList, HOME)
    }
    Option(Icons.Outlined.Add, "Add a widget") { vm.open(Page.WidgetPicker, HOME) }
    RangeSetting("Move clock and favorites", look.topSpace, 0..70, "%") { n -> vm.appearance { it.copy(topSpace = n) } }
    Caption("Clock")
    if (vm.setup.popup(CLOCK_WIDGET).widgets.isEmpty()) {
        Option(Icons.Outlined.Widgets, "Replace clock with widget") { vm.open(Page.WidgetPicker, CLOCK_WIDGET) }
    } else {
        Option(Icons.Outlined.Widgets, "Edit clock widget", "Adjust height or restore the built-in clock.") {
            vm.open(Page.WidgetList, CLOCK_WIDGET)
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ClockStyle.entries.forEach { style ->
            FilterChip(look.clock == style, onClick = { vm.appearance { it.copy(clock = style) } }, label = { Text(style.name) })
        }
    }
    RangeSetting("Size", look.clockSize, 32..90, " sp") { n -> vm.appearance { it.copy(clockSize = n) } }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("System", "12 hour", "24 hour").forEach { style ->
            FilterChip(look.format == style, onClick = { vm.appearance { it.copy(format = style) } }, label = { Text(style) })
        }
    }
    Option(Icons.Outlined.Alarm, "Tap clock", actionTitle(b.clockTap)) { vm.open(Page.ChooseAction, "clock") }
    Option(Icons.Outlined.BatteryFull, "Battery percentage", checked = look.battery) { vm.appearance { it.copy(battery = !it.battery) } }
    Caption("Date and agenda")
    Option(Icons.Outlined.Today, "Show date", checked = look.showDate) { vm.appearance { it.copy(showDate = !it.showDate) } }
    Option(Icons.AutoMirrored.Outlined.EventNote, "Tap date", actionTitle(b.dateTap)) { vm.open(Page.ChooseAction, "date") }
    Option(Icons.Outlined.CalendarToday, "Upcoming events", "Read visible calendars from this device.", enabled) {
        if (enabled) vm.options { it.copy(events = false) } else host.request(Manifest.permission.READ_CALENDAR)
    }
    if (enabled) Option(Icons.Outlined.FilterList, "Filter calendar events") { vm.open(Page.Calendars) }
    Option(Icons.Outlined.WbSunny, "Weather", b.weather?.name ?: "Off") { vm.open(Page.Weather) }
    Option(Icons.Outlined.MusicNote, "Media player and suggestions") { vm.open(Page.Features) }
}

@Composable
fun WallpaperSettings() {
    val vm = model
    val host = activity
    val look = vm.look
    Option(Icons.Outlined.PhoneAndroid, "System wallpaper", "Includes live wallpapers.", selected = look.background == Background.System) {
        vm.appearance { it.copy(background = Background.System) }
    }
    Option(Icons.Outlined.Photo, "Choose photo", "Stored inside Nathalaunch.", selected = look.background == Background.Photo) {
        host.files.choose("wallpaper")
    }
    Option(Icons.Outlined.Wallpaper, "Android wallpaper picker") { host.startSafe(Intent(Intent.ACTION_SET_WALLPAPER)) }
    Caption("Built in")
    looks.forEach { (title, preset) ->
        Option(Icons.Outlined.Landscape, title, selected = look.background == preset.background) {
            vm.appearance { it.copy(background = preset.background, lightText = preset.lightText) }
        }
    }
    Caption("Readability")
    RangeSetting("Contrast overlay", look.dim, 0..85, "%") { n -> vm.appearance { it.copy(dim = n) } }
    if (Build.VERSION.SDK_INT >= 31 && look.background != Background.System) {
        RangeSetting("Blur", look.blur, 0..40, " dp") { n -> vm.appearance { it.copy(blur = n) } }
    }
}

@Composable
fun FontSettings() {
    val vm = model
    val host = activity
    val look = vm.look
    Text("12:45   Your favorites", fontFamily = face, fontSize = look.fontSize.sp,
        color = accent, modifier = Modifier.padding(14.dp))
    RangeSetting("App names", look.fontSize, 13..26, " sp") { n -> vm.appearance { it.copy(fontSize = n) } }
    FontStyle.entries.filter { it != FontStyle.Custom || host.fontFile().exists() }.forEach { style ->
        Option(Icons.Outlined.TextFields, style.name, selected = look.font == style) { vm.appearance { it.copy(font = style) } }
    }
    Option(Icons.Outlined.Add, "Import a font", "Choose a TTF or OTF file.") { host.files.choose("font") }
}

@Composable
fun IconSettings() {
    val host = activity
    val vm = model
    val look = vm.look
    val packs by produceState(emptyList<Pack>(), vm.resumeTick) {
        value = withContext(Dispatchers.IO) { installedPacks(host) }
    }
    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        directory.apps.take(4).forEach { AppIcon(it, look.iconSize.dp, true) }
    }
    RangeSetting("Icon size", look.iconSize, 24..60, " dp") { n -> vm.appearance { it.copy(iconSize = n) } }
    Caption("Built in")
    IconStyle.entries.forEach { style ->
        Option(Icons.Outlined.Apps, style.displayName(), selected = look.pack.isEmpty() && look.icons == style) {
            vm.appearance { it.copy(icons = style, pack = "") }
        }
    }
    Caption("Installed icon packs")
    if (packs.isEmpty()) Hint("Install an Android icon pack with appfilter support to see it here.")
    packs.forEach { pack ->
        Option(Icons.Outlined.Palette, pack.name, selected = look.pack == pack.pkg) {
            vm.appearance { it.copy(icons = IconStyle.Original, pack = pack.pkg) }
        }
    }
    if (look.pack.isNotBlank()) Option(Icons.Outlined.AutoAwesome, "Match missing icons",
        "Look for icons with the app's name or category when a pack has no exact match.", look.matchIcons) {
        vm.appearance { it.copy(matchIcons = !it.matchIcons) }
    }
    Hint("Long press any app to choose its own icon. Each pack remembers its overrides.")
}

@Composable
fun ChooseIcon(item: Entry) {
    val host = activity
    val vm = model
    val packId = vm.look.pack
    val key = iconKey(item.id, packId)
    val pack by produceState<IconPack?>(null, packId) { value = withContext(Dispatchers.IO) { IconLoader.pack(host, packId) } }
    fun set(name: String?) {
        vm.update { it.copy(customIcons = if (name == null) it.customIcons - key else it.customIcons + (key to name)) }
        vm.back()
    }
    Option(Icons.Outlined.Restore, "Use default icon") { set(null) }
    Option(Icons.Outlined.Photo, "Choose an image") { host.files.choose("icon", item.id) }
    val names = remember(pack) { pack?.drawables.orEmpty() }
    var query by remember { mutableStateOf("") }
    if (names.isNotEmpty()) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("Search pack") })
    val suggested = remember(item, pack) { pack?.suggestions(item).orEmpty() }
    val filtered = remember(query, names, suggested) {
        if (query.isBlank()) suggested + names.filterNot { it in suggested }
        else names.filter { it.contains(query, true) }
    }
    LazyVerticalGrid(GridCells.Adaptive(58.dp), Modifier.fillMaxSize().padding(top = 12.dp)) {
        if (query.isBlank()) glyphs.entries.sortedByDescending { it.value == symbol(item) }.forEach { (label, glyph) ->
            item { IconButton(onClick = { set(label) }, modifier = Modifier.size(58.dp)) { Icon(glyph, label, tint = accent) } }
        }
        items(filtered.size, key = { filtered[it] }) { i ->
            val name = filtered[i]
            val bitmap by produceState<android.graphics.Bitmap?>(null, name) {
                value = withContext(Dispatchers.IO) { runCatching { pack?.drawable(name)?.toBitmap(128, 128) }.getOrNull() }
            }
            IconButton(onClick = { set("pack:" + name) }, modifier = Modifier.size(58.dp)
                .then(if (name in suggested) Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape) else Modifier)) {
                bitmap?.let { Image(it.asImageBitmap(), name, Modifier.size(40.dp)) }
            }
        }
    }
}
