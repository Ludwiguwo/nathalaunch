package org.nathalaunch.launcher

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.view.View
import android.widget.Advanceable
import android.widget.TextView
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun WidgetStack(owner: String, modifier: Modifier = Modifier) {
    val vm = model
    val popup = vm.setup.popup(owner)
    if (popup.widgets.isEmpty()) return
    // AppWidgetHost owns a single listener per ID. The editor takes it over while visible.
    if (vm.current?.let { it.page == Page.WidgetList && it.id == owner } == true) return
    val columns = popup.layout.columns(LocalWide.current && owner.isHomeArea(), vm.behavior.twoWidgets)
    val rows = popup.widgets.chunked(columns)
    val visible = if (owner.isHomeArea()) vm.current == null && vm.selectedWidget == null else vm.current?.page == Page.Popup
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (popup.layout.paged && rows.size > 1) {
            key(owner, rows) { WidgetPager(owner, popup, rows, columns, visible) }
        } else {
            rows.forEach { row ->
                key(row) { WidgetRow(owner, row, columns, visible) }
            }
        }
    }
}

@Composable
private fun WidgetRow(owner: String, ids: List<Int>, columns: Int, visible: Boolean) {
    val vm = model
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ids.forEach { id ->
            key(id) {
                Box(Modifier.weight(1f)) {
                    val spec = activity.widgets.touch.spec(vm.setup, owner, id)
                    WidgetFrame(owner, id, spec, active = visible)
                }
            }
        }
        if (ids.size < columns && vm.setup.popup(owner).widgets.size > 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun WidgetPager(owner: String, popup: Popup, rows: List<List<Int>>, columns: Int, visible: Boolean) {
    val vm = model
    val controller = activity.widgets
    val initial = remember { rows.indexOfFirst { controller.selected(owner) in it }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = initial) { rows.size }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current
    val settled = pager.settledPage.coerceIn(rows.indices)
    val height = rows[pager.currentPage.coerceIn(rows.indices)].maxOf { controller.touch.spec(vm.setup, owner, it).height }
    val animated by animateDpAsState(height.dp, tween(220), label = "Widget height")
    val editing = vm.selectedWidget?.takeIf { it.owner == owner }
    LaunchedEffect(editing) {
        val page = rows.indexOfFirst { editing?.id in it }
        if (page >= 0 && page != pager.currentPage) pager.scrollToPage(page)
    }
    LaunchedEffect(settled) { controller.select(owner, rows[settled].first()) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(visible, focused, popup.rotateSeconds, controller.lastTouch, lifecycle) {
        if (visible && focused && popup.rotateSeconds > 0) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                snapshotFlow { pager.settledPage to pager.isScrollInProgress }.collectLatest { (page, busy) ->
                    if (!busy) {
                        delay(popup.rotateSeconds * 1000L)
                        // Starting a scroll cancels this delay. Run the animation in the pager's scope.
                        scope.launch { pager.animateScrollToPage((page + 1) % rows.size) }
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        val currentHeight = if (editing == null) animated else height.dp
        HorizontalPager(pager, Modifier.fillMaxWidth().height(currentHeight), pageSpacing = 12.dp) { index ->
            Box(Modifier.wrapContentHeight(unbounded = true)) {
                WidgetRow(owner, rows[index], columns, visible && index == settled)
            }
        }
        if (popup.indicators) {
            Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                rows.indices.forEach { page ->
                    Box(Modifier.size(32.dp, 28.dp).clip(CircleShape)
                        .semantics {
                            contentDescription = "Widget page " + (page + 1) + " of " + rows.size
                            selected = settled == page
                        }.clickable { scope.launch { pager.animateScrollToPage(page) } },
                        contentAlignment = Alignment.Center) {
                        val color = if (owner.isHomeArea()) ink else MaterialTheme.colorScheme.onSurface
                        Box(Modifier.size(if (settled == page) 18.dp else 6.dp, 6.dp).clip(CircleShape)
                            .background(color.copy(if (settled == page) .95f else .42f)))
                    }
                }
            }
        }
    }
}

private data class Palette(val background: Color, val content: Color, val highlight: Color)

@Composable
private fun palette(spec: WidgetSpec): Palette {
    val theme = MaterialTheme.colorScheme
    val accent = if (spec.color == 0) LocalAccent.current else Color(spec.color)
    val dark = Color(0xff14191f)
    val light = Color(0xfff9fafc)
    val pair = when (spec.surface) {
        WidgetSurface.Auto -> (if (spec.kind == null) Color.Transparent else theme.surfaceVariant.copy(.92f)) to ink
        WidgetSurface.Glass -> theme.surface.copy(.57f) to ink
        WidgetSurface.Clear -> Color.Transparent to ink
        WidgetSurface.Tint -> accent to if (accent.luminance() > .36f) dark else light
        WidgetSurface.Light -> light to dark
        WidgetSurface.Dark -> dark to light
    }
    val muted = when {
        spec.surface == WidgetSurface.Tint -> pair.second
        pair.second.luminance() > .5f && accent.luminance() < .36f -> lerp(accent, Color.White, .54f)
        pair.second.luminance() < .5f && accent.luminance() > .36f -> lerp(accent, dark, .58f)
        else -> accent
    }
    return Palette(pair.first.copy(alpha = pair.first.alpha * spec.opacity / 100f), pair.second, muted)
}

val LocalWidgetAccent = compositionLocalOf { Color.Unspecified }

@Composable
fun WidgetFrame(
    owner: String, id: Int, spec: WidgetSpec,
    active: Boolean = true, editing: Boolean = false, sample: Boolean = false,
) {
    val vm = model
    val controller = activity.widgets
    val colors = palette(spec)
    val alignment = BiasAlignment(spec.horizontalPosition / 50f - 1f, 0f)
    val home = owner.isHomeArea()
    val ref = WidgetRef(owner, id)
    val edit = { vm.editArea(owner, id) }
    val interact = when {
        editing || sample -> Modifier
        home -> Modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction("Move or resize widget") { vm.selectWidget(ref); true },
                CustomAccessibilityAction("Edit widget") { edit(); true },
            )
        }.graphicsLayer { alpha = if (controller.touch.drag?.ref == ref) .2f else 1f }
            .widgetSource(WidgetSource.Placed(ref))
        else -> Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction("Edit widget") { edit(); true })
        }.widgetGesture(controller, id, spec.kind != null, edit)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(spec.height.dp), contentAlignment = alignment) {
        val width = (maxWidth * (spec.width / 100f)).coerceAtLeast(minOf(112.dp, maxWidth))
        val inset = minOf(spec.inset.dp, ((width - 100.dp) / 2).coerceAtLeast(0.dp),
            ((maxHeight - (spec.kind?.minimum ?: 48).dp) / 2).coerceAtLeast(0.dp))
        Box(Modifier.width(width).fillMaxHeight().then(interact).clip(RoundedCornerShape(spec.radius.dp))
            .background(colors.background).padding(inset), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides colors.content, LocalWidgetAccent provides colors.highlight) {
                if (spec.kind != null) {
                    BuiltinCard(id, spec, active, sample)
                } else AndroidWidget(id, active, if (editing || home) null else edit) {
                    vm.open(Page.WidgetPicker, owner, id.toString())
                }
            }
        }
    }
}

