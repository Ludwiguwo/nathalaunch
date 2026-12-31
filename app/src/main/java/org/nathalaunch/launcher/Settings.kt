package org.nathalaunch.launcher

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.Shortcut
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsHome() {
    val host = activity
    val vm = model
    Option(Icons.Outlined.Home, "Default Home", if (vm.defaultHome) "Nathalaunch" else "Choose your launcher") {
        host.chooseHome()
    }
    Caption("Home screen")
    Option(Icons.Outlined.StarOutline, "Favorites", "Reorder apps, shortcuts and folders") { vm.open(Page.Favorites) }
    Option(Icons.Outlined.Palette, "Themes", "Choose from ten looks or save your own") { vm.open(Page.Themes) }
    Option(Icons.Outlined.Tune, "Appearance", "Wallpaper, icons, alphabet and fonts") { vm.open(Page.Look) }
    Option(Icons.Outlined.Widgets, "Widgets", "Tap to add or drag a widget onto Home") { vm.open(Page.WidgetPicker) }
    Option(Icons.Outlined.Schedule, "Clock and widgets", "Time, date, calendar and weather") { vm.open(Page.Clock) }
    Option(Icons.Outlined.TouchApp, "Gestures", "Swipes, double tap and quick button") { vm.open(Page.Gestures) }
    Caption("Tools")
    Option(Icons.Outlined.Bolt, "Productivity", "Suggestions, playback and break reminders") { vm.open(Page.Features) }
    Option(Icons.Outlined.Search, "Search", "Contacts, shortcuts and web search") { vm.open(Page.SearchOptions) }
    Option(Icons.Outlined.NotificationsNone, "Notifications", "Previews, replies and summaries") { vm.open(Page.Notifications) }
    Option(Icons.Outlined.VisibilityOff, "Hidden apps") { vm.open(Page.Hidden) }
    Option(Icons.Outlined.SaveAlt, "Backup and restore") { vm.open(Page.Backup) }
    Option(Icons.AutoMirrored.Outlined.HelpOutline, "Help and privacy") { vm.open(Page.Help) }
    Option(Icons.Outlined.Settings, "Android settings") { host.startSafe(Intent(Settings.ACTION_SETTINGS)) }
    Hint("Nathalaunch " + BuildConfig.VERSION_NAME + "  /  GPL-3.0-or-later")
}

@Composable
fun ProductivitySettings() {
    val vm = model
    val b = vm.behavior
    val host = activity
    val access = remember(vm.resumeTick) { NotificationBridge.enabled(host) }
    Option(Icons.Outlined.AutoAwesome, "Suggested apps", "Add frequently opened apps below favorites.", b.suggested) {
        vm.options { it.copy(suggested = !b.suggested) }
    }
    Option(Icons.AutoMirrored.Outlined.Sort, "Sort by use", "Rank apps within each letter by recent launches.", b.usageOrder) {
        vm.options { it.copy(usageOrder = !b.usageOrder) }
    }
    Option(Icons.Outlined.Headphones, "Headphone favorites", "Show selected apps when an audio device connects.") {
        vm.open(Page.Headphones)
    }
    Option(Icons.Outlined.MusicNote, "Media player",
        if (access) "Show playback controls for active sessions." else "Needs Android notification access.",
        access && b.media) {
        if (!access) vm.open(Page.Notifications)
        else vm.options { it.copy(media = !b.media) }
    }
    Option(Icons.Outlined.HourglassEmpty, "Break reminders", "Get reminders during longer app sessions.") {
        vm.open(Page.Reminders)
    }
    Option(Icons.Outlined.RadioButtonChecked, "Quick button") { vm.open(Page.Button) }
    Option(Icons.Outlined.VisibilityOff, "Hidden apps") { vm.open(Page.Hidden) }
    if (directory.profiles.any { it.privateSpace }) {
        Option(Icons.Outlined.Lock, "Private space", "Visibility and profile controls") { vm.open(Page.PrivateSpace) }
    }
    Option(Icons.Outlined.Wallpaper, "Kustom integration",
        "Send the current screen, colors, and whether event and player rows are shown to KLWP and KWGT. " +
            "Use \$br(nathalaunch, screen)\$ in a formula.", b.kustom) {
        vm.options { it.copy(kustom = !it.kustom) }
    }
    Caption("Local activity")
    var confirm by remember { mutableStateOf(false) }
    Option(Icons.Outlined.History, "Clear launch history", "Resets suggestions and recent searches.") { confirm = true }
    if (confirm) Confirm("Clear launch history?", "Your favorites and folders will stay in place.", "Clear",
        { confirm = false }) { vm.clearHistory(); confirm = false }
}

