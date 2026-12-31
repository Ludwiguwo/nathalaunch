package org.nathalaunch.launcher

import android.app.Application
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.UserHandle
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class Page {
    Search, Favorites, Settings, Look, Features, Gestures, SearchOptions, Themes,
    Clock, Icons, IconChoice, Wallpaper, Widgets, WidgetList, WidgetPicker, Popup, Actions,
    EditPopup, Members, Name, NewFolder, Hidden, Headphones, Muted, Summaries, Reminders,
    ReminderTime, Notifications, Shade, Agenda, Weather, Button, ChooseAction, Backup, Help,
    Pin, RemoveFolder, Access, Font, PrivateSpace, Calendars, License,
}

data class Panel(val page: Page, val id: String = "", val extra: String = "")

fun Context.message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

class LauncherModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    private val service = checkNotNull(application.getSystemService<LauncherApps>())
    private val mediaIO = Dispatchers.IO.limitedParallelism(1)
    private val json = Archives.json
    var setup by mutableStateOf(runCatching {
        json.decodeFromString<Setup>(prefs.getString("setup", null) ?: "{}")
    }.getOrDefault(Setup()))
        private set
    var usage by mutableStateOf(runCatching {
        json.decodeFromString<Map<String, Frequency>>(prefs.getString("usage", null) ?: "{}")
    }.getOrDefault(emptyMap()))
        private set
    var catalog by mutableStateOf(Catalog())
        private set
    var loaded by mutableStateOf(false)
        private set
    var allApps by mutableStateOf(false)
    var selectedWidget by mutableStateOf<WidgetRef?>(null)
        private set
    var panelStack = mutableStateListOf<Panel>()
        private set
    val current get() = panelStack.lastOrNull()
    var query by mutableStateOf("")
    var resumeTick by mutableIntStateOf(0)
    var homeTick by mutableIntStateOf(0)
    var appListTick by mutableIntStateOf(0)
    var artVersion by mutableIntStateOf(0)
    var pinRequest by mutableStateOf<LauncherApps.PinItemRequest?>(null)
    var defaultHome by mutableStateOf(false)
    var focusedLetter by mutableStateOf<String?>(null)
    var wantsRole by mutableStateOf(false)
    private var reloadJob: Job? = null
    val look get() = setup.look
    val behavior get() = setup.behavior

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh(true)
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh(true)
        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh(true)
        override fun onPackagesAvailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = refresh(true)
        override fun onPackagesUnavailable(names: Array<out String>, user: UserHandle, replacing: Boolean) = refresh(true)
        override fun onShortcutsChanged(pkg: String, shortcuts: MutableList<ShortcutInfo>, user: UserHandle) = refresh(true)
    }

    init {
        service.registerCallback(callback)
        val restored = setup
        FocusAlerts.resume(application, restored)
        if (restored.ready) viewModelScope.launch(mediaIO) { application.themeFiles.discardUnused(restored) }
        refresh()
    }

    fun refresh(debounce: Boolean = false) {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            if (debounce) delay(150)
            val snapshot = withContext(Dispatchers.IO) {
                runCatching { loadCatalog(getApplication()) }.getOrNull()
            }
            if (snapshot != null) {
                catalog = snapshot
                if (debounce) { IconLoader.invalidate(); artVersion++ }
            } else getApplication<Application>().message("Could not load apps. Try opening Home again.")
            loaded = true
        }
    }

    fun concealPrivateApps() {
        reloadJob?.cancel()
        catalog = catalog.copy(
            apps = catalog.apps.filterNot { it.privateSpace },
            profiles = catalog.profiles.map { if (it.privateSpace) it.copy(quiet = true) else it },
        )
        IconLoader.invalidate()
    }

    override fun onCleared() {
        service.unregisterCallback(callback)
    }

    fun update(change: (Setup) -> Setup) {
        val next = change(setup)
        if (next == setup) return
        val previous = setup
        setup = next
        selectedWidget?.let { if (it.id !in next.popup(it.owner).widgets) selectedWidget = null }
        prefs.edit { putString("setup", json.encodeToString(next)) }
        FocusAlerts.sync(getApplication(), previous, next)
    }

    fun saveTheme(name: String) {
        val current = look
        viewModelScope.launch {
            val app = getApplication<Application>()
            val saved = if (current.background == Background.Photo || current.font == FontStyle.Custom) {
                val snapshot = withContext(mediaIO) { runCatching { app.themeFiles.snapshot(current) } }
                snapshot.getOrElse {
                    app.message("Could not save this theme. Check your storage space.")
                    return@launch
                }
            } else current.portable()
            update { previous ->
                if (name in previous.savedThemes) previous else previous.copy(
                    savedThemes = previous.savedThemes + (name to saved),
                    look = if (previous.look == current) saved else previous.look,
                )
            }
        }
    }

    fun appearance(change: (Look) -> Look) = update { it.copy(look = change(it.look).sanitized()) }
    fun options(change: (Behavior) -> Behavior) = update { it.copy(behavior = change(it.behavior)) }
    fun editPopup(id: String, change: (Popup) -> Popup) = update { it.withPopup(id, change) }

    fun open(page: Page, id: String = "", extra: String = "") {
        selectedWidget = null
        if (page == Page.Search) query = extra
        val panel = Panel(page, id, extra)
        if (panel != current && panelStack.size < 20) panelStack.add(panel)
    }

    fun selectWidget(ref: WidgetRef?) {
        if (ref != null) {
            if (!ref.owner.isHomeArea() || ref.id !in setup.popup(ref.owner).widgets) return
            panelStack.clear()
            allApps = false
            focusedLetter = null
            query = ""
        }
        selectedWidget = ref
    }

    fun editArea(owner: String, widgetId: Int? = null) {
        val selected = widgetId?.toString().orEmpty()
        if (current?.page == Page.WidgetList) {
            panelStack[panelStack.lastIndex] = Panel(Page.WidgetList, owner, selected)
        } else open(Page.WidgetList, owner, selected)
    }

    fun back() {
        if (selectedWidget != null) selectedWidget = null
        else if (panelStack.isNotEmpty()) {
            if (current?.page == Page.Pin) pinRequest = null
            panelStack.removeAt(panelStack.lastIndex)
        } else home()
    }

    fun showAllApps() {
        selectedWidget = null
        panelStack.clear()
        allApps = true
        focusedLetter = null
        query = ""
        appListTick++
    }

    fun home() {
        selectedWidget = null
        panelStack.clear()
        pinRequest = null
        allApps = false
        focusedLetter = null
        query = ""
        homeTick++
    }

    fun favorite(item: Entry) {
        if (item.privateSpace) return
        if (item.id !in setup.favorites && !keepShortcut(item)) return
        update { s ->
            val ids = if (item.id !in s.favorites) s.favorites + item.id else s.favorites - item.id
            s.copy(favorites = ids, hidden = s.hidden - item.id)
        }
    }

    fun keepShortcut(item: Entry): Boolean {
        val info = item.shortcut ?: return true
        if (info.isPinned) return true
        val ids = catalog.apps.mapNotNull { it.shortcut }
            .filter { it.isPinned && it.`package` == item.pkg && it.userHandle == info.userHandle }.map { it.id }
        return runCatching {
            service.pinShortcuts(item.pkg, ids + info.id, info.userHandle)
            true
        }.getOrElse {
            getApplication<Application>().message("Set Nathalaunch as Home to pin shortcuts.")
            false
        }
    }

    fun createFolder(title: String): String {
        val id = "folder:" + UUID.randomUUID()
        update { it.copy(
            names = it.names + (id to title.trim().take(120)),
            folders = it.folders + id, favorites = it.favorites + id,
        ) }
        return id
    }

    fun launched(item: Entry) {
        if (item.privateSpace) return
        usage = usage + (item.id to Frequency((usage[item.id]?.count ?: 0) + 1, System.currentTimeMillis()))
        prefs.edit { putString("usage", json.encodeToString(usage)) }
    }

    fun clearHistory() {
        usage = emptyMap()
        prefs.edit { remove("usage") }
    }
}
