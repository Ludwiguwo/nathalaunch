package org.nathalaunch.launcher

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun WidgetSettings(owner: String, selected: Int?) {
    val vm = model
    val host = activity
    val area = vm.setup.popup(owner)
    val ids = area.widgets
    val id = selected?.takeIf { it in ids } ?: ids.firstOrNull()
    val add = { vm.open(Page.WidgetPicker, owner) }
    if (id == null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Option(Icons.Outlined.Add, "Add a widget", "Choose a built-in card or a widget from an app.", onClick = add)
            if (owner == CLOCK_WIDGET) Hint("The launcher clock is restored when this area is empty.")
        }
        return
    }
    val spec = vm.setup.widget(owner, id)
    var moving by rememberSaveable(id) { mutableStateOf(false) }
    var removing by rememberSaveable(id) { mutableStateOf(false) }
    var expanded by rememberSaveable(owner) { mutableStateOf(false) }
    var tab by rememberSaveable(owner) { mutableIntStateOf(0) }
    var draft by remember(id, spec) { mutableStateOf(spec) }
    val scroll = rememberScrollState()
    val chips = rememberLazyListState(ids.indexOf(id))
    LaunchedEffect(id, ids) { chips.scrollToItem(ids.indexOf(id)) }
    fun commit(value: WidgetSpec) {
        draft = value
        vm.editWidget(id) { value }
    }
    fun select(widget: Int) {
        host.widgets.select(owner, widget)
        vm.editArea(owner, widget)
    }
    Column(Modifier.fillMaxSize()) {
        if (ids.size > 1 || !owner.isHomeArea()) Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f), state = chips, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(ids, key = { _, widget -> widget }) { index, widget ->
                    val label = widgetLabel(owner, widget)
                    FilterChip(id == widget, onClick = { select(widget) }, colors = widgetChipColors(), label = {
                        Text(if (ids.size == 1) label else (index + 1).toString() + ". " + label,
                            Modifier.widthIn(max = 170.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    })
                }
            }
            if (ids.size < WIDGET_LIMIT) IconButton(onClick = add) {
                Icon(Icons.Outlined.AddCircleOutline, "Add a widget", tint = MaterialTheme.colorScheme.primary)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(bottom = 16.dp)) {
            key(id) { ContentOptions(owner, id, spec) }
            if (owner.isHomeArea()) {
                Option(Icons.Outlined.OpenWith, "Move and resize on Home") {
                    host.widgets.select(owner, id)
                    vm.selectWidget(WidgetRef(owner, id))
                }
            }
            Option(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                if (expanded) "Fewer options" else "More options") { expanded = !expanded }
            if (expanded) {
                key(id) {
                    LivePreview(owner, id, draft, area, resizing = tab == 0,
                        preview = { draft = it }, commit = ::commit)
                }
                PrimaryTabRow(tab) {
                    listOf("Size", "Style", "Layout").forEachIndexed { index, label ->
                        Tab(index == tab, onClick = { tab = index }, text = { Text(label, maxLines = 1) })
                    }
                }
                key(id, tab) {
                    when (tab) {
                        0 -> SizeOptions(id, draft, { draft = it }, { commit(draft) }, ::commit)
                        1 -> StyleOptions(draft, { draft = it }, { commit(draft) }, ::commit)
                        else -> AreaOptions(owner, id, ::select)
                    }
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { moving = true }) { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, "Move widget") }
            IconButton(onClick = { vm.open(Page.WidgetPicker, owner, id.toString()) }) {
                Icon(Icons.Outlined.SwapHoriz, "Replace widget")
            }
            IconButton(onClick = { removing = true }) {
                Icon(Icons.Outlined.DeleteOutline, "Remove widget", tint = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = vm::back) { Text("Done") }
        }
    }
    if (moving) TargetDialog(owner, { moving = false }) { target ->
        moving = false
        vm.update { it.moveWidget(owner, id, target) }
        if (id in vm.setup.popup(target).widgets) {
            host.widgets.select(target, id)
            vm.editArea(target, id)
        }
    }
    if (removing) Confirm("Remove widget?", "Its settings and contents will be deleted from this launcher.",
        "Remove", { removing = false }) {
        removing = false
        host.widgets.remove(owner, id)
        val next = vm.setup.popup(owner).widgets
        if (next.isEmpty()) vm.back() else select(next.first())
    }
}

