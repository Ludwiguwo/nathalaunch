package org.nathalaunch.launcher

import android.appwidget.AppWidgetProviderInfo
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.roundToInt

data class HomeRow(
    val key: String, val apps: List<Entry> = emptyList(),
    val before: String? = null, val after: String? = null,
)

data class WidgetFrameInfo(val bounds: Rect, val cell: Rect, val layer: GraphicsLayer)
enum class Grip { Left, Right, Bottom, BottomLeft, BottomRight }

sealed interface WidgetSource {
    data class Placed(val ref: WidgetRef, val grip: Grip? = null) : WidgetSource
    data class Preset(val kind: Builtin) : WidgetSource
    data class Provider(val info: AppWidgetProviderInfo) : WidgetSource
}

data class WidgetGrab(val time: Long, val source: WidgetSource, val layer: GraphicsLayer, val immediate: Boolean)
data class WidgetDrag(val source: WidgetSource, val layer: GraphicsLayer, val origin: Offset, val frame: WidgetFrameInfo?) {
    val ref get() = (source as? WidgetSource.Placed)?.ref
}

data class WidgetMarker(
    val drop: WidgetDrop, val y: Float, val label: String, val full: Boolean,
    val target: Rect? = null,
)

/** Transient view coordinates stay in the activity. Only the finished placement goes into Setup. */
class WidgetTouch {
    val frames = mutableStateMapOf<WidgetRef, WidgetFrameInfo>()
    var rows = emptyList<HomeRow>()
    var viewport by mutableStateOf(Rect.Zero)
    var clockBounds by mutableStateOf(Rect.Zero)
    var pending: WidgetGrab? = null
    var captured: WidgetGrab? = null
    var drag by mutableStateOf<WidgetDrag?>(null)
    var point by mutableStateOf(Offset.Zero)
    var resizing by mutableStateOf<WidgetRef?>(null)
    var draft by mutableStateOf<WidgetSpec?>(null)

    fun cancel() {
        pending = null
        captured = null
        drag = null
        resizing = null
        draft = null
    }

    fun spec(setup: Setup, owner: String, id: Int): WidgetSpec =
        draft?.takeIf { resizing == WidgetRef(owner, id) } ?: setup.widget(owner, id)

