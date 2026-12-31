package org.nathalaunch.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun WidgetOverview() {
    val vm = model
    val host = activity
    val dir = directory
    var adding by rememberSaveable { mutableStateOf(false) }
    val popupIds = vm.setup.popups.filter { (id, p) -> !id.isHomeArea() && p.widgets.isNotEmpty() }.keys
    fun edit(owner: String) {
        if (vm.setup.popup(owner).widgets.isEmpty()) vm.open(Page.WidgetPicker, owner)
        else vm.editArea(owner, host.widgets.selected(owner))
    }
    Caption("Home screen")
    vm.setup.homeAreas().forEachIndexed { index, owner ->
        val icon = listOf(Icons.Outlined.VerticalAlignTop, Icons.Outlined.Schedule, Icons.Outlined.Today,
            Icons.Outlined.VerticalAlignBottom).getOrElse(index) { Icons.Outlined.Widgets }
        val ids = vm.setup.popup(owner).widgets
        val names = ids.map { widgetLabel(owner, it) }
        val empty = if (owner == CLOCK_WIDGET) "Use widgets instead of the clock" else "Add a widget"
        Option(icon, widgetAreaName(owner), names.joinToString(", ").ifBlank { empty }) { edit(owner) }
    }
    Caption("App and folder pop-ups")
    popupIds.sortedBy { dir.entries[it]?.title }.forEach { owner ->
        val entry = dir.entries[owner]
        val names = vm.setup.popup(owner).widgets.map { widgetLabel(owner, it) }
        Option(if (entry?.folder == true) Icons.Outlined.Folder else Icons.Outlined.Widgets,
            entry?.title ?: "Unavailable app", names.joinToString(", ")) { edit(owner) }
    }
    Option(Icons.Outlined.Add, "Choose an app or folder", "Widgets appear when you open its pop-up.") { adding = true }
    Caption("Launcher details")
    Option(Icons.Outlined.AutoAwesome, "Avoid duplicate details",
        "Hide repeated clock and agenda details above favorites and show only one set of playback controls.",
        vm.behavior.avoidRepeats) { vm.options { it.copy(avoidRepeats = !it.avoidRepeats) } }
    Hint("Hold a widget on Home to move or resize it. Each area fits up to $WIDGET_LIMIT widgets.")
    if (adding) TargetDialog(null, { adding = false }) { id -> adding = false; edit(id) }
}

@Composable
fun widgetLabel(owner: String, id: Int): String {
    val vm = model
    val host = activity
    val spec = vm.setup.widget(owner, id)
    return spec.title.ifBlank {
        spec.kind?.title ?: remember(id, host.widgets.revision, vm.artVersion, vm.resumeTick) {
            runCatching { host.widgets.info(id)?.loadLabel(host.packageManager) }.getOrNull() ?: "Unavailable widget"
        }
    }
}