@Composable
private fun LivePreview(
    owner: String, id: Int, spec: WidgetSpec, area: Popup, resizing: Boolean,
    preview: (WidgetSpec) -> Unit, commit: (WidgetSpec) -> Unit,
) {
    val vm = model
    val wide = LocalWide.current
    val screen = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val density = androidx.compose.ui.platform.LocalDensity.current
    val width = with(density) { screen.width.toDp() }
    val home = owner.isHomeArea()
    val side = if (wide) width * .085f else maxOf(44.dp, width * .118f)
    val available = if (home) width - side * 2 else minOf(width, 640.dp) - 44.dp
    val columns = if (area.widgets.size == 1) 1 else area.layout.columns(home && wide, vm.behavior.twoWidgets)
    val target = maxOf(100.dp, (available - 10.dp * (columns - 1)) / columns)
    val tall = with(density) { screen.height.toDp() } >= 740.dp
    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)
        .height(if (tall) 212.dp else 166.dp).clip(RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center) {
        Backdrop(vm.look, vm.artVersion, wide)
        Box(Modifier.fillMaxSize().padding(10.dp).layout { measurable, bounds ->
            val w = target.roundToPx().coerceAtLeast(1)
            val h = spec.height.dp.roundToPx()
            val fit = minOf(1f, bounds.maxWidth.toFloat() / w, bounds.maxHeight.toFloat() / h)
            val child = measurable.measure(Constraints.fixed(w, h))
            layout(bounds.maxWidth, bounds.maxHeight) {
                child.placeWithLayer((bounds.maxWidth - w) / 2, (bounds.maxHeight - h) / 2) {
                    scaleX = fit
                    scaleY = fit
                }
            }
        }) {
            WidgetFrame(owner, id, spec, editing = true)
        }
    }
    if (resizing) {
        val latest by rememberUpdatedState(spec)
        val onCommit by rememberUpdatedState(commit)
        val onPreview by rememberUpdatedState(preview)
        Row(Modifier.fillMaxWidth().height(36.dp).pointerInput(id) {
            var height = 0f
            var start = latest
            detectVerticalDragGestures(
                onDragStart = { start = latest; height = start.height.toFloat() },
                onDragEnd = { onCommit(start.copy(height = height.roundToInt())) },
                onDragCancel = { onPreview(start) },
            ) { change, distance ->
                change.consume()
                height = (height + distance / density.density).coerceIn(start.heightRange.first.toFloat(), start.heightRange.last.toFloat())
                onPreview(start.copy(height = height.roundToInt()))
            }
        }.semantics { contentDescription = "Drag to resize widget" },
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.DragHandle, null, tint = MaterialTheme.colorScheme.primary)
            Text("Drag to resize", Modifier.padding(start = 6.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun widgetChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

@Composable
private fun Options(values: List<String>, current: Int, onChoice: (Int) -> Unit) {
    val split = values.size == 6 && !LocalWide.current
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(7.dp),
        maxItemsInEachRow = if (split) 3 else Int.MAX_VALUE) {
        values.forEachIndexed { index, label ->
            FilterChip(selected = index == current, onClick = { onChoice(index) }, colors = widgetChipColors(),
                modifier = if (split) Modifier.weight(1f) else Modifier,
                label = {
                    Box(if (split) Modifier.fillMaxWidth() else Modifier, contentAlignment = Alignment.Center) {
                        Text(label)
                    }
                })
        }
    }
}

@Composable
private fun LiveRange(title: String, value: Int, limits: IntRange, unit: String = " dp",
                      commit: () -> Unit, preview: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 9.dp)) {
        Row {
            Text(title, Modifier.weight(1f))
            Text(value.toString() + unit, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value.toFloat(), { preview(it.roundToInt()) }, onValueChangeFinished = commit,
            valueRange = limits.first.toFloat()..limits.last.toFloat(), modifier = Modifier.semantics { contentDescription = title })
    }
}

@Composable
private fun SizeOptions(
    id: Int, spec: WidgetSpec, preview: (WidgetSpec) -> Unit, finish: () -> Unit, commit: (WidgetSpec) -> Unit,
) {
    val host = activity
    val normal = spec.kind?.height ?: remember(id, host.widgets.revision) {
        host.widgets.info(id)?.suggestedHeight(host.resources.displayMetrics.density) ?: 156
    }
    val sizes = listOf(spec.heightRange.first, normal, maxOf(264, normal + 80))
    Caption("Height presets")
    Options(listOf("Compact", "Regular", "Tall"), sizes.indexOf(spec.height)) { commit(spec.copy(height = sizes[it])) }
    LiveRange("Height", spec.height, spec.heightRange, commit = finish) { preview(spec.copy(height = it)) }
    LiveRange("Width", spec.width, 50..100, "%", finish) { preview(spec.copy(width = it)) }
    if (spec.width < 100) {
        Caption("Alignment")
        Options(WidgetAlign.entries.map { it.name }, listOf(0, 50, 100).indexOf(spec.horizontalPosition)) {
            commit(spec.copy(align = WidgetAlign.entries[it], position = null))
        }
    }
    LiveRange("Inner padding", spec.inset, 0..24, commit = finish) { preview(spec.copy(inset = it)) }
    Option(Icons.Outlined.Restore, "Reset size") {
        commit(spec.copy(height = normal, width = 100, align = WidgetAlign.Center, position = null, inset = 0))
    }
}

@Composable
private fun StyleOptions(
    spec: WidgetSpec, preview: (WidgetSpec) -> Unit, finish: () -> Unit, commit: (WidgetSpec) -> Unit,
) {
    Caption("Background")
    Options(WidgetSurface.entries.map { it.name }, spec.surface.ordinal) { commit(spec.copy(surface = WidgetSurface.entries[it])) }
    if (spec.kind != null || spec.surface == WidgetSurface.Tint) {
        Caption(if (spec.surface == WidgetSurface.Tint) "Background color" else "Accent color")
        AccentChoices(spec.color) { commit(spec.copy(color = it)) }
    }
    if (spec.surface != WidgetSurface.Clear && (spec.kind != null || spec.surface != WidgetSurface.Auto)) {
        LiveRange("Background opacity", spec.opacity, 0..100, "%", finish) { preview(spec.copy(opacity = it)) }
    }
    LiveRange("Corner radius", spec.radius, 0..40, commit = finish) { preview(spec.copy(radius = it)) }
    if (spec.kind == null) Hint("An app can draw its own background. Add inner padding to show your frame around it.")
    Option(Icons.Outlined.Restore, "Reset style") {
        commit(spec.copy(surface = WidgetSurface.Auto, opacity = 100, radius = 24, color = 0))
    }
}

@Composable
private fun AreaOptions(owner: String, selected: Int, select: (Int) -> Unit) {
    val vm = model
    val area = vm.setup.popup(owner)
    val ids = area.widgets
    val layout = area.layout
    val home = owner.isHomeArea()
    Caption("Layout for this area")
    Options(WidgetLayout.entries.map { it.title }, layout.ordinal) { index ->
        vm.editPopup(owner) { it.copy(layout = WidgetLayout.entries[index]) }
    }
    Hint(when (layout) {
        WidgetLayout.Adaptive -> if (home) "Swipe through pages. Show a pair on wide screens if enabled." else "Swipe through one widget at a time."
        WidgetLayout.Stack -> "Swipe horizontally to see one widget at a time."
        WidgetLayout.Column -> "Show all widgets in a vertical list."
        WidgetLayout.Grid -> "Arrange widgets in two columns."
    })
    if (layout == WidgetLayout.Adaptive && home) {
        Option(Icons.Outlined.ViewWeek, "Pair on wide screens", "For all Home areas using Auto.", vm.behavior.twoWidgets) {
            vm.options { it.copy(twoWidgets = !it.twoWidgets) }
        }
    }
    if (layout.paged && ids.size > 1) {
        Option(Icons.Outlined.MoreHoriz, "Page indicators", checked = area.indicators) {
            vm.editPopup(owner) { it.copy(indicators = !it.indicators) }
        }
        Caption("Automatic rotation")
        Options(listOf("Off", "15 s", "30 s", "1 min", "5 min"), rotationIntervals.indexOf(area.rotateSeconds)) { index ->
            vm.editPopup(owner) { it.copy(rotateSeconds = rotationIntervals[index]) }
        }
    }
    Caption("Order")
    ids.forEach { id ->
        key(id) {
            val label = widgetLabel(owner, id)
            Row(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp))
                .background(if (id == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f).clickable { select(id) }.padding(start = 15.dp, top = 12.dp, bottom = 12.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ids.size > 1) DragHandle(id, ids) { order -> vm.editPopup(owner) { it.copy(widgets = order) } }
            }
        }
    }
    if (owner == CLOCK_WIDGET && vm.setup.popup(HOME).widgets.size + ids.size <= WIDGET_LIMIT) {
        Option(Icons.Outlined.Restore, "Restore launcher clock", "Move these widgets below the date.") {
            vm.update { it.useAsClock(null) }
            vm.editArea(HOME, selected)
        }
    } else if (owner == HOME && vm.setup.popup(CLOCK_WIDGET).widgets.size <= 1) {
        Option(Icons.Outlined.Schedule, "Use in place of clock", "Swap with any single widget in the clock position.") {
            vm.update { it.useAsClock(selected) }
            vm.editArea(CLOCK_WIDGET, selected)
        }
    }
}