    fun marker(list: LazyListState, setup: Setup, rtl: Boolean): WidgetMarker? {
        val lift = drag ?: return null
        val source = lift.ref
        val info = list.layoutInfo
        val origin = viewport.top - info.viewportStartOffset
        val y = point.y
        val item = info.visibleItemsInfo.minByOrNull {
            val top = origin + it.offset
            abs(y - y.coerceIn(top, top + it.size))
        } ?: return null
        val row = rows.getOrNull(item.index)?.takeIf { it.key == item.key } ?: return null
        val top = origin + item.offset
        val bottom = top + item.size
        val midpoint = (top + bottom) / 2f
        var line = top
        val owner = when {
            y < top && item.index == 0 -> ABOVE_WIDGETS
            y > bottom && item.index == rows.lastIndex -> { line = bottom; BELOW_WIDGETS }
            row.key == "header" -> when {
                !clockBounds.isEmpty && y in clockBounds.top..clockBounds.bottom -> {
                    line = clockBounds.center.y
                    CLOCK_WIDGET
                }
                y <= top + item.size * .15f -> ABOVE_WIDGETS
                else -> { line = bottom; HOME }
            }
            row.before != null && row.after != null -> if (y < midpoint) row.before else { line = bottom; row.after }
            row.key == "media" -> HOME
            row.key.isHomeArea() -> row.key
            else -> BELOW_WIDGETS
        }
        val area = setup.popup(owner)
        val full = owner != source?.owner && area.widgets.size >= WIDGET_LIMIT
        val closest = frames.filter { (ref, frame) ->
            ref.owner == owner && ref.id in area.widgets && frame.cell.overlaps(viewport)
        }.minByOrNull { (_, frame) ->
            // The edge of a tall card can be nearer the center of the short card next to it.
            val cell = frame.cell
            val nearest = Offset(point.x.coerceIn(cell.left, cell.right), y.coerceIn(cell.top, cell.bottom))
            (nearest - point).getDistanceSquared()
        }
        var label = if (owner.gapIndex() != null) "Between favorites" else widgetAreaName(owner)
        var before: Int? = null
        var layout: WidgetLayout? = null
        var target: Rect? = null
        if (closest != null) {
            val key = closest.key
            val cell = closest.value.cell
            val index = area.widgets.indexOf(key.id)
            val stacked = area.layout.paged && area.widgets.size > 1
            val middle = y in (cell.top + cell.height * .3f)..(cell.bottom - cell.height * .3f)
            val from = source?.let { frames[it]?.cell }
            val pair = source?.owner == owner && source != key && from != null &&
                abs(from.center.y - cell.center.y) < 2f && !from.overlaps(cell)
            if (pair) {
                // In a two-column row, dragging across the other card swaps their positions.
                val forward = area.widgets.indexOf(source.id) < index
                before = area.widgets.getOrNull(if (forward) index + 1 else index)
                target = cell
                line = cell.top
                label = "Swap positions"
            } else if (source == key && y in cell.top..cell.bottom) {
                before = key.id
                line = cell.bottom
            } else if (source?.owner != owner && (stacked || (area.widgets.size == 1 && middle))) {
                target = cell
                line = cell.top
                label = "Add to stack"
                if (area.widgets.size == 1 || !area.layout.paged) layout = WidgetLayout.Stack
            } else {
                val first = if (area.layout == WidgetLayout.Grid && middle) (point.x < cell.center.x) != rtl
                    else y < cell.center.y
                before = area.widgets.getOrNull(if (first) index else index + 1)
                line = if (first) cell.top else cell.bottom
                if (area.widgets.size == 1 && area.layout.paged && source?.owner != owner) layout = WidgetLayout.Column
                if (source?.owner == owner) label = "Reorder"
            }
        }
        val frame = lift.frame
        val position = if (source != null && frame != null && abs(lift.origin.x - point.x) > frame.cell.width * .035f) {
            val cell = closest?.value?.cell ?: frame.cell
            val spec = setup.widget(source.owner, source.id)
            val space = cell.width * (100 - spec.width) / 100f
            if (space > 1f) {
                val left = (point.x - (lift.origin.x - frame.bounds.left) - cell.left).coerceIn(0f, space)
                ((if (rtl) space - left else left) * 100f / space).roundToInt()
            } else null
        } else null
        return WidgetMarker(WidgetDrop(owner, before, layout, position), line,
            if (full) "No room here" else label, full, target)
    }
}

/** Measure the visible clock, including custom clocks, separately from the date and agenda. */
@Composable
fun Modifier.clockDropTarget(): Modifier {
    val touch = activity.widgets.touch
    DisposableEffect(touch) { onDispose { touch.clockBounds = Rect.Zero } }
    return onGloballyPositioned { touch.clockBounds = Rect(it.positionInRoot(), it.size.toSize()) }
}

fun MainActivity.placeWidget(source: WidgetSource, drop: WidgetDrop) {
    val target = drop.owner
    when (source) {
        is WidgetSource.Preset -> widgets.addBuiltin(target, source.kind, null, drop)
        is WidgetSource.Provider -> widgets.add(target, source.info, null, drop)
        is WidgetSource.Placed -> {
            val ref = source.ref
            vm.update { it.dropWidget(ref, drop) }
            if (ref.id in vm.setup.popup(target).widgets) {
                if (target != ref.owner && widgets.selected(ref.owner) == ref.id) widgets.select(ref.owner, 0)
                widgets.select(target, ref.id)
                vm.selectWidget(WidgetRef(target, ref.id))
            }
        }
    }
}

/** Record the real card once per draw. The drag can show it without creating a second AppWidgetHostView. */
@Composable
fun Modifier.widgetSource(source: WidgetSource): Modifier {
    val controller = activity.widgets
    val touch = controller.touch
    val ref = (source as? WidgetSource.Placed)?.ref
    val layer = rememberGraphicsLayer()
    if (ref != null) {
        DisposableEffect(touch, ref, layer) {
            onDispose { if (touch.frames[ref]?.layer === layer) touch.frames.remove(ref) }
        }
    }
    val measured = if (ref == null) this else onGloballyPositioned {
        val cell = it.parentLayoutCoordinates ?: return@onGloballyPositioned
        touch.frames[ref] = WidgetFrameInfo(Rect(it.positionInRoot(), it.size.toSize()),
            Rect(cell.positionInRoot(), cell.size.toSize()), layer)
    }
    return measured.drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }.grabWidget(controller, source, layer, immediate = false)
}