@Composable
fun PrivateSpace() {
    val vm = model
    val host = activity
    val dir = directory
    val profile = dir.profiles.firstOrNull { it.privateSpace }
    if (profile == null) {
        Hint("No private profile available.")
        return
    }
    val hidden = vm.behavior.hidePrivateSpace
    Option(if (profile.quiet) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
        if (profile.quiet) "Unlock private space" else "Lock private space") { host.profileMode(profile) }
    Option(Icons.Outlined.VisibilityOff, "Hide in app list",
        "To find it again, search for private space. Private apps never appear in general search.", hidden) {
        vm.options { it.copy(hidePrivateSpace = !it.hidePrivateSpace) }
    }
    Option(Icons.Outlined.Shield, "Android privacy settings") { host.privateSettings() }
    if (!profile.quiet) {
        Caption("Private apps")
        dir.privateApps.forEach { AppRow(it, inPanel = true) }
    }
}

@Composable
fun GestureSettings() {
    val vm = model
    val b = vm.behavior
    val access = remember(vm.resumeTick) { HomeGestures.available }
    Option(Icons.Outlined.SwipeUp, "Swipe up to search", "A long swipe or pressing Home again opens search.", b.swipeSearch) {
        vm.options { it.copy(swipeSearch = !b.swipeSearch) }
    }
    Option(Icons.Outlined.SwipeDown, "Swipe down for notifications",
        if (access) "Open the Android notification shade." else "Show the local list. Enable Home gestures for the system shade.",
        b.swipeShade) { vm.options { it.copy(swipeShade = !b.swipeShade) } }
    Option(Icons.Outlined.TouchApp, "Double tap to lock", "Double tap either edge of the home screen.", b.doubleTapLock) {
        vm.options { it.copy(doubleTapLock = !b.doubleTapLock) }
        if (!b.doubleTapLock && !access) vm.open(Page.Access)
    }
    Option(Icons.Outlined.Vibration, "Alphabet haptics", checked = b.haptics) { vm.options { it.copy(haptics = !b.haptics) } }
    Option(Icons.Outlined.RadioButtonChecked, "Quick button") { vm.open(Page.Button) }
    Option(Icons.Outlined.Accessibility, "Home gestures", if (access) "Enabled" else "Optional Android accessibility service") {
        vm.open(Page.Access)
    }
}

