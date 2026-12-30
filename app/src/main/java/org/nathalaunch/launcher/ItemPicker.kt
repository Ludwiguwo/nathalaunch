package org.nathalaunch.launcher

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Shortcut
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ItemPicker(panel: Panel) {
    val vm = model
    val host = activity
    val dir = directory
    val s = vm.setup
    val id = panel.id
    val page = panel.page
    val members = s.popup(id).members
    var query by rememberSaveable { mutableStateOf("") }
    val state = rememberLazyListState()
    val key = normalize(query)
    val choose = page == Page.ChooseAction
    val isReminders = page == Page.Reminders
    val choices = remember(dir, page, id, key) {
        val entries = if (page == Page.Members || choose) dir.public else dir.apps
        entries.filter {
            it.id != id && (!it.folder || choose) && it.label.searchRank(key) != Int.MAX_VALUE &&
                (page !in listOf(Page.Muted, Page.Summaries, Page.Reminders) || it.profile?.user == Process.myUserHandle())
        }.sortedWith(compareBy<Entry> { it.shortcut != null }.thenBy { it.label.searchRank(key) }.thenBy { it.label.normalized })
    }
    val action = when (id) {
        "clock" -> vm.behavior.clockTap
        "date" -> vm.behavior.dateTap
        "swipe" -> vm.behavior.quickSwipe
        else -> vm.behavior.quickTap
    }
    fun setAction(value: String) {
        vm.options {
            when (id) {
                "clock" -> it.copy(clockTap = value)
                "date" -> it.copy(dateTap = value)
                "swipe" -> it.copy(quickSwipe = value)
                else -> it.copy(quickTap = value)
            }
        }
        vm.back()
    }
    val firstShortcut = choices.indexOfFirst { it.shortcut != null }
    OutlinedTextField(query, { query = it; state.requestScrollToItem(0) },
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text("Filter apps") }, singleLine = true)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), state = state, contentPadding = PaddingValues(bottom = 48.dp)) {
        if (key.isEmpty()) {
            if (choose) {
                items(actionNames.size) { i ->
                    val (target, title) = actionNames.entries.elementAt(i)
                    Option(actionIcon(target), title, selected = action == target) { setAction(target) }
                }
                item { Caption("Apps and folders") }
            }
            if (isReminders) item { ReminderAccess() }
            if (page == Page.Hidden) item { Hint("Checked apps are hidden from the alphabet. Search visibility can be changed in Search settings.") }
            if (page == Page.Members && members.isNotEmpty()) {
                item { Caption("Selected") }
                items(members.size, key = { "selected:" + members[it] }) { i ->
                    val member = members[i]
                    dir.entries[member]?.let {
                        Selectable(it, true, { vm.editPopup(id) { p -> p.copy(members = p.members - member) } }, Modifier.animateItem()) {
                            DragHandle(member, members) { ids -> vm.editPopup(id) { p -> p.copy(members = ids) } }
                        }
                    }
                }
                item { Caption("Apps") }
            }
        }
        if (choices.isEmpty()) item { Hint("No matching apps") }
        items(choices.size, key = { choices[it].id }) { i ->
            val item = choices[i]
            val target = item.id
            if (i == firstShortcut) Caption("App shortcuts")
            val checked = when (page) {
                Page.Hidden -> target in s.hidden
                Page.Headphones -> target in s.headphones
                Page.Muted -> item.pkg in s.muted
                Page.Summaries -> item.pkg in s.summaries
                Page.Members -> target in members
                Page.Reminders -> target in s.reminders
                else -> target == action
            }
            Selectable(item, checked, {
                when (page) {
                    Page.Hidden -> vm.update { it.copy(hidden = it.hidden.toggle(target)) }
                    Page.Headphones -> vm.update { it.copy(headphones = it.headphones.toggle(target)) }
                    Page.Muted -> vm.update { it.copy(muted = it.muted.toggle(item.pkg)) }
                    Page.Summaries -> vm.update { it.copy(summaries = it.summaries.toggle(item.pkg)) }
                    Page.Members -> if (checked || vm.keepShortcut(item))
                        vm.editPopup(id) { p -> p.copy(members = if (checked) p.members - target else p.members + target) }
                    Page.Reminders -> vm.open(Page.ReminderTime, target)
                    else -> if (vm.keepShortcut(item)) setAction(target)
                }
            }) {
                if (isReminders && checked) Text(s.reminders[target].toString() + " min", color = accent)
                if (item.shortcut != null) Icon(Icons.AutoMirrored.Outlined.Shortcut, "Shortcut", tint = accent)
            }
        }
    }
}