@Composable
private fun ChoiceDialog(title: String, close: () -> Unit, save: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title, fontSize = 21.sp) },
        text = { Column(Modifier.fillMaxWidth().heightIn(max = 480.dp), content = content) },
        confirmButton = { if (save != null) TextButton(onClick = save) { Text("Save") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

@Composable
private fun AppChoice(entry: Entry, checked: Boolean? = null, detail: String? = null, enabled: Boolean = true, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClick = choose)
        .padding(vertical = 7.dp, horizontal = 5.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(entry, 34.dp, forceVisible = true)
        Column(Modifier.padding(start = 11.dp).weight(1f)) {
            Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface.copy(if (enabled) 1f else .52f))
            if (detail != null) Text(detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (checked != null) Checkbox(checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun TargetDialog(from: String?, close: () -> Unit, select: (String) -> Unit) {
    val vm = model
    val dir = directory
    var query by rememberSaveable { mutableStateOf("") }
    val state = rememberLazyListState()
    val key = normalize(query)
    val choices = remember(dir, key, from) {
        dir.apps.filter { it.id != from && it.label.searchRank(key) != Int.MAX_VALUE }
            .sortedWith(compareBy<Entry> { !it.folder }.thenBy { it.label.normalized })
    }
    ChoiceDialog(if (from == null) "Choose a pop-up" else "Move widget", close) {
        OutlinedTextField(query, { query = it; state.requestScrollToItem(0) }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Find apps or folders") })
        LazyColumn(Modifier.weight(1f, fill = false), state = state) {
            if (from != null && query.isBlank()) {
                items(homeWidgetAreas.filter { it != from }) { target ->
                    val full = !vm.setup.canPlace(target, null)
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !full) { select(target) }.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Home, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Text(widgetAreaName(target) + if (full) " (full)" else "")
                    }
                }
                item { Caption("Pop-ups") }
            }
            if (choices.isEmpty()) item { Hint("No apps found.") }
            items(choices, key = { it.id }) { entry ->
                val full = from != null && !vm.setup.canPlace(entry.id, null)
                AppChoice(entry, detail = if (full) "Full" else null, enabled = !full) { select(entry.id) }
            }
        }
    }
}

@Composable
fun ShelfDialog(id: Int, spec: WidgetSpec, close: () -> Unit) {
    val vm = model
    val dir = directory
    var selected by rememberSaveable(id) { mutableStateOf(spec.apps.filter { it in dir.personalIds }) }
    var query by rememberSaveable { mutableStateOf("") }
    val state = rememberLazyListState()
    val key = normalize(query)
    val choices = remember(dir, key) {
        dir.public.filter { !it.folder && it.label.searchRank(key) != Int.MAX_VALUE }
            .sortedWith(compareBy<Entry> { it.shortcut != null }.thenBy { it.label.normalized })
    }
    ChoiceDialog("Choose apps", close, { vm.editWidget(id) { it.copy(apps = selected) }; close() }) {
        OutlinedTextField(query, { query = it; state.requestScrollToItem(0) }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Apps and shortcuts") })
        Text(selected.size.toString() + " of 16 selected", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.primary)
        LazyColumn(Modifier.weight(1f, fill = false), state = state) {
            if (choices.isEmpty()) item { Hint("No matches.") }
            items(choices, key = { it.id }) { entry ->
                val checked = entry.id in selected
                AppChoice(entry, checked, enabled = checked || selected.size < 16) {
                    selected = if (checked) selected - entry.id else selected + entry.id
                }
            }
        }
    }
}

@Composable
fun ZoneDialog(id: Int, spec: WidgetSpec, close: () -> Unit) {
    val vm = model
    var query by rememberSaveable { mutableStateOf("") }
    val state = rememberLazyListState()
    val key = normalize(query)
    val choices = remember(key) {
        ZoneId.getAvailableZoneIds().filter {
            (it == "UTC" || it.contains('/') && !it.startsWith("Etc/")) &&
                normalize(it.replace('_', ' ')).contains(key)
        }.sorted()
    }
    val instant = Instant.ofEpochMilli(LocalDaily.current.now)
    val format = DateTimeFormatter.ofPattern(if (activity.hours24(vm.look.format)) "HH:mm 'UTC'xxx" else "h:mm a 'UTC'xxx")
    fun choose(value: String) { vm.editWidget(id) { it.copy(zone = value) }; close() }
    ChoiceDialog("Time zone", close) {
        OutlinedTextField(query, { query = it; state.requestScrollToItem(0) }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("City or region") })
        LazyColumn(Modifier.weight(1f, fill = false), state = state) {
            if (query.isBlank()) item {
                Option(Icons.Outlined.MyLocation, "Device time", ZoneId.systemDefault().id, selected = spec.zone.isEmpty()) {
                    choose("")
                }
            }
            if (choices.isEmpty()) item { Hint("No time zones found.") }
            items(choices, key = { it }) { zone ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { choose(zone) }.padding(10.dp)) {
                    Text(zone.replace('_', ' '), fontWeight = FontWeight.Medium,
                        color = if (spec.zone == zone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    Text(instant.atZone(ZoneId.of(zone)).format(format), fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