fun Modifier.grabWidget(controller: WidgetController, source: WidgetSource, layer: GraphicsLayer, immediate: Boolean) =
    pointerInput(controller, source, layer, immediate) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            controller.lastTouch = down.uptimeMillis
            controller.touch.pending = WidgetGrab(down.uptimeMillis, source, layer, immediate)
        }
    }

/**
 * The root keeps the pointer even if the original card scrolls out of composition. Watch the
 * first down after the child has identified itself, then take over before any child clicks on up.
 */
@Composable
fun Modifier.watchWidgetDrag(home: LazyListState): Modifier {
    val host = activity
    val vm = model
    val touch = host.widgets.touch
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return pointerInput(host, home, rtl) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            val grab = touch.pending?.takeIf { it.time == down.uptimeMillis }
            touch.pending = null
            val empty = grab == null && !down.isConsumed && vm.current == null && vm.setup.ready &&
                !vm.allApps && vm.selectedWidget == null && touch.viewport.contains(down.position)
            if (grab == null && !empty) return@awaitEachGesture
            if (grab?.immediate != true) {
                val finished = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                        if (!change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                    true
                }
                if (finished != null) return@awaitEachGesture
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
            if (grab == null) {
                if (vm.current == null && vm.selectedWidget == null) vm.open(Page.WidgetPicker)
                return@awaitEachGesture
            }
            val placed = grab.source as? WidgetSource.Placed
            val ref = placed?.ref
            val frame = ref?.let { touch.frames[it] }
            val spec = ref?.let { vm.setup.widget(it.owner, it.id) }
            val grip = placed?.grip
            if (ref != null) {
                if (frame == null || vm.current != null || ref.id !in vm.setup.popup(ref.owner).widgets) return@awaitEachGesture
                vm.selectWidget(ref)
            } else {
                if (vm.current?.page != Page.WidgetPicker) return@awaitEachGesture
                keyboard?.hide()
                vm.allApps = false
            }
            val lift = WidgetDrag(grab.source, grab.layer, down.position, frame)
            touch.captured = grab
            touch.point = down.position
            if (grip != null) touch.resizing = ref
            else if (ref == null) touch.drag = lift
            var moved = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull() ?: break
                    if (change.id != down.id || (!change.pressed && change.isConsumed)) break
                    change.consume()
                    // Back, Home or an activity transition can cancel while the finger is still down.
                    // Drain the rest of that gesture so its final up cannot click or start a new drag.
                    if (touch.captured !== grab || (ref != null && vm.selectedWidget != ref) ||
                        (ref == null && vm.current?.page != Page.WidgetPicker)) {
                        if (!change.pressed) break
                        continue
                    }
                    val delta = change.position - down.position
                    if (!moved && delta.getDistance() > viewConfiguration.touchSlop) {
                        moved = true
                        if (grip == null) touch.drag = lift
                    }
                    if (moved) {
                        touch.point = change.position
                        if (grip != null && frame != null && spec != null && touch.resizing == ref) {
                            val left = if (grip == Grip.Left || grip == Grip.BottomLeft) delta.x / density else 0f
                            val right = if (grip == Grip.Right || grip == Grip.BottomRight) delta.x / density else 0f
                            val bottom = if (grip == Grip.Left || grip == Grip.Right) 0f else delta.y / density
                            touch.draft = spec.resized(frame.cell.width / density,
                                if (rtl) -right else left, if (rtl) -left else right, bottom)
                        }
                    }
                    if (!change.pressed) {
                        val resized = touch.draft
                        if (resized != null && ref != null && touch.resizing == ref) {
                            vm.editWidget(ref.id) { it.copy(width = resized.width, height = resized.height, position = resized.position) }
                        } else if (touch.drag === lift && change.position in touch.viewport) {
                            val marker = touch.marker(home, vm.setup, rtl)
                            if (marker != null && !marker.full) host.placeWidget(grab.source, marker.drop)
                            else if (marker?.full == true) host.message("This area is full.")
                        } else if (!moved && grab.immediate && grip == null) vm.selectWidget(null)
                        break
                    }
                }
            } finally { touch.cancel() }
        }
    }
}
