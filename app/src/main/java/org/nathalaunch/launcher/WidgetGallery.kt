package org.nathalaunch.launcher

import android.appwidget.AppWidgetProviderInfo
import android.graphics.Bitmap
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val GALLERY_PREVIEW_HEIGHT = 126.dp

private data class ProviderChoice(val info: AppWidgetProviderInfo, val label: String, val app: String, val footprint: String)

private fun MainActivity.loadChoices(): List<ProviderChoice> {
    val density = resources.displayMetrics.density
    return widgets.providers().mapNotNull { info ->
        runCatching {
            val label = info.loadLabel(packageManager).ifBlank { info.provider.shortClassName }
            val app = runCatching { packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(info.provider.packageName, 0)).toString() }
                .getOrDefault(info.provider.packageName)
            val columns = if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0) info.targetCellWidth
                else ((info.minWidth / density + 16) / 70).roundToInt().coerceIn(1, 8)
            val rows = if (Build.VERSION.SDK_INT >= 31 && info.targetCellHeight > 0) info.targetCellHeight
                else (info.suggestedHeight(density) / 72f).roundToInt().coerceAtLeast(1)
            ProviderChoice(info, label, app, "$columns x $rows")
        }.getOrNull()
    }.sortedWith(compareBy<ProviderChoice> { normalize(it.app) }.thenBy { normalize(it.label) })
}

@Composable
fun WidgetPicker(owner: String, replacing: Int?) {
    val host = activity
    val vm = model
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<(() -> Unit)?>(null) }
    val state = rememberLazyGridState()
    val home = owner.isEmpty() || owner.isHomeArea()
    val draggable = replacing == null && home
    val target = if (owner.isEmpty()) vm.setup.firstWidgetSpace() else owner
    val wide = LocalWide.current
    val key = normalize(query)
    val choices by produceState<List<ProviderChoice>?>(null, host.widgets.revision, vm.resumeTick, vm.artVersion) {
        value = withContext(Dispatchers.IO) { runCatching { host.loadChoices() }.getOrDefault(emptyList()) }
    }
    val native = remember(key, tab) {
        Builtin.entries.filter { tab != 2 && normalize(it.title + " " + it.description + " " + it.name).contains(key) }
    }
    val installed = remember(choices, key, tab) {
        choices.orEmpty().filter {
            tab != 1 && normalize(it.app + " " + it.label + " " + it.info.provider.packageName).contains(key)
        }
    }
    val sample = remember { sampleDay() }
    fun pick(action: () -> Unit) {
        if (replacing != null) confirm = action else action()
    }
    fun add(source: WidgetSource) {
        if (target == null) {
            host.message("Hold and drag to a space between favorites.")
            return
        }
        pick {
            if (replacing != null) {
                when (source) {
                    is WidgetSource.Preset -> host.widgets.addBuiltin(target, source.kind, replacing)
                    is WidgetSource.Provider -> host.widgets.add(target, source.info, replacing)
                    is WidgetSource.Placed -> Unit
                }
            } else {
                val area = vm.setup.popup(target)
                val layout = if (home && !wide && area.widgets.size < 2 &&
                    area.layout == WidgetLayout.Adaptive) WidgetLayout.Column else null
                host.placeWidget(source, WidgetDrop(target, layout = layout))
            }
        }
    }
    if (owner.isNotEmpty() && !vm.setup.canPlace(owner, replacing)) {
        Hint("This area has changed or is full. Go back to move or replace a widget.")
        return
    }
    OutlinedTextField(query, { query = it; state.requestScrollToItem(0) },
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        placeholder = { Text("Search widgets") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { query = ""; state.requestScrollToItem(0) }) {
                Icon(Icons.Outlined.Close, "Clear search")
            }
        }, singleLine = true, shape = RoundedCornerShape(24.dp))
    PrimaryTabRow(tab) {
        listOf("All", "Built-in", "Apps").forEachIndexed { index, text ->
            Tab(selected = index == tab, onClick = { tab = index; state.requestScrollToItem(0) }, text = { Text(text) })
        }
    }
    LazyVerticalGrid(columns = GridCells.Adaptive(132.dp), state = state, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (draggable) item(span = { GridItemSpan(maxLineSpan) }) {
            GalleryLabel(if (target != null) "Tap to add or hold and drag to Home" else "Hold and drag between favorites")
        } else if (native.isNotEmpty() && tab == 0) item(span = { GridItemSpan(maxLineSpan) }) { GalleryLabel("Nathalaunch") }
        items(native, key = { "local:" + it.name }) { kind ->
            val source = WidgetSource.Preset(kind)
            GalleryTile(kind.title, kind.description, source.takeIf { draggable }, { add(source) }) {
                SampleWidget(kind, sample)
            }
        }
        if (installed.isNotEmpty() && tab == 0) item(span = { GridItemSpan(maxLineSpan) }) { GalleryLabel("Installed apps") }
        items(installed, key = { it.info.provider.flattenToString() }) { entry ->
            val source = WidgetSource.Provider(entry.info)
            GalleryTile(entry.label, entry.app + "  /  " + entry.footprint, source.takeIf { draggable }, { add(source) }) {
                AndroidPreview(entry.info)
            }
        }
        if (choices == null && tab != 1) item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp))
            }
        } else if (installed.isEmpty() && native.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Hint(if (query.isBlank()) "No compatible Android widgets are installed." else "No widgets found.")
        }
    }
    confirm?.let { action ->
        Confirm("Replace widget?", "After the new widget is set up, the previous widget and its contents will be removed.",
            "Replace", { confirm = null }) { confirm = null; action() }
    }
}

