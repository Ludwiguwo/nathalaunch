package org.nathalaunch.launcher

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
private fun Panel.title(dir: Directory) = when (page) {
    Page.Settings -> "Nathalaunch settings"
    Page.Look -> "Appearance"
    Page.Features -> "Productivity"
    Page.Gestures -> "Gestures"
    Page.SearchOptions -> "Search"
    Page.Themes -> "Themes"
    Page.Clock -> "Clock and widgets"
    Page.Icons -> "App icons"
    Page.IconChoice -> "Change icon"
    Page.Wallpaper -> "Wallpaper"
    Page.Widgets -> "Manage widgets"
    Page.WidgetList -> if (id.isHomeArea()) {
        model.setup.popup(id).widgets.singleOrNull()?.let { widgetLabel(id, it) } ?: widgetAreaName(id)
    } else dir.entries[id]?.title ?: widgetAreaName(id)
    Page.WidgetPicker -> if (extra.isEmpty()) "Add a widget" else "Replace widget"
    Page.EditPopup -> "Edit pop-up"
    Page.Members -> "Pop-up contents"
    Page.Hidden -> "Hidden apps"
    Page.Headphones -> "Headphone favorites"
    Page.Muted -> "Hide notifications"
    Page.Summaries -> "Notification summary"
    Page.Reminders -> "Break reminders"
    Page.Notifications -> "Notifications"
    Page.Shade -> if (id == "digest") "Notification summary" else "Notifications"
    Page.Agenda -> "Agenda"
    Page.Weather -> "Weather"
    Page.Button -> "Quick button"
    Page.ChooseAction -> when (id) {
        "clock" -> "Tap clock"
        "date" -> "Tap date"
        "swipe" -> "Swipe up on button"
        else -> "Tap button"
    }
    Page.Backup -> "Backup and restore"
    Page.Help -> "Using Nathalaunch"
    Page.Access -> "Home screen gestures"
    Page.Font -> "Fonts"
    Page.PrivateSpace -> "Private space"
    Page.Calendars -> "Filter calendar events"
    Page.License -> notices[id] ?: "License"
    else -> dir.entries[id]?.title ?: "Nathalaunch"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanelHost(panel: Panel) {
    val vm = model
    val dir = directory
    val page = panel.page
    val id = panel.id
    val item = dir.entries[id]
    when (page) {
        Page.Search -> SearchPane()
        Page.Favorites -> FavoriteEditor()
        Page.Actions, Page.Popup, Page.EditPopup, Page.Pin, Page.ReminderTime, Page.Access -> {
            ModalBottomSheet(onDismissRequest = vm::back,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
                    .padding(start = 22.dp, end = 22.dp, bottom = 26.dp)) {
                    when {
                        page == Page.Pin -> PinPanel()
                        page == Page.Access -> AccessPanel()
                        item == null -> Hint("This app is unavailable.")
                        page == Page.Actions -> ActionsPanel(item)
                        page == Page.EditPopup -> EditPopupPanel(item)
                        page == Page.ReminderTime -> ReminderTimePanel(item)
                        else -> PopupPanel(item)
                    }
                }
            }
        }
        Page.Name, Page.NewFolder, Page.RemoveFolder -> NamePanel(panel, item)
        else -> Surface(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} },
            color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(),
                contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 680.dp).fillMaxHeight().padding(horizontal = 12.dp)) {
                    Header(panel.title(dir), vm::back) {
                        if (page == Page.WidgetPicker && id.isEmpty()) {
                            IconButton(onClick = { vm.open(Page.Widgets) }) {
                                Icon(Icons.Outlined.Tune, "Manage widgets")
                            }
                        }
                    }
                    when (page) {
                        Page.Hidden, Page.Headphones, Page.Muted, Page.Summaries, Page.Reminders,
                        Page.Members, Page.ChooseAction -> ItemPicker(panel)
                        Page.IconChoice -> if (item != null) ChooseIcon(item) else Hint("App unavailable")
                        Page.Themes -> ThemeSettings()
                        Page.WidgetPicker -> WidgetPicker(id, panel.extra.toIntOrNull())
                        Page.WidgetList -> WidgetSettings(id, panel.extra.toIntOrNull())
                        Page.Shade -> NotificationList(id == "digest")
                        Page.License -> LicensePanel(id)
                        else -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 48.dp)) {
                            when (page) {
                                Page.Settings -> SettingsHome()
                                Page.PrivateSpace -> PrivateSpace()
                                Page.Calendars -> CalendarSettings()
                                Page.Look -> AppearanceSettings()
                                Page.Gestures -> GestureSettings()
                                Page.Clock -> ClockSettings()
                                Page.Button -> ButtonSettings()
                                Page.Wallpaper -> WallpaperSettings()
                                Page.Font -> FontSettings()
                                Page.Icons -> IconSettings()
                                Page.Features -> ProductivitySettings()
                                Page.SearchOptions -> SearchSettings()
                                Page.Notifications -> NotificationSettings()
                                Page.Weather -> WeatherSettings()
                                Page.Agenda -> AgendaPanel()
                                Page.Backup -> BackupSettings()
                                Page.Help -> HelpPanel()
                                Page.Widgets -> WidgetOverview()
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}
