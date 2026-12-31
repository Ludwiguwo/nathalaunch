package org.nathalaunch.launcher

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val HOME = "home"
const val CLOCK_WIDGET = "clock-widget"
const val SEARCH = "search"
const val SETTINGS = "settings"
const val ALL_APPS = "all"
const val AGENDA = "agenda"
const val SHADE = "shade"
const val LOCK = "lock"
const val NONE = "none"

@Serializable
enum class Background { Coast, Dusk, Pine, Ink, Paper, System, Photo, Sparrow, Orbit, Porcelain, Aurora, Bloom }

@Serializable
enum class ClockStyle { Light, Bold, Classic, Digital, Stacked, Hidden }

@Serializable
enum class IconStyle { Original, Themed, Symbols, Letters, Dots, Colors, Hidden }

@Serializable
enum class LetterSide { Right, Left, Invisible }

@Serializable
enum class FontStyle { System, Rounded, Serif, Mono, Condensed, Custom }

@Serializable
data class Look(
    val background: Background = Background.Coast,
    val lightText: Boolean = true,
    val accent: Int = 0,
    val dim: Int = 0,
    val blur: Int = 0,
    val font: FontStyle = FontStyle.System,
    val fontSize: Int = 18,
    val clock: ClockStyle = ClockStyle.Light,
    val clockSize: Int = 54,
    val format: String = "System",
    val showDate: Boolean = true,
    val battery: Boolean = false,
    val topSpace: Int = 14,
    val icons: IconStyle = IconStyle.Original,
    val iconSize: Int = 40,
    val pack: String = "",
    val matchIcons: Boolean = true,
    val rowHeight: Int = 58,
    val labels: Boolean = true,
    val statusBar: Boolean = true,
    val alphabet: LetterSide = LetterSide.Right,
    val quickButton: Boolean = true,
    val photoId: String = "",
    val fontId: String = "",
) {
    fun portable() = copy(photoId = "", fontId = "")

    fun sanitized() = copy(
        dim = dim.coerceIn(0, 85), blur = blur.coerceIn(0, 40),
        fontSize = fontSize.coerceIn(13, 26), clockSize = clockSize.coerceIn(32, 90),
        topSpace = topSpace.coerceIn(0, 70), iconSize = iconSize.coerceIn(24, 60),
        rowHeight = rowHeight.coerceIn(48, 86), pack = pack.take(250),
        labels = labels || icons == IconStyle.Hidden,
    )
}

@Serializable
data class Place(val name: String, val latitude: Double, val longitude: Double)

@Serializable
data class Behavior(
    val haptics: Boolean = true,
    val usageOrder: Boolean = true,
    val suggested: Boolean = true,
    val swipeSearch: Boolean = true,
    val swipeShade: Boolean = true,
    val doubleTapLock: Boolean = false,
    val quickTap: String = SEARCH,
    val quickSwipe: String = SETTINGS,
    val clockTap: String = "alarms",
    val dateTap: String = AGENDA,
    val showNotifications: Boolean = true,
    val previews: Boolean = true,
    val media: Boolean = true,
    val events: Boolean = false,
    val excludedCalendars: Set<Long> = emptySet(),
    val allDayEvents: Boolean = true,
    val contacts: Boolean = false,
    val hiddenInSearch: Boolean = true,
    val hidePrivateSpace: Boolean = false,
    val shortcutsInSearch: Boolean = true,
    val web: String = "DuckDuckGo",
    val webSuggestions: Boolean = false,
    val weather: Place? = null,
    val fahrenheit: Boolean = false,
    val twoWidgets: Boolean = true,
    val avoidRepeats: Boolean = true,
    val kustom: Boolean = false,
    val summarizeSilent: Boolean = false,
    val scheduledSummary: Boolean = false,
    val summaryDue: Long = 0L,
)

@Serializable
data class Popup(
    val members: List<String> = emptyList(),
    val shortcuts: Boolean = true,
    val widgets: List<Int> = emptyList(),
    val widgetHeight: Int = 156,
    val layout: WidgetLayout = WidgetLayout.Adaptive,
    val rotateSeconds: Int = 0,
    val indicators: Boolean = true,
)