@Composable
private fun ReminderAccess() {
    val host = activity
    val tick = model.resumeTick
    val usage = remember(tick) { Reminders.hasUsageAccess(host) }
    val notify = remember(tick) { Reminders.canNotify(host) }
    Hint("Choose apps for occasional reminders after launching them from Home. Android may delay the alert to save power.")
    if (!usage) Option(Icons.Outlined.Timer, "Allow usage access", "Check whether the chosen app is still in use.") {
        host.startSafe(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }
    if (!notify) Option(Icons.Outlined.Notifications, "Allow break notifications") {
        if (Build.VERSION.SDK_INT >= 33 && !host.can(Manifest.permission.POST_NOTIFICATIONS))
            host.request(Manifest.permission.POST_NOTIFICATIONS)
        else host.startSafe(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, host.packageName))
    }
}

@Composable
fun ReminderTimePanel(item: Entry) {
    val vm = model
    val minutes = vm.setup.reminders[item.id]
    Text(item.title, style = MaterialTheme.typography.headlineSmall)
    ReminderAccess()
    Caption("First reminder")
    listOf(0, 5, 10, 20, 30, 45, 60).forEach { n ->
        Option(Icons.Outlined.Timer, if (n == 0) "Off" else "$n minutes", selected = (minutes ?: 0) == n) {
            vm.update { it.copy(reminders = if (n == 0) it.reminders - item.id else it.reminders + (item.id to n)) }
            vm.back()
        }
    }
}

@Composable
fun WidgetSettings(owner: String) {
    val vm = model
    val host = activity
    val current = vm.setup.popup(owner)
    val ids = current.widgets
    val two = vm.behavior.twoWidgets
    var removing by remember { mutableStateOf<Int?>(null) }
    if (ids.isNotEmpty()) {
        WidgetStack(owner)
        RangeSetting("Widget height", current.widgetHeight, 72..420, " dp") { n ->
            vm.editPopup(owner) { it.copy(widgetHeight = n) }
        }
        if (owner == HOME) Option(Icons.Outlined.ViewWeek, "Two columns on wide screens", checked = two) {
            vm.options { it.copy(twoWidgets = !it.twoWidgets) }
        }
        if (owner == HOME) Hint("Tap a clock icon to use that widget in place of the launcher clock.")
        if (ids.size > 1) Caption("Drag to reorder")
        ids.forEach { id ->
            key(id) {
                val name = host.widgets.manager.getAppWidgetInfo(id)?.loadLabel(host.packageManager) ?: "Unavailable widget"
                Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { removing = id }) { Icon(Icons.Outlined.RemoveCircleOutline, "Remove widget") }
                    Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
                    if (owner == HOME) IconButton(onClick = { vm.update { it.useAsClock(id) } }) {
                        Icon(Icons.Outlined.Schedule, "Replace clock with " + name)
                    }
                    if (ids.size > 1) DragHandle(id, ids) { order -> vm.editPopup(owner) { it.copy(widgets = order) } }
                }
            }
        }
    }
    if (owner == CLOCK_WIDGET && ids.isNotEmpty()) {
        if (vm.setup.popup(HOME).widgets.size < 4) {
            Option(Icons.Outlined.Restore, "Move back to widget stack", "Restore the built-in clock.") {
                vm.update { it.useAsClock(null) }
                vm.back()
            }
        } else Hint("Make room in the Home stack to move this widget back.")
    } else {
        if (ids.size < 4) Option(Icons.Outlined.Add, "Add a widget") { vm.open(Page.WidgetPicker, owner) }
        if (owner != CLOCK_WIDGET) Hint("Swipe sideways to switch between up to four widgets in this stack.")
    }
    removing?.let { id ->
        Confirm("Remove widget?", "Its current configuration will be lost.", "Remove", { removing = null }) {
            host.widgets.remove(owner, id)
            removing = null
        }
    }
}

@Composable
fun WidgetPicker(owner: String, replacing: Int?) {
    val host = activity
    val vm = model
    val choices by produceState<List<android.appwidget.AppWidgetProviderInfo>?>(null, vm.resumeTick) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { host.widgets.providers() }.getOrDefault(emptyList())
        }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query, choices) {
        choices.orEmpty().filter {
            it.loadLabel(host.packageManager).contains(query, ignoreCase = true) ||
                it.provider.packageName.contains(query, ignoreCase = true)
        }
    }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(10.dp), singleLine = true,
        placeholder = { Text("Search widgets") }, leadingIcon = { Icon(Icons.Outlined.Search, null) })
    LazyColumn {
        if (choices == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if (filtered.isEmpty()) item { Hint("No widgets found.") }
        items(filtered.size) { i ->
            val provider = filtered[i]
            Option(Icons.Outlined.Widgets, provider.loadLabel(host.packageManager), provider.provider.packageName) {
                host.widgets.add(owner, provider, replacing)
            }
        }
    }
}