@Composable
fun AccessPanel() {
    val host = activity
    val vm = model
    Text("Home screen gestures", style = MaterialTheme.typography.headlineSmall)
    Hint("Enable Home screen gestures under Android Accessibility to open the system shade or lock the screen. " +
        "The service runs only these actions when you request them. It does not read the screen or listen to accessibility events.")
    Option(Icons.Outlined.Accessibility, "Open accessibility settings") {
        host.startSafe(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
    Option(Icons.Outlined.Close, "Close") { vm.back() }
}

@Composable
fun actionTitle(value: String) = actionNames[value] ?: directory.entries[value]?.title ?: "App unavailable"

@Composable
fun ButtonSettings() {
    val vm = model
    val b = vm.behavior
    val visible = vm.look.quickButton
    Option(Icons.Outlined.RadioButtonChecked, "Show quick button", "Long press it to return here.", visible) {
        vm.appearance { it.copy(quickButton = !visible) }
    }
    Option(Icons.Outlined.TouchApp, "Tap", actionTitle(b.quickTap)) { vm.open(Page.ChooseAction, "tap") }
    Option(Icons.Outlined.SwipeUp, "Swipe up", actionTitle(b.quickSwipe)) { vm.open(Page.ChooseAction, "swipe") }
}

@Composable
fun SearchSettings() {
    val vm = model
    val host = activity
    val b = vm.behavior
    val canRead = b.contacts && host.can(Manifest.permission.READ_CONTACTS)
    Option(Icons.Outlined.PersonOutline, "Contacts", "Look up contacts on this device.", canRead) {
        if (canRead) vm.options { it.copy(contacts = false) } else host.request(Manifest.permission.READ_CONTACTS)
    }
    Option(Icons.AutoMirrored.Outlined.Shortcut, "App shortcuts", "Requires Nathalaunch as the default Home app.", b.shortcutsInSearch) {
        vm.options { it.copy(shortcutsInSearch = !b.shortcutsInSearch) }
    }
    Option(Icons.Outlined.VisibilityOff, "Include hidden apps", checked = b.hiddenInSearch) {
        vm.options { it.copy(hiddenInSearch = !b.hiddenInSearch) }
    }
    Caption("Web search")
    if (b.web in listOf("DuckDuckGo", "Google", "Bing")) {
        Option(Icons.Outlined.TravelExplore, "Web suggestions",
            "Send what you type to " + b.web + " to suggest searches, including app and contact names.", b.webSuggestions) {
            vm.options { it.copy(webSuggestions = !b.webSuggestions) }
        }
    }
    engines.keys.forEach { name ->
        Option(Icons.Outlined.Language, name, selected = b.web == name) {
            vm.options { it.copy(web = name, webSuggestions = false) }
        }
    }
}

@Composable
fun NotificationSettings() {
    val host = activity
    val vm = model
    val b = vm.behavior
    val allowed = remember(vm.resumeTick) { NotificationBridge.enabled(host) }
    Hint("Android notification access lets Nathalaunch display and dismiss notifications, use reply actions, and control playback. " +
        "Notification text stays in memory on this device.")
    Option(Icons.Outlined.AdminPanelSettings, "Notification access", if (allowed) "Allowed in Android" else "Open Android settings") {
        host.startSafe(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
    if (allowed) {
        Option(Icons.Outlined.NotificationsNone, "Show notifications", checked = b.showNotifications) {
            vm.options { it.copy(showNotifications = !b.showNotifications) }
        }
        Option(Icons.Outlined.ChatBubbleOutline, "Show preview text", checked = b.previews) {
            vm.options { it.copy(previews = !b.previews) }
        }
        Option(Icons.Outlined.NotificationsOff, "Hide notifications for selected apps") { vm.open(Page.Muted) }
        Option(Icons.Outlined.MusicNote, "Media player", checked = b.media) { vm.options { it.copy(media = !b.media) } }
        Caption("Notification summary")
        Hint("Group selected notifications into one row below favorites. Android still delivers the original alerts.")
        Option(Icons.Outlined.Inbox, "Choose apps") { vm.open(Page.Summaries) }
        val now = LocalDaily.current.now
        val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(b.summaryDue))
        Option(Icons.Outlined.Schedule, "Show on Home in batches",
            if (b.scheduledSummary && now < b.summaryDue) "Next summary at $time. You can still read it below."
            else "After clearing a summary, wait about six hours to show the next one.", b.scheduledSummary) {
            vm.options { it.copy(scheduledSummary = !it.scheduledSummary,
                summaryDue = if (it.scheduledSummary) 0 else nextSummary(System.currentTimeMillis())) }
        }
        if (LocalDigest.current.isNotEmpty()) Option(Icons.Outlined.Drafts, "View current summary") {
            vm.open(Page.Shade, "digest")
        }
        Option(Icons.Outlined.NotificationsPaused, "Group silent notifications", checked = b.summarizeSilent) {
            vm.options { it.copy(summarizeSilent = !b.summarizeSilent) }
        }
    }
}

@Composable
fun BackupSettings() {
    val host = activity
    var confirm by remember { mutableStateOf(false) }
    Hint("Save your favorites, folders, names, preferences and theme to a JSON file. It can contain app names and your hidden app list.")
    Option(Icons.Outlined.SaveAlt, "Save backup") { host.files.export(false) }
    Option(Icons.Outlined.Restore, "Restore from file") { confirm = true }
    if (confirm) Confirm("Restore a setup?", "Choosing a valid backup replaces your current layout and settings. " +
        "Save a backup first if you want to keep them.", "Choose file", { confirm = false }) {
        confirm = false
        host.files.choose("restore")
    }
    Caption("Theme files")
    Option(Icons.Outlined.Palette, "Export current theme") { host.files.export(true) }
    Option(Icons.Outlined.FolderOpen, "Load a theme") { host.files.choose("theme") }
    Hint("Files exclude live widget IDs, private widget contents, imported images and fonts, permissions, location, notification contents and launch history. " +
        "Reinstall icon packs and reselect any missing local files on another phone.")
}

@Composable
fun HelpPanel() {
    val vm = model
    val host = activity
    val bird = remember(host) { requireNotNull(host.getDrawable(R.mipmap.ic_launcher)).toBitmap(192, 192) }
    Row(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(bird.asImageBitmap(), null, Modifier.size(52.dp))
        Spacer(Modifier.width(14.dp))
        Text("Nathalaunch", fontSize = 28.sp, lineHeight = 32.sp)
    }
    Caption("Move around")
    Hint("Slide a finger up and down either edge to browse. Tap the star or press Back to return to favorites. " +
        "The dot at the bottom of the alphabet takes you to settings.")
    Hint("Swipe up for search or a calculation. Swipe down to see notifications. Tap the clock for alarms and the date for your agenda.")
    Hint("On a keyboard, type letters to search or press 1 through 9 to open an item by position. " +
        "Tab opens all apps. Esc goes back. Use Ctrl+S for settings and Ctrl+A for the agenda.")
    Caption("Make it yours")
    Hint("Choose a look in Themes. Use Appearance to customize it, then go to Themes > My themes to save your version.")
    Hint("Long press an app to rename, hide or favorite it. Drag the handles in Edit favorites to reorder the list. " +
        "Swipe right on an app to open its shortcuts, notifications, related apps and widgets. Swipe left to clear notifications.")
    Hint("Hold empty space on Home to add a widget. Hold a widget, then drag it to move or pull a handle to resize. Hold the quick button to change its two actions.")
    Caption("Privacy")
    Hint("No account, ads, analytics or paid features. Launch history, favorites and settings are stored on this device. " +
        "Weather sends your chosen place or rounded coordinates to Open-Meteo. Web suggestions send search text to the provider you select.")
    Hint("Android permissions can be removed in system settings. Hiding an app only filters the list. It does not lock the app.")
    Caption("Open source")
    Hint("Nathalaunch " + BuildConfig.VERSION_NAME + " is an independent project licensed under the GNU GPL version 3 or later. " +
        "It is not affiliated with Niagara Launcher. Icons by Material Design. Weather by Open-Meteo. Location names by GeoNames.")
    Option(Icons.Outlined.Code, "Source on GitHub", "Ludwiguwo/nathalaunch") {
        host.startSafe(Intent(Intent.ACTION_VIEW, "https://github.com/Ludwiguwo/nathalaunch".toUri()))
    }
    notices.forEach { (file, title) ->
        Option(Icons.Outlined.Description, title) { vm.open(Page.License, file) }
    }
}

val notices = linkedMapOf(
    "LICENSE" to "GNU General Public License",
    "NOTICES.txt" to "Third-party notices",
    "Apache-2.0.txt" to "Apache License 2.0",
)

@Composable
fun LicensePanel(id: String) {
    val host = activity
    if (id !in notices) return
    val paragraphs = remember(id) { host.assets.open(id).bufferedReader().use { it.readText() }.split("\n\n") }
    SelectionContainer {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(paragraphs.size) { i -> Text(paragraphs[i], fontSize = 14.sp, lineHeight = 20.sp) }
        }
    }
}

@Composable
fun Confirm(title: String, description: String, yes: String, cancel: () -> Unit, accept: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, title = { Text(title) }, text = { Text(description) },
        confirmButton = { TextButton(onClick = accept) { Text(yes) } },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } })
}
