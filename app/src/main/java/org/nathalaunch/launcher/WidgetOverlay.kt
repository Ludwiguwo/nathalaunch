package org.nathalaunch.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun HomeWidgetOverlay(home: LazyListState) {
    val vm = model
    val touch = activity.widgets.touch
    val selected = vm.selectedWidget
    val drag = touch.drag
    if (selected == null && drag == null) return
    val density = LocalDensity.current
    val viewport = touch.viewport
    if (viewport.isEmpty) return
    val resizing = touch.resizing != null
    // A paged widget, a drop after a long list, or a new tall card may be outside the viewport.
    LaunchedEffect(selected, drag, resizing, viewport) {
        if (selected == null || drag != null || resizing || viewport.isEmpty) return@LaunchedEffect
        withFrameNanos { }
        val key = if (selected.owner == CLOCK_WIDGET) "header" else selected.owner
        val index = touch.rows.indexOfFirst { it.key == key }
        val margin = with(density) { 28.dp.toPx() }
        if (touch.frames[selected] == null && index >= 0) home.scrollToItem(index)
        withFrameNanos { }
        val rect = touch.frames[selected]?.bounds ?: return@LaunchedEffect
        val shift = when {
            rect.top < viewport.top + margin || rect.height > viewport.height - margin * 2 ->
                rect.top - viewport.top - margin
            rect.bottom > viewport.bottom - margin -> rect.bottom - viewport.bottom + margin
            else -> 0f
        }
        if (shift != 0f) home.scrollBy(shift)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        if (drag != null) {
            WidgetInFlight(drag, home, touch)
        } else if (selected != null) {
            Box(Modifier.fillMaxSize().pointerInput(selected) {
                detectTapGestures { vm.selectWidget(null) }
            })
            val frame = touch.frames[selected]
            if (frame != null) WidgetSelection(selected, frame, viewport, resizing)
        }
    }
}

private fun Modifier.at(x: Float, y: Float) = absoluteOffset { IntOffset(x.roundToInt(), y.roundToInt()) }

@Composable
private fun WidgetSelection(ref: WidgetRef, frame: WidgetFrameInfo, viewport: Rect, resizing: Boolean) {
    val vm = model
    val controller = activity.widgets
    val spec = controller.touch.spec(vm.setup, ref.owner, ref.id)
    val color = accent
    val contrast = MaterialTheme.colorScheme.onPrimary
    val density = LocalDensity.current
    val bounds = frame.bounds
    val label = widgetLabel(ref.owner, ref.id)
    val shape = RoundedCornerShape((spec.radius + 5).dp)
    var removing by rememberSaveable(ref) { mutableStateOf(false) }
    with(density) {
        val pad = 5.dp.toPx()
        val r = bounds.inflate(pad)
        Box(Modifier.fillMaxSize().drawBehind {
            val mask = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addRoundRect(RoundRect(r, CornerRadius((spec.radius + 5).dp.toPx())))
            }
            drawPath(mask, Color.Black.copy(alpha = .31f))
        })
        Box(Modifier.at(r.left, r.top).requiredSize(r.width.toDp(), r.height.toDp())
            .grabWidget(controller, WidgetSource.Placed(ref), frame.layer, immediate = true)
            .border(2.dp, color, shape)
            .border(3.dp, contrast.copy(.7f), shape)
            .clearAndSetSemantics {
                contentDescription = "Move $label"
                onClick("Edit widget") { vm.editArea(ref.owner, ref.id); true }
                customActions = listOf(CustomAccessibilityAction("Move widget") {
                    vm.editArea(ref.owner, ref.id)
                    true
                })
            })
        val bottom = min(r.bottom, viewport.bottom - 12.dp.toPx())
        val center = (maxOf(r.top, viewport.top) + bottom) / 2f
        @Composable fun handle(grip: Grip, x: Float, y: Float, description: String) {
            val hit = 44.dp
            val radius = hit.toPx() / 2
            val corner = grip == Grip.BottomRight || grip == Grip.BottomLeft
            Box(Modifier.at(x - radius, y - radius).size(hit)
                .grabWidget(controller, WidgetSource.Placed(ref, grip), frame.layer, immediate = true)
                .semantics {
                    contentDescription = description
                    if (!corner) {
                        val vertical = grip == Grip.Bottom
                        val limits = if (vertical) spec.heightRange else 50..100
                        val value = if (vertical) spec.height else spec.width
                        progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), limits.first.toFloat()..limits.last.toFloat())
                        setProgress { requested ->
                            val n = requested.roundToInt().coerceIn(limits)
                            vm.editWidget(ref.id) { if (vertical) it.copy(height = n) else it.copy(width = n) }
                            true
                        }
                    }
                }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(if (corner) 11.dp else 15.dp).background(color, CircleShape)
                    .border(2.dp, contrast, CircleShape))
            }
        }
        handle(Grip.Left, r.left, center, "Resize from left")
        handle(Grip.Right, r.right, center, "Resize from right")
        handle(Grip.Bottom, r.center.x, bottom, "Resize height")
        if (r.width >= 148.dp.toPx() && bottom - r.top >= 94.dp.toPx()) {
            val inset = (spec.radius + 5).dp.toPx() * .29f
            handle(Grip.BottomLeft, r.left + inset, bottom - inset, "Resize bottom left")
            handle(Grip.BottomRight, r.right - inset, bottom - inset, "Resize bottom right")
        }
        if (!resizing) {
            val width = minOf(viewport.width - 16.dp.toPx(), 244.dp.toPx()).coerceAtLeast(1f)
            val left = (r.center.x - width / 2).coerceIn(viewport.left, viewport.right - width)
            val h = 56.dp.toPx()
            val above = r.top - h - 15.dp.toPx()
            val below = bottom + 20.dp.toPx()
            val y = when {
                above >= viewport.top + 4.dp.toPx() -> above
                below + h <= viewport.bottom -> below
                // Keep the bottom resize handles clear even with a full-height widget.
                else -> viewport.top + 4.dp.toPx()
            }
            Surface(Modifier.at(left, y).width(width.toDp()).height(56.dp), shape = CircleShape,
                color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
                Row(Modifier.padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconButton(onClick = {
                        val target = ref.owner.takeIf { vm.setup.canPlace(it, null) }.orEmpty()
                        vm.open(Page.WidgetPicker, target)
                    }) { Icon(Icons.Outlined.Add, "Add a widget") }
                    IconButton(onClick = { vm.editArea(ref.owner, ref.id) }) { Icon(Icons.Outlined.Tune, "Edit widget") }
                    IconButton(onClick = { removing = true }) {
                        Icon(Icons.Outlined.DeleteOutline, "Remove widget", tint = MaterialTheme.colorScheme.error)
                    }
                    Button(onClick = { vm.selectWidget(null) }, contentPadding = PaddingValues(horizontal = 16.dp)) {
                        Text("Done", maxLines = 1)
                    }
                }
            }
        }
    }
    if (removing) Confirm("Remove widget?", "Its settings and contents will be deleted from this launcher.",
        "Remove", { removing = false }) {
        removing = false
        controller.remove(ref.owner, ref.id)
    }
}

