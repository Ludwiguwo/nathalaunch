package org.nathalaunch.launcher

import android.content.Intent
import android.content.pm.LauncherApps
import androidx.core.net.toUri
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.Shortcut
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

@Composable
private fun AppHeading(item: Entry, edit: Boolean = false) {
    val vm = model
    val host = activity
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(item, 44.dp, true)
        Spacer(Modifier.width(16.dp))
        Text(item.title, modifier = Modifier.weight(1f).clickable {
            if (edit) vm.open(Page.Name, item.id) else if (!item.folder) host.launch(item) else vm.open(Page.Actions, item.id)
        }, fontWeight = FontWeight.Medium, fontSize = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (edit && !item.folder) IconButton(onClick = { host.showInfo(item) }) { Icon(Icons.Outlined.Info, "App info") }
        if (!edit) IconButton(onClick = { vm.open(Page.EditPopup, item.id) }) { Icon(Icons.Outlined.Edit, "Edit pop-up") }
    }
}

@Composable
fun ActionsPanel(item: Entry) {
    val vm = model
    val host = activity
    val s = vm.setup
    val id = item.id
    val favorite = id in s.favorites
    val hidden = id in s.hidden
    AppHeading(item, true)
    Option(if (favorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
        if (favorite) "Remove from favorites" else "Add to favorites") {
        vm.favorite(item)
        if (item.folder && favorite) vm.update { it.copy(listFolders = it.listFolders + id) }
        vm.back()
    }
    Option(Icons.Outlined.Reorder, "Edit favorites") { vm.back(); vm.open(Page.Favorites) }
    if (item.shortcut == null) Option(Icons.Outlined.DashboardCustomize, "Edit pop-up") { vm.open(Page.EditPopup, id) }
    Option(Icons.Outlined.Edit, "Rename") { vm.open(Page.Name, id) }
    Option(Icons.Outlined.Image, "Change icon") { vm.open(Page.IconChoice, id) }
    if (item.folder) {
        val listed = id in s.listFolders
        Option(Icons.Outlined.Apps, "Show in app list", checked = listed) {
            vm.update { it.copy(listFolders = it.listFolders.toggle(id),
                favorites = if (listed && !favorite) it.favorites + id else it.favorites) }
        }
        Option(Icons.Outlined.DeleteOutline, "Delete folder") { vm.open(Page.RemoveFolder, id) }
    } else if (item.shortcut == null) {
        Option(if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
            if (hidden) "Show in app list" else "Hide from app list") {
            vm.update { it.copy(hidden = it.hidden.toggle(id)) }
            vm.back()
        }
        if (!favorite && id in vm.usage) {
            Option(Icons.Outlined.AutoAwesome, if (id in s.noSuggest) "Allow suggestions" else "Stop suggesting") {
                vm.update { it.copy(noSuggest = it.noSuggest.toggle(id)) }
                vm.back()
            }
        }
        if (item.profile?.user == Process.myUserHandle()) {
            Option(Icons.Outlined.HourglassEmpty, "Break reminders") { vm.open(Page.ReminderTime, id) }
            Option(Icons.Outlined.DeleteOutline, "Uninstall") {
                host.startSafe(Intent(Intent.ACTION_DELETE, ("package:" + item.pkg).toUri()))
            }
        }
    }
}

@Composable
fun PopupPanel(item: Entry) {
    val vm = model
    val host = activity
    val dir = directory
    val popup = vm.setup.popup(item.id)
    val members = popup.members.filter { it in dir.personalIds }.mapNotNull(dir.entries::get)
    val alerts = if (item.profile?.user == Process.myUserHandle()) LocalNotices.current.filter { it.pkg == item.pkg }
        else emptyList()
    val shortcuts = if (popup.shortcuts && item.activity != null)
        dir.shortcutsFor(item).filter { it.id !in popup.members } else emptyList()
    AppHeading(item)
    WidgetStack(item.id)
    alerts.forEach { notice -> key(notice.key) { NotificationCard(notice) } }
    members.forEach { member -> AppRow(member, inPanel = true) }
    if (shortcuts.isNotEmpty() && members.isNotEmpty()) Caption("Shortcuts")
    shortcuts.forEach { shortcut -> AppRow(shortcut, inPanel = true) }
    if (members.isEmpty() && alerts.isEmpty() && shortcuts.isEmpty() && popup.widgets.isEmpty()) {
        Hint(if (item.folder) "Add apps, shortcuts or widgets to this folder." else "Attach related apps and widgets to this pop-up.")
        Option(Icons.Outlined.Add, "Add apps and shortcuts") { vm.open(Page.Members, item.id) }
        Option(Icons.Outlined.Widgets, "Add a widget") { vm.open(Page.WidgetPicker, item.id) }
        if (!dir.hasShortcuts && !item.folder) Option(Icons.Outlined.Home, "Enable app shortcuts", "Choose Nathalaunch as Home.") {
            host.chooseHome()
        }
        if (!NotificationBridge.enabled(host) && !item.folder) Option(Icons.Outlined.NotificationsNone, "Notification access") {
            vm.open(Page.Notifications)
        }
    }
}

@Composable
fun EditPopupPanel(item: Entry) {
    val vm = model
    val p = vm.setup.popup(item.id)
    AppHeading(item, true)
    Option(Icons.Outlined.Apps, "Apps and shortcuts", p.members.size.toString() + " selected") { vm.open(Page.Members, item.id) }
    Option(Icons.Outlined.Widgets, "Widgets", p.widgets.size.toString() + " of " + WIDGET_LIMIT + " widgets") { vm.open(Page.WidgetList, item.id) }
    if (!item.folder) Option(Icons.AutoMirrored.Outlined.Shortcut, "Show app shortcuts", checked = p.shortcuts) {
        vm.editPopup(item.id) { it.copy(shortcuts = !it.shortcuts) }
    }
    if (item.folder) Option(Icons.Outlined.Tune, "Folder options") { vm.open(Page.Actions, item.id) }
}

@Composable
fun NamePanel(panel: Panel, item: Entry?) {
    val vm = model
    val host = activity
    val create = panel.page == Page.NewFolder
    val id = panel.id
    if (panel.page == Page.RemoveFolder) {
        Confirm("Delete this folder?", "The apps will stay installed. Its widget stack will be removed.", "Delete", vm::back) {
            vm.setup.popup(id).widgets.forEach { host.widgets.remove(id, it) }
            vm.update { it.withoutFolder(id) }
            vm.home()
        }
        return
    }
    var name by remember { mutableStateOf(item?.title.orEmpty()) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = vm::back,
        title = { Text(if (create) "New folder" else "Rename") },
        text = {
            Column {
                OutlinedTextField(name, { name = it.take(120) }, Modifier.focusRequester(focus),
                    label = { Text("Name") }, singleLine = true)
                if (item != null && !item.folder && item.label.original != name) {
                    TextButton(onClick = { name = item.label.original }) { Text("Reset to " + item.label.original) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.back()
                if (create) {
                    val key = vm.createFolder(name)
                    vm.open(Page.Members, key)
                } else vm.update { s ->
                    s.copy(names = if (item?.folder == false && name.trim() == item.label.original) s.names - id
                        else s.names + (id to name.trim()))
                }
            }) { Text(if (create) "Create" else "Save") }
        },
        dismissButton = { TextButton(onClick = vm::back) { Text("Cancel") } },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
fun NotificationCard(notice: Notice, showSource: Boolean = false) {
    val host = activity
    val dir = directory
    val scheme = MaterialTheme.colorScheme
    val n = notice.item.notification
    var replying by remember { mutableIntStateOf(-1) }
    var response by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(scheme.surfaceVariant, RoundedCornerShape(18.dp))
        .clickable(enabled = n.contentIntent != null) { notice.open(host) }.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val name = if (showSource) dir.apps.firstOrNull { it.pkg == notice.pkg }?.title ?: notice.pkg else notice.title
            Text(name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(notice.item.postTime)), fontSize = 12.sp,
                color = scheme.onSurfaceVariant)
            if (notice.item.isClearable && !notice.item.isOngoing) {
                IconButton(onClick = { notice.snooze(host) }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Snooze, "Snooze one hour", Modifier.size(19.dp))
                }
            }
            if (notice.item.isClearable) IconButton(onClick = notice::dismiss, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Outlined.Close, "Dismiss", Modifier.size(19.dp))
            }
        }
        if (showSource && notice.title.isNotBlank()) Text(notice.title, fontWeight = FontWeight.Medium)
        if (notice.body.isNotBlank()) Text(notice.body, fontSize = 15.sp, lineHeight = 20.sp)
        val actions = n.actions.orEmpty()
        if (actions.isNotEmpty()) FlowRow {
            actions.forEachIndexed { index, action ->
                if (action.actionIntent != null) TextButton(onClick = {
                    if (action.remoteInputs?.any { it.allowFreeFormInput } == true) replying = index
                    else notice.respond(host, action)
                }) { Text(action.title?.toString() ?: "Open") }
            }
        }
        if (replying in actions.indices) {
            val focus = remember { FocusRequester() }
            OutlinedTextField(response, { response = it.take(4000) }, Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("Reply") }, maxLines = 4,
                trailingIcon = {
                    IconButton(enabled = response.isNotBlank(), onClick = {
                        if (notice.respond(host, actions[replying], response)) { response = ""; replying = -1 }
                    }) { Icon(Icons.AutoMirrored.Outlined.Send, "Send reply") }
                },
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
    }
}