@Serializable
data class Setup(
    val ready: Boolean = false,
    val favorites: List<String> = emptyList(),
    val names: Map<String, String> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    val noSuggest: Set<String> = emptySet(),
    val headphones: Set<String> = emptySet(),
    val muted: Set<String> = emptySet(),
    val summaries: Set<String> = emptySet(),
    val folders: Set<String> = emptySet(),
    val listFolders: Set<String> = emptySet(),
    val popups: Map<String, Popup> = emptyMap(),
    val widgetSpecs: Map<Int, WidgetSpec> = emptyMap(),
    val customIcons: Map<String, String> = emptyMap(),
    val reminders: Map<String, Int> = emptyMap(),
    val look: Look = Look(),
    val savedThemes: Map<String, Look> = emptyMap(),
    val behavior: Behavior = Behavior(),
) {
    fun popup(id: String) = popups[id] ?: Popup()

    fun withPopup(id: String, change: (Popup) -> Popup): Setup =
        copy(popups = popups + (id to change(popup(id))))

    /** Android can recycle widget IDs after losing a binding. Only one owner may display the new view. */
    fun placeWidget(owner: String, id: Int, suggestedHeight: Int, replacing: Int? = null): Setup {
        val target = popup(owner)
        if (id == 0 || id == replacing || (replacing != null && replacing !in target.widgets)) return this
        if (replacing == null && (id in target.widgets || target.widgets.size >= WIDGET_LIMIT)) return this
        val widgets = if (replacing in target.widgets) target.widgets.map { if (it == replacing) id else it }
            else target.widgets + id
        val updated = target.copy(widgets = widgets.distinct(),
            widgetHeight = if (target.widgets.isEmpty()) suggestedHeight else target.widgetHeight)
        val other = popups.mapValues { (_, popup) ->
            if (id in popup.widgets) popup.copy(widgets = popup.widgets - id) else popup
        }
        val spec = WidgetSpec(height = suggestedHeight).normalized()
        val retained = if (replacing == null) widgetSpecs else widgetSpecs - replacing
        return copy(popups = other + (owner to updated), widgetSpecs = retained + (id to spec))
    }

    /** Move a live Android widget between the stack and clock slot without rebinding it. */
    fun useAsClock(id: Int?): Setup {
        val stack = popup(HOME)
        val clock = popup(CLOCK_WIDGET)
        if (id == null) {
            if (clock.widgets.isEmpty() || stack.widgets.size + clock.widgets.size > WIDGET_LIMIT) return this
            return copy(widgetSpecs = widgetSpecs + clock.widgets.associateWith { widget(CLOCK_WIDGET, it) })
                .withPopup(HOME) { it.copy(widgets = clock.widgets + it.widgets,
                widgetHeight = if (it.widgets.isEmpty()) clock.widgetHeight else it.widgetHeight) }
                .withPopup(CLOCK_WIDGET) { Popup() }
        }
        if (id !in stack.widgets || clock.widgets.size > 1) return this
        val updated = stack.widgets.flatMap { if (it == id) clock.widgets else listOf(it) }
        val sizes = clock.widgets.associateWith { widget(CLOCK_WIDGET, it) } + (id to widget(HOME, id))
        return copy(widgetSpecs = widgetSpecs + sizes).withPopup(HOME) { it.copy(widgets = updated) }
            .withPopup(CLOCK_WIDGET) { Popup(widgets = listOf(id), widgetHeight = stack.widgetHeight) }
    }

    fun withoutFolder(id: String) = copy(
        favorites = favorites - id, folders = folders - id, listFolders = listFolders - id,
        names = names - id, popups = popups - id, hidden = hidden - id,
        widgetSpecs = widgetSpecs - popup(id).widgets.toSet(),
        behavior = behavior.copy(
            quickTap = if (behavior.quickTap == id) SEARCH else behavior.quickTap,
            quickSwipe = if (behavior.quickSwipe == id) SETTINGS else behavior.quickSwipe,
            clockTap = if (behavior.clockTap == id) "alarms" else behavior.clockTap,
            dateTap = if (behavior.dateTap == id) AGENDA else behavior.dateTap,
        ),
    )
}

@Serializable
data class Frequency(val count: Int, val lastUse: Long) {
    // Recency breaks ties and slowly lets new habits displace old ones.
    fun score(now: Long): Double = count / (1.0 + (now - lastUse).coerceAtLeast(0) / 604800000.0)
}

fun <T> Collection<T>.toggle(item: T) = if (item in this) toSet() - item else toSet() + item