// Observe the initial pass so a clickable child (a task, date or media button) can still be held.
private fun Modifier.widgetGesture(controller: WidgetController, id: Int, local: Boolean, edit: () -> Unit) =
    pointerInput(id, local) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            controller.lastTouch = down.uptimeMillis
            if (!local) return@awaitEachGesture
            val finished = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                do {
                    val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                    val change = changes.singleOrNull() ?: break
                    if (!change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                } while (true)
                true
            }
            if (finished == null) {
                edit()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }

/** Measure at the provider's smallest supported size if the slot is narrower or shorter.
 * The layer scales both rendering and hit testing, without clipping off remote controls. */
@Composable
private fun AndroidWidget(id: Int, active: Boolean, edit: (() -> Unit)?, replace: () -> Unit) {
    val vm = model
    val controller = activity.widgets
    val info = remember(id, controller.revision, vm.resumeTick, vm.artVersion) { controller.info(id) }
    if (info == null) {
        OutlinedButton(onClick = replace) { Text("Replace unavailable widget") }
        return
    }
    val density = LocalDensity.current.density
    val horizontal = info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
    val vertical = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
    val minWidth = if (horizontal && info.minResizeWidth > 0) minOf(info.minWidth, info.minResizeWidth) else info.minWidth
    val minHeight = if (vertical && info.minResizeHeight > 0) minOf(info.minHeight, info.minResizeHeight) else info.minHeight
    val maxWidth = if (Build.VERSION.SDK_INT >= 31 && horizontal) info.maxResizeWidth else 0
    val maxHeight = if (Build.VERSION.SDK_INT >= 31 && vertical) info.maxResizeHeight else 0
    val lifecycle = LocalLifecycleOwner.current
    key(id, info.provider, controller.revision) {
        var current by remember { mutableStateOf<AppWidgetHostView?>(null) }
        AndroidView(
            factory = { context ->
                runCatching<View> { controller.host.createView(context, id, info) }.getOrElse {
                    TextView(context).apply {
                        setText(R.string.replace_widget)
                        setOnClickListener { replace() }
                    }
                }
            },
            modifier = Modifier.fillMaxSize().layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val w = providerDimension(width, minWidth, maxWidth, density)
                val h = providerDimension(height, minHeight, maxHeight, density)
                val scale = minOf(1f, width.toFloat() / w, height.toFloat() / h)
                val child = measurable.measure(Constraints.fixed(w, h))
                layout(width, height) {
                    child.placeWithLayer((width - w) / 2, (height - h) / 2) {
                        scaleX = scale
                        scaleY = scale
                    }
                }
            },
            onRelease = { (it as? LauncherWidgetView)?.edit = null },
            update = { view ->
                if (view is LauncherWidgetView) {
                    view.edit = edit
                    current = view
                }
            },
        )
        LaunchedEffect(current, active, info.autoAdvanceViewId, lifecycle) {
            val view = current ?: return@LaunchedEffect
            if (active && info.autoAdvanceViewId > 0) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                var previous: Advanceable? = null
                while (isActive) {
                    val child = view.findViewById<View>(info.autoAdvanceViewId) as? Advanceable
                    if (child != null && previous !== child) {
                        child.fyiWillBeAdvancedByHostKThx()
                        previous = child
                    }
                    delay(20_000)
                    if (child != null && view.isShown && view.getGlobalVisibleRect(android.graphics.Rect())) child.advance()
                }
            }
        }
    }
}

internal fun providerDimension(slot: Int, min: Int, max: Int, density: Float): Int {
    val cap = (800 * density).roundToInt().coerceIn(1, 4096)
    val lower = min.coerceIn(1, cap)
    val upper = if (max >= lower) max.coerceAtMost(4096) else 4096
    return slot.coerceIn(lower, upper)
}