@Composable
fun NotificationList(digest: Boolean) {
    val vm = model
    val list = if (digest) LocalDigest.current else LocalNotices.current + LocalDigest.current
    var confirm by remember { mutableStateOf(false) }
    if (confirm) Confirm("Clear summary?", "Dismiss the clearable notifications shown in this summary.", "Clear", { confirm = false }) {
        list.forEach(Notice::dismiss)
        if (vm.behavior.scheduledSummary) vm.options { it.copy(summaryDue = nextSummary(System.currentTimeMillis())) }
        confirm = false
        vm.back()
    }
    LazyColumn(Modifier.fillMaxSize()) {
        if (digest && list.any { it.item.isClearable }) item {
            Option(Icons.Outlined.ClearAll, "Clear summary",
                if (vm.behavior.scheduledSummary) "Start the next six-hour interval." else null) { confirm = true }
        }
        if (list.isEmpty()) item { Hint("No notifications to display.") }
        items(list.size, key = { list[it].key }) { i -> NotificationCard(list[i], true) }
        item { Option(Icons.Outlined.NotificationsNone, "Notification settings") { vm.open(Page.Notifications) } }
        if (!HomeGestures.available) item {
            Option(Icons.Outlined.SwipeDown, "Open the system shade on swipe down", "Enable Home gestures.") { vm.open(Page.Access) }
        }
    }
}

@Composable
fun PinPanel() {
    val vm = model
    val host = activity
    val request = vm.pinRequest
    val title = runCatching {
        if (request?.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT)
            request.shortcutInfo?.shortLabel?.toString()
        else request?.getAppWidgetProviderInfo(host)?.loadLabel(host.packageManager)
    }.getOrNull()
    Text("Add to Home?", style = MaterialTheme.typography.headlineSmall)
    Hint(title ?: "This request is no longer available.")
    if (request != null && title != null) Option(Icons.Outlined.Add, "Add") { host.widgets.pin(request) }
    Option(Icons.Outlined.Close, "Cancel") { vm.back() }
}