fun <T> List<T>.move(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** Schedule the next summary at the nearest full local hour, roughly six hours from now. */
fun nextSummary(now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long {
    val clock = java.time.Instant.ofEpochMilli(now).atZone(zone).plusMinutes(390)
    return clock.withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli()
}

@Serializable
data class Archive(
    val version: Int = 1, val setup: Setup? = null, val theme: Look? = null,
    val widgetTemplates: Map<String, List<WidgetSpec>> = emptyMap(),
)

object Archives {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    const val MAX_BYTES = 2 * 1024 * 1024

    fun encode(setup: Setup, themeOnly: Boolean): String {
        val data = if (themeOnly) Archive(theme = setup.look.portable()) else {
            // Widget IDs are local capabilities. A file must never bind them to a new owner.
            val safe = setup.copy(
                look = setup.look.portable(),
                savedThemes = setup.savedThemes.mapValues { it.value.portable() },
                popups = setup.popups.mapValues { it.value.copy(widgets = emptyList()) },
                widgetSpecs = emptyMap(),
                behavior = setup.behavior.copy(weather = null, excludedCalendars = emptySet()),
            )
            val templates = setup.homeAreas().associateWith { owner ->
                setup.popup(owner).widgets.filter { it < 0 }.mapNotNull { setup.widgetSpecs[it]?.template() }
            }.filterValues { it.isNotEmpty() }
            Archive(setup = safe, widgetTemplates = templates)
        }
        return json.encodeToString(data)
    }

    fun restore(text: String, current: Setup): Setup {
        require(text.length <= MAX_BYTES)
        val data = json.decodeFromString<Archive>(text)
        require(data.version == 1 && (data.theme == null) != (data.setup == null))
        data.theme?.let { return current.copy(look = it.portable().sanitized()) }
        val s = requireNotNull(data.setup)
        require(s.folders.size <= 500 && s.folders.all { it.startsWith("folder:") })
        require(s.names.values.all { it.isNotBlank() && it.length <= 120 })
        require(s.favorites.size <= 3000 && s.popups.size <= 3000)
        require(s.savedThemes.keys.all { it.isNotBlank() && it.length <= 60 })
        val popups = s.popups.mapValues { (id, p) ->
            p.copy(
                members = p.members.distinct().filter { it !in s.folders && it != id },
                widgets = current.popup(id).widgets,
                widgetHeight = current.popup(id).takeIf { it.widgets.isNotEmpty() }?.widgetHeight
                    ?: p.widgetHeight.coerceIn(72, 420),
                rotateSeconds = p.rotateSeconds.takeIf { it in rotationIntervals } ?: 0,
            )
        }.toMutableMap()
        // Keep live widget assignments on this device when the backup has no such entry.
        current.popups.forEach { (id, p) ->
            if (p.widgets.isNotEmpty() && id !in popups) popups[id] = p.copy(members = emptyList())
        }
        var restored = s.copy(
            widgetSpecs = current.widgetSpecs,
            ready = true, look = s.look.portable().sanitized(), favorites = s.favorites.distinct(),
            savedThemes = s.savedThemes.mapValues { it.value.portable().sanitized() },
            popups = popups, listFolders = s.listFolders.intersect(s.folders),
            reminders = s.reminders.filterValues { it in 1..180 },
            // Loading a file never opts someone into data access or network suggestions.
            behavior = s.behavior.copy(
                contacts = current.behavior.contacts, events = current.behavior.events,
                excludedCalendars = current.behavior.excludedCalendars,
                hidePrivateSpace = current.behavior.hidePrivateSpace, kustom = current.behavior.kustom,
                weather = current.behavior.weather,
                webSuggestions = current.behavior.webSuggestions && current.behavior.web == s.behavior.web,
                showNotifications = current.behavior.showNotifications, media = current.behavior.media,
                previews = current.behavior.previews,
                summarizeSilent = current.behavior.summarizeSilent,
                scheduledSummary = current.behavior.scheduledSummary,
                summaryDue = current.behavior.summaryDue,
            ),
            summaries = current.summaries,
        )
        for (area in data.widgetTemplates.keys) {
            if (!area.isHomeArea() || current.popup(area).widgets.isNotEmpty()) continue
            for (spec in data.widgetTemplates[area].orEmpty().take(WIDGET_LIMIT)) {
                restored = restored.addBuiltin(area, spec.template())
            }
        }
        return restored
    }
}