@Composable
private fun WidgetInFlight(lift: WidgetDrag, home: LazyListState, touch: WidgetTouch) {
    val vm = model
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val viewport = touch.viewport
    val preview by produceState<ImageBitmap?>(null, lift) {
        value = runCatching { lift.layer.toImageBitmap() }.getOrNull()
    }
    val point = touch.point
    val edge = min(with(density) { 60.dp.toPx() }, viewport.height / 3)
    val direction = when {
        point.y < viewport.top + edge && home.canScrollBackward -> -1
        point.y > viewport.bottom - edge && home.canScrollForward -> 1
        else -> 0
    }
    LaunchedEffect(lift, viewport, direction) {
        if (direction == 0) return@LaunchedEffect
        val speed = with(density) { 760.dp.toPx() }
        var previous = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val distance = if (direction < 0) touch.point.y - viewport.top else viewport.bottom - touch.point.y
            val amount = (1f - distance / edge).coerceIn(0f, 1f)
            if (amount <= 0f || home.scrollBy(speed * amount * direction *
                ((now - previous) / 1_000_000_000f).coerceIn(0f, .05f)) == 0f) break
            previous = now
        }
    }
    val marker = touch.marker(home, vm.setup, rtl) ?: return
    val scheme = MaterialTheme.colorScheme
    val color = if (marker.full) scheme.error else scheme.primary
    with(density) {
        val pad = min(22.dp.toPx(), min(viewport.width, viewport.height) / 3)
        val y = marker.y.coerceIn(viewport.top + pad, viewport.bottom - pad)
        val target = marker.target
        if (target == null) {
            Box(Modifier.at(viewport.left + pad, y - 1.dp.toPx()).width((viewport.width - 2 * pad).toDp())
                .height(3.dp).background(color, CircleShape))
        } else {
            val outline = target.inflate(3.dp.toPx())
            Box(Modifier.at(outline.left, outline.top).requiredSize(outline.width.toDp(), outline.height.toDp())
                .border(3.dp, color, RoundedCornerShape(24.dp)))
        }
        // Lift the card away from the destination. Both neighboring rows should remain readable.
        val bitmap = preview
        val sourceWidth = bitmap?.width?.toFloat() ?: 1f
        val sourceHeight = bitmap?.height?.toFloat() ?: 1f
        val content = if (lift.ref == null) min(sourceHeight, GALLERY_PREVIEW_HEIGHT.toPx()) else sourceHeight
        val scale = minOf(.92f, min(196.dp.toPx(), viewport.width - pad) / sourceWidth,
            min(120.dp.toPx(), viewport.height * .23f) / content)
        val width = sourceWidth * scale
        val height = content * scale
        val pill = min(166.dp.toPx(), viewport.width - pad)
        val half = maxOf(width, pill) / 2
        val grabOffset = lift.frame?.let { (it.bounds.center.x - lift.origin.x) * scale } ?: 0f
        val x = (point.x + grabOffset).coerceIn(viewport.left + half, viewport.right - half)
        val gap = min(42.dp.toPx(), viewport.height * .1f)
        val pillHeight = min(36.dp.toPx(), viewport.height * .15f)
        val above = point.y >= viewport.top + height + gap + pillHeight
        val labelTop = if (above) min(point.y, viewport.bottom) - gap - pillHeight
            else maxOf(point.y, viewport.top) + gap
        if (bitmap != null) {
            val top = if (above) labelTop - height + 5.dp.toPx() else labelTop + pillHeight - 5.dp.toPx()
            val shape = RoundedCornerShape(16.dp)
            Image(bitmap, null, Modifier.at(x - width / 2, top).size(width.toDp(), height.toDp())
                .graphicsLayer { alpha = .96f; this.shape = shape; clip = true; shadowElevation = 10.dp.toPx() }
                .background(scheme.surface), alignment = Alignment.TopCenter, contentScale = ContentScale.Crop)
        }
        Box(Modifier.at(x - pill / 2, labelTop).size(pill.toDp(), pillHeight.toDp())
            .background(color, CircleShape), contentAlignment = Alignment.Center) {
            Text(marker.label, color = if (marker.full) scheme.onError else scheme.onPrimary, maxLines = 1,
                fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
}