@Composable
private fun ContentOptions(owner: String, id: Int, spec: WidgetSpec) {
    val vm = model
    val host = activity
    val dir = directory
    val kind = spec.kind
    var dialog by rememberSaveable(id) { mutableStateOf("") }
    val calendar = vm.behavior.events && host.can(Manifest.permission.READ_CALENDAR)
    when (kind) {
        null -> {
            val info = remember(id, host.widgets.revision, vm.resumeTick) { host.widgets.info(id) }
            val label = widgetLabel(owner, id)
            if (info == null) {
                Option(Icons.Outlined.SwapHoriz, "Replace unavailable widget", "Choose another widget to fill this spot.") {
                    vm.open(Page.WidgetPicker, owner, id.toString())
                }
            } else {
                Caption(label)
                if (info.reconfigurable) Option(Icons.Outlined.Tune, "Configure widget", "Open the app's settings for this widget.") {
                    host.widgets.reconfigure(owner, id)
                }
                val detail = if (Build.VERSION.SDK_INT >= 31) runCatching { info.loadDescription(host)?.toString() }.getOrNull() else null
                Hint(detail ?: "This widget is provided by " + info.provider.packageName + ".")
                if (!info.reconfigurable) Hint("Use Replace to repeat the app's setup. The current widget stays until setup succeeds.")
            }
        }
        Builtin.Today -> Option(Icons.Outlined.Schedule, "Clock, date and agenda", "Choose time format and calendar access.") {
            vm.open(Page.Clock)
        }
        Builtin.Clock -> {
            Option(Icons.Outlined.Public, "Time zone", spec.zone.ifBlank { "Use device time" }.replace('_', ' ')) { dialog = "zone" }
            Option(Icons.Outlined.Schedule, "Analog clock", checked = spec.analog) {
                vm.editWidget(id) { it.copy(analog = !it.analog) }
            }
            Option(Icons.Outlined.Timer, "Show seconds", checked = spec.seconds) {
                vm.editWidget(id) { it.copy(seconds = !it.seconds) }
            }
        }
        Builtin.Weather -> {
            Option(Icons.Outlined.WbSunny, "Daily outlook", "Turn off for hourly weather. Tap the forecast strip to switch.",
                spec.daily) { vm.editWidget(id) { it.copy(daily = !it.daily) } }
            Option(Icons.Outlined.Thermostat, "Use Fahrenheit", "For all forecasts", vm.behavior.fahrenheit) {
                vm.options { it.copy(fahrenheit = !it.fahrenheit) }
            }
        }
        Builtin.Month, Builtin.Agenda -> {
            if (calendar) Option(Icons.Outlined.Event, "Filter calendars", "Choose which calendars appear in your widgets.") {
                vm.open(Page.Calendars)
            } else Option(Icons.Outlined.CalendarMonth, "Connect calendar", "Optional access for calendar events and date markers.") {
                if (host.can(Manifest.permission.READ_CALENDAR)) vm.options { it.copy(events = true) }
                else host.request(Manifest.permission.READ_CALENDAR)
            }
            if (kind == Builtin.Month) Hint("Browse months with the arrows. Tap the month name to return to today, or a date to open it.")
        }
        Builtin.Music -> Option(Icons.Outlined.GraphicEq, "Media player", "Choose playback and notification access.") {
            vm.open(Page.Features)
        }
        Builtin.Device -> Hint("Tap either meter to open Android's battery or storage settings.")
        Builtin.Note -> Option(Icons.Outlined.EditNote, "Edit note", "Tap the note on Home to write. Contents stay on this device.") {
            dialog = "note"
        }
        Builtin.Checklist -> {
            if (spec.tasks.size < 100) Option(Icons.Outlined.Add, "Add task") { dialog = "task" }
            if (spec.tasks.any { it.done }) Option(Icons.Outlined.DeleteSweep, "Clear completed tasks") { dialog = "clear" }
            Hint("Tap a task to mark it done or use its pencil to edit or delete it.")
        }
        Builtin.Countdown -> Option(Icons.Outlined.Event, "Choose date",
            spec.date?.let { LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy")) }
                ?: "Pick a date in the past or future.") { dialog = "date" }
        Builtin.Launchpad -> {
            Option(Icons.Outlined.Apps, "Choose apps", "Add up to 16 apps and shortcuts.") { dialog = "apps" }
            if (spec.apps.size > 1) {
                Caption("App order")
                spec.apps.forEach { app ->
                    key(app) {
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp).height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(dir.entries[app]?.title ?: "Unavailable", Modifier.weight(1f), maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            DragHandle(app, spec.apps) { order -> vm.editWidget(id) { it.copy(apps = order) } }
                        }
                    }
                }
            }
        }
        Builtin.Focus -> {
            RangeSetting("Session length", spec.minutes, 1..120, " min") { minutes ->
                if (minutes != spec.minutes) vm.editWidget(id) { it.resetTimer().copy(minutes = minutes) }
            }
            if (!Reminders.canNotify(host)) {
                Option(Icons.Outlined.Notifications, "Allow timer alerts", "Optional notifications when a session finishes.") {
                    if (Build.VERSION.SDK_INT >= 33 && !host.can(Manifest.permission.POST_NOTIFICATIONS))
                        host.request(Manifest.permission.POST_NOTIFICATIONS)
                    else host.startSafe(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, host.packageName))
                }
            }
            Hint("Changing the duration resets the session. Background alerts can arrive late in battery saving mode.")
        }
    }
    if (kind == Builtin.Weather || kind == Builtin.Today) {
        Option(Icons.Outlined.LocationOn, "Weather location", vm.behavior.weather?.name ?: "Choose a city") { vm.open(Page.Weather) }
    }
    if (kind in listOf(Builtin.Note, Builtin.Checklist, Builtin.Clock, Builtin.Countdown, Builtin.Focus, Builtin.Launchpad)) {
        Option(Icons.Outlined.Title, "Custom title", spec.title.ifBlank { "Use default" }) { dialog = "name" }
    }
    when (dialog) {
        "note" -> NoteDialog(id, spec) { dialog = "" }
        "name" -> WidgetTextDialog("Custom title", spec.title, 60, "Title", { dialog = "" }, allowBlank = true) { label ->
            vm.editWidget(id) { it.copy(title = label) }
        }
        "task" -> TaskDialog(id, spec, -1) { dialog = "" }
        "clear" -> Confirm("Clear completed tasks?", "Unchecked tasks will stay.", "Clear", { dialog = "" }) {
            vm.editWidget(id) { it.copy(tasks = it.tasks.filterNot(WidgetTask::done)) }
            dialog = ""
        }
        "date" -> CountdownDateDialog(id, spec) { dialog = "" }
        "zone" -> ZoneDialog(id, spec) { dialog = "" }
        "apps" -> ShelfDialog(id, spec) { dialog = "" }
    }
}
