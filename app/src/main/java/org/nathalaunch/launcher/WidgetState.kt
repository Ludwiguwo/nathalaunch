package org.nathalaunch.launcher

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

const val ABOVE_WIDGETS = "above-clock"
const val BELOW_WIDGETS = "below-favorites"
const val WIDGET_LIMIT = 4
val homeWidgetAreas = listOf(ABOVE_WIDGETS, CLOCK_WIDGET, HOME, BELOW_WIDGETS)
val rotationIntervals = listOf(0, 15, 30, 60, 300)

// Count favorites, not pixels or app IDs. A gap survives a rotation or a different number of columns.
private const val GAP = "favorite-gap:"
fun favoriteGap(count: Int) = GAP + count
fun String.gapIndex(): Int? {
    if (!startsWith(GAP)) return null
    return removePrefix(GAP).toIntOrNull()?.takeIf { it in 1..3000 && this == favoriteGap(it) }
}
fun String.isHomeArea() = this in homeWidgetAreas || gapIndex() != null
fun Setup.widgetGaps() = popups.keys.filter { it.gapIndex() != null && popup(it).widgets.isNotEmpty() }
    .sortedBy { it.gapIndex() }
fun Setup.homeAreas() = homeWidgetAreas + widgetGaps()

data class WidgetRef(val owner: String, val id: Int)

data class WidgetDrop(
    val owner: String,
    val before: Int? = null,
    val layout: WidgetLayout? = null,
    val position: Int? = null,
)

fun Setup.firstWidgetSpace(): String? = listOf(HOME, BELOW_WIDGETS, ABOVE_WIDGETS, CLOCK_WIDGET)
    .firstOrNull { canPlace(it, null) }

fun widgetAreaName(id: String) = when (id) {
    ABOVE_WIDGETS -> "Above clock"
    CLOCK_WIDGET -> "In place of clock"
    HOME -> "Below date"
    BELOW_WIDGETS -> "Below favorites"
    else -> id.gapIndex()?.let { "After favorite $it" } ?: "Pop-up widgets"
}

@Serializable
enum class WidgetLayout(val title: String) {
    Adaptive("Auto"), Stack("Stack"), Column("List"), Grid("Grid");

    fun columns(wide: Boolean, pairs: Boolean) = when (this) {
        Adaptive -> if (wide && pairs) 2 else 1
        Grid -> 2
        else -> 1
    }

    val paged get() = this == Stack || this == Adaptive
}

@Serializable
enum class WidgetSurface { Auto, Glass, Tint, Light, Dark, Clear }

@Serializable
enum class WidgetAlign { Start, Center, End }

@Serializable
enum class Builtin(val title: String, val description: String, val height: Int, val minimum: Int) {
    Today("Today", "Time, weather and your next event", 152, 100),
    Clock("World clock", "Analog or digital, in any time zone", 152, 92),
    Weather("Forecast", "Current conditions, hours and days", 190, 108),
    Agenda("Agenda", "Upcoming calendar events", 220, 110),
    Month("Calendar", "A month at a glance", 292, 248),
    Music("Now playing", "Album art and playback controls", 154, 118),
    Device("Device", "Battery, charging and free space", 152, 104),
    Note("Quick note", "A note you can edit right here", 156, 88),
    Checklist("Checklist", "Tasks you can check off on Home", 212, 126),
    Countdown("Countdown", "Days until or since a date", 138, 98),
    Launchpad("App shelf", "Quick access to a group of apps", 156, 96),
    Focus("Focus timer", "Start, pause and reset a session", 150, 114),
}

@Serializable
data class WidgetTask(val text: String, val done: Boolean = false)

/** Android owns positive IDs. Local cards use negative IDs and never go to AppWidgetHost. */
@Serializable
data class WidgetSpec(
    val kind: Builtin? = null,
    val height: Int = kind?.height ?: 156,
    val width: Int = 100,
    val align: WidgetAlign = WidgetAlign.Center,
    val inset: Int = 0,
    val radius: Int = 24,
    val surface: WidgetSurface = WidgetSurface.Auto,
    val opacity: Int = 100,
    val color: Int = 0,
    val title: String = "",
    val zone: String = "",
    val analog: Boolean = false,
    val seconds: Boolean = false,
    val daily: Boolean = false,
    val note: String = "",
    val tasks: List<WidgetTask> = emptyList(),
    val date: Long? = null,
    val apps: List<String> = emptyList(),
    val minutes: Int = 25,
    val endMillis: Long = 0,
    val pausedMillis: Long = 0,
    // Percentage of the free space on the start side. Older layouts use their alignment preset.
    val position: Int? = null,
) {
    val horizontalPosition get() = position ?: align.ordinal * 50
    val heightRange get() = (kind?.minimum ?: 56)..540

    fun normalized() = copy(
        height = height.coerceIn(heightRange), width = width.coerceIn(50, 100),
        position = position?.coerceIn(0, 100),
        inset = inset.coerceIn(0, 24), radius = radius.coerceIn(0, 40),
        opacity = opacity.coerceIn(0, 100), minutes = minutes.coerceIn(1, 120),
        color = if (color == 0) 0 else color or 0xff000000.toInt(),
    )

    // An allowlist, including on import, so backups cannot inject local data or start timers.
    fun template() = WidgetSpec(kind, height, width, align, inset, radius, surface, opacity, color,
        analog = analog, seconds = seconds, daily = daily, minutes = minutes, position = position).normalized()

    fun zoneId(): ZoneId = if (zone.isEmpty()) ZoneId.systemDefault()
        else runCatching { ZoneId.of(zone) }.getOrElse { ZoneId.systemDefault() }

    fun daysFrom(today: LocalDate): Long? = date?.let { ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(it)) }

    val durationMillis get() = minutes * 60_000L

    fun remaining(now: Long): Long = when {
        endMillis > 0 -> (endMillis - now).coerceIn(0, durationMillis)
        pausedMillis > 0 -> pausedMillis
        else -> durationMillis
    }

    fun toggleTimer(now: Long) = if (endMillis > now) copy(endMillis = 0, pausedMillis = remaining(now))
        else copy(endMillis = now + (pausedMillis.takeIf { it > 0 } ?: durationMillis), pausedMillis = 0)

    fun resetTimer() = copy(endMillis = 0, pausedMillis = 0)
}