@Composable
private fun GalleryLabel(label: String) {
    Text(label, Modifier.padding(start = 6.dp, top = 4.dp), color = MaterialTheme.colorScheme.primary,
        fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun GalleryTile(
    title: String, subtitle: String, source: WidgetSource?, onClick: () -> Unit, preview: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val drag = if (source != null) Modifier.widgetSource(source) else Modifier
    Column(Modifier.fillMaxWidth().then(drag).clip(RoundedCornerShape(18.dp))
        .clickable(onClickLabel = "Choose $title", onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(GALLERY_PREVIEW_HEIGHT).clip(RoundedCornerShape(18.dp))
            .background(colors.primaryContainer.copy(.58f)).clearAndSetSemantics {},
            contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().padding(9.dp), contentAlignment = Alignment.Center) { preview() }
            // Only the tile is actionable. A preview must never run a provider's PendingIntent.
            Box(Modifier.matchParentSize().clickable(onClick = onClick))
        }
        Row(Modifier.padding(start = 5.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.AddCircleOutline, null, Modifier.size(19.dp), tint = colors.primary)
        }
        Text(subtitle, Modifier.padding(start = 5.dp, top = 2.dp, end = 4.dp), fontSize = 12.sp,
            lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
    }
}

private fun sampleDay(): Daily {
    val time = LocalDateTime.now().withHour(10).withMinute(8)
    val now = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val events = listOf("Studio meeting", "Lunch outside", "Evening walk").mapIndexed { index, title ->
        val start = now + (index + 1) * 7_200_000L
        Appointment(index.toLong(), start, start + 3_600_000L, title, false, "")
    }
    val hours = listOf(1, 0, 0, 2, 2, 3).mapIndexed { index, code -> ForecastHour(time.plusHours(index + 1L), 17.0 + index, code) }
    return Daily(now, 78, events, Forecast(Place("Vienna", 0.0, 0.0), time, 18.0, 1, hours,
        listOf(ForecastDay(time.toLocalDate(), 13.0, 23.0, 1)), false))
}

@Composable
private fun SampleWidget(kind: Builtin, day: Daily) {
    val spec = remember(kind) {
        when (kind) {
            Builtin.Clock -> WidgetSpec(kind, analog = true, title = "Vienna")
            Builtin.Note -> WidgetSpec(kind, note = "Meet at the trailhead at 9. Bring a sketchbook.")
            Builtin.Checklist -> WidgetSpec(kind, tasks = listOf(WidgetTask("Coffee", true), WidgetTask("Bread"), WidgetTask("Peaches")))
            Builtin.Countdown -> WidgetSpec(kind, title = "Mountain trip", date = day.today().plusDays(18).toEpochDay())
            else -> WidgetSpec(kind)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val scale = minOf(maxWidth.value / 280, maxHeight.value / spec.height)
        val density = Density(LocalDensity.current.density * scale, fontScale = 1f)
        CompositionLocalProvider(LocalDensity provides density, LocalDaily provides day) {
            Box(Modifier.width(280.dp)) { WidgetFrame(HOME, 0, spec, active = false, sample = true) }
        }
    }
}

private data class Preview(val image: Bitmap, val iconOnly: Boolean = false)

@Composable
private fun AndroidPreview(info: AppWidgetProviderInfo) {
    val host = activity
    val preview by produceState<Preview?>(null, info) {
        val remote = withContext(Dispatchers.IO) {
            val category = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
            val generated = if (Build.VERSION.SDK_INT >= 35 && info.generatedPreviewCategories and category != 0)
                runCatching { host.widgets.manager.getWidgetPreview(info.provider, info.profile, category) }.getOrNull()
                else null
            generated ?: if (Build.VERSION.SDK_INT >= 31 && info.previewLayout != 0)
                RemoteViews(info.provider.packageName, info.previewLayout) else null
        }
        // Render into a static bitmap. No host ID or provider permission is needed for previews.
        val rendered = remote?.let { runCatching { host.renderPreview(it, info) }.getOrNull() }
        value = rendered?.let { Preview(it) } ?: withContext(Dispatchers.IO) {
            runCatching {
                val dpi = host.resources.displayMetrics.densityDpi
                val drawable = info.loadPreviewImage(host, dpi)
                if (drawable == null) Preview(info.loadIcon(host, dpi).toBitmap(128, 128), true)
                else {
                    val w = drawable.intrinsicWidth.coerceAtLeast(1)
                    val h = drawable.intrinsicHeight.coerceAtLeast(1)
                    val scale = minOf(1f, 600f / maxOf(w, h))
                    Preview(drawable.toBitmap((w * scale).roundToInt().coerceAtLeast(1),
                        (h * scale).roundToInt().coerceAtLeast(1)))
                }
            }.getOrNull()
        }
    }
    val result = preview
    if (result == null) Icon(Icons.Outlined.Widgets, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
    else Image(result.image.asImageBitmap(), null,
        if (result.iconOnly) Modifier.size(52.dp) else Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
}

private fun MainActivity.renderPreview(remote: RemoteViews, info: AppWidgetProviderInfo): Bitmap {
    val density = resources.displayMetrics.density
    val width = maxOf(info.minWidth, (180 * density).roundToInt()).coerceIn(1, 960)
    val height = (info.suggestedHeight(density) * density).roundToInt().coerceIn(1, 960)
    val root = FrameLayout(this)
    root.addView(remote.apply(this, root))
    root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
    root.layout(0, 0, width, height)
    return createBitmap(width, height).also { root.draw(android.graphics.Canvas(it)) }
}