fun Setup.widget(owner: String, id: Int): WidgetSpec =
    widgetSpecs[id] ?: WidgetSpec(height = popup(owner).widgetHeight).normalized()

fun Setup.changeWidget(id: Int, change: (WidgetSpec) -> WidgetSpec): Setup {
    val owner = popups.entries.firstOrNull { id in it.value.widgets }?.key ?: return this
    val current = widget(owner, id)
    val next = change(current).normalized()
    if (next.kind != current.kind || next == current) return this
    return copy(widgetSpecs = widgetSpecs + (id to next))
}

fun Setup.canPlace(owner: String, replacing: Int?) = if (replacing != null) replacing in popup(owner).widgets
    else popup(owner).widgets.size < WIDGET_LIMIT

fun Setup.nextWidgetId(): Int = generateSequence(-1) { it - 1 }.first { it !in widgetSpecs }

fun Setup.addBuiltin(owner: String, spec: WidgetSpec, replacing: Int? = null): Setup {
    if (spec.kind == null || !canPlace(owner, replacing)) return this
    val id = nextWidgetId()
    return placeWidget(owner, id, spec.height, replacing).let {
        it.copy(widgetSpecs = it.widgetSpecs + (id to spec.normalized()))
    }
}

fun Setup.removeWidget(owner: String, id: Int): Setup {
    if (id !in popup(owner).widgets) return this
    return withPopup(owner) { it.copy(widgets = it.widgets - id) }.copy(widgetSpecs = widgetSpecs - id)
}

fun Setup.moveWidget(owner: String, id: Int, target: String): Setup {
    if (owner == target || id !in popup(owner).widgets || !canPlace(target, null)) return this
    val spec = widget(owner, id)
    return placeWidget(target, id, spec.height).copy(widgetSpecs = widgetSpecs + (id to spec))
}

/** Insert relative to a stable widget ID, even when Android setup returned after a layout change. */
fun Setup.dropWidget(source: WidgetRef, drop: WidgetDrop): Setup {
    val (from, id) = source
    if (id !in popup(from).widgets || (from != drop.owner && !canPlace(drop.owner, null))) return this
    val moved = moveWidget(from, id, drop.owner)
    val placed = moved.withPopup(drop.owner) { target ->
        val rest = target.widgets - id
        val index = rest.indexOf(drop.before).takeIf { it >= 0 } ?: rest.size
        val order = if (drop.before == id) target.widgets else rest.toMutableList().apply { add(index, id) }
        target.copy(widgets = order, layout = drop.layout ?: target.layout)
    }
    return if (drop.position == null) placed else placed.changeWidget(id) { it.copy(position = drop.position) }
}

/** Resize from the original grab, not the last rounded frame. Keep the opposite side fixed. */
fun WidgetSpec.resized(cell: Float, start: Float, end: Float, down: Float): WidgetSpec {
    val height = (height + down.roundToInt()).coerceIn(heightRange)
    if (cell <= 0f || (start == 0f && end == 0f)) return copy(height = height)
    val minimum = minOf(cell, maxOf(112f, cell * .5f))
    val original = (cell * width / 100f).coerceIn(minimum, cell)
    val leading = (cell - original) * horizontalPosition / 100f
    val newStart = (leading + start).coerceIn(0f, (leading + original - minimum).coerceAtLeast(0f))
    val newEnd = (leading + original + end).coerceIn((newStart + minimum).coerceAtMost(cell), cell)
    val percent = ((newEnd - newStart) * 100f / cell).roundToInt().coerceIn(50, 100)
    val space = cell - maxOf(minimum, cell * percent / 100f)
    val offset = if (space <= .01f) null else (newStart * 100f / space).roundToInt().coerceIn(0, 100)
    return copy(height = height, width = percent, position = offset)
}

/** Only suppress repeated header details while a matching card is on the current page. */
fun Setup.headerCards(wide: Boolean, selected: (String) -> Int): Set<Builtin> {
    if (!behavior.avoidRepeats) return emptySet()
    return buildSet {
        for (area in homeAreas()) {
            val p = popup(area)
            val columns = p.layout.columns(wide, behavior.twoWidgets)
            val visible = if (p.layout.paged && p.widgets.size > columns) {
                val index = p.widgets.indexOf(selected(area)).coerceAtLeast(0)
                p.widgets.drop(index / columns * columns).take(columns)
            } else p.widgets
            for (id in visible) {
                val kind = widgetSpecs[id]?.kind ?: continue
                // The date and next event still belong at the top when their card is below favorites.
                if (area != BELOW_WIDGETS && area.gapIndex() == null || kind == Builtin.Music) add(kind)
            }
        }
    }
}

fun LauncherModel.editWidget(id: Int, change: (WidgetSpec) -> WidgetSpec) =
    update { it.changeWidget(id, change) }
