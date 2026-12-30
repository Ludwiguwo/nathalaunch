package org.nathalaunch.launcher

import android.appwidget.AppWidgetHostView
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun MainActivity.showEvent(event: Appointment) {
    val intent = Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.start)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end)
    startSafe(intent)
}

fun MainActivity.hours24(format: String) = when (format) {
    "24 hour" -> true
    "12 hour" -> false
    else -> DateFormat.is24HourFormat(this)
}

fun MainActivity.eventTime(event: Appointment): String = if (event.allDay) "All day"
    else DateFormat.getTimeFormat(this).format(java.util.Date(event.start))

fun weatherSymbol(code: Int): ImageVector = when (code) {
    0 -> Icons.Outlined.WbSunny
    1, 2 -> Icons.Outlined.WbCloudy
    45, 48 -> Icons.Outlined.BlurOn
    in 51..67, in 80..82 -> Icons.Outlined.WaterDrop
    in 71..77, 85, 86 -> Icons.Outlined.AcUnit
    in 95..99 -> Icons.Outlined.Thunderstorm
    else -> Icons.Outlined.Cloud
}

@Composable
fun HomeHeader() {
    val vm = model
    val host = activity
    val dir = directory
    val look = vm.look
    val day = LocalDaily.current
    val time = Instant.ofEpochMilli(day.now).atZone(ZoneId.systemDefault())
    val clock = look.clock
    val slim = clock == ClockStyle.Light || clock == ClockStyle.Stacked
    val style = LocalTextStyle.current.copy(shadow = shadow,
        platformStyle = PlatformTextStyle(includeFontPadding = false))
    val clockFace = when (clock) {
        ClockStyle.Classic -> FontFamily.Serif
        ClockStyle.Digital -> FontFamily.Monospace
        else -> face
    }
    val edit = { vm.open(Page.Clock) }
    val forecast = day.forecast
    val top = if (LocalWide.current) 8.dp else 0.dp
    Column(Modifier.fillMaxWidth().padding(top = top)) {
        if (vm.setup.popup(CLOCK_WIDGET).widgets.isNotEmpty()) {
            if (!(vm.current?.page == Page.WidgetList && vm.current?.id == CLOCK_WIDGET)) WidgetStack(CLOCK_WIDGET)
        } else if (clock != ClockStyle.Hidden) {
            val is24 = host.hours24(look.format)
            val h = time.format(DateTimeFormatter.ofPattern(if (is24) "HH" else "h"))
            val m = time.format(DateTimeFormatter.ofPattern("mm"))
            val separator = if (clock == ClockStyle.Stacked) "\n" else ":"
            val size = look.clockSize
            Text(h + separator + m,
                Modifier.combinedClickable(onClick = { host.action(vm.behavior.clockTap, dir) }, onLongClick = edit,
                    onLongClickLabel = "Clock and widgets").padding(end = 16.dp, bottom = 1.dp),
                color = ink, fontFamily = clockFace, style = style,
                letterSpacing = (if (clock == ClockStyle.Digital) -2 else -1).sp,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(19.sp, size.sp, 1.sp),
                lineHeight = (if (clock == ClockStyle.Stacked) .93 else 1.15).em,
                maxLines = if (clock == ClockStyle.Stacked) 2 else 1,
                fontWeight = if (slim) FontWeight.Light else if (clock == ClockStyle.Bold) FontWeight.Bold else FontWeight.Normal)
        }
        if (look.showDate || forecast != null || look.battery) {
            FlowRow(Modifier.fillMaxWidth().heightIn(min = 34.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                if (look.showDate) Text(time.format(DateTimeFormatter.ofPattern(
                    DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEE MMM d"))),
                    Modifier.combinedClickable(onClick = { host.action(vm.behavior.dateTap, dir) }, onLongClick = edit)
                        .padding(vertical = 6.dp),
                    fontFamily = face, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = ink, style = style)
                if (forecast != null) {
                    Row(Modifier.combinedClickable(onClick = { vm.open(Page.Agenda) }, onLongClick = { vm.open(Page.Weather) })
                        .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(weatherSymbol(forecast.code), weatherName(forecast.code), Modifier.size(19.dp), tint = accent)
                        Spacer(Modifier.width(6.dp))
                        Text(temperature(forecast.current, vm.behavior.fahrenheit), color = ink, style = style,
                            fontSize = 16.sp, fontFamily = face)
                    }
                }
                if (look.battery) Text(day.battery.toString() + "%", Modifier.clickable {
                    host.startSafe(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                }, color = ink.copy(.88f), fontFamily = face, style = style, fontSize = 15.sp)
            }
        }
        day.appointments.firstOrNull()?.let { event ->
            val whenText = if (event.day > time.toLocalDate()) event.day.format(DateTimeFormatter.ofPattern("EEE"))
                else host.eventTime(event)
            Text(whenText + "  " + event.title,
                Modifier.combinedClickable(onClick = { vm.open(Page.Agenda) }, onLongClick = { host.showEvent(event) })
                    .padding(vertical = 4.dp),
                color = ink, fontFamily = face, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
        }
        // AppWidgetHost allows a single live view per ID. The editor owns it while open.
        if (vm.setup.popup(HOME).widgets.isNotEmpty() &&
            !(vm.current?.page == Page.WidgetList && vm.current?.id == HOME)) WidgetStack(HOME)
        day.player?.let { MediaCard(it) }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MediaCard(player: Player) {
    val host = activity
    val vm = model
    val dir = directory
    val session = player.controller
    val controls = session.transportControls
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(22.dp))
        .background(scheme.surface.copy(.86f)).combinedClickable(
            onClick = {
                val opened = runCatching { checkNotNull(session.sessionActivity).send() }.isSuccess
                if (!opened) dir.apps.firstOrNull { it.pkg == session.packageName }?.let(host::launch)
            },
            onLongClick = { vm.open(Page.Features) },
        ).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        player.cover?.takeUnless { it.isRecycled }?.let {
            Image(it.asImageBitmap(), null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(player.title, color = scheme.onSurface, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (player.artist.isNotBlank()) Text(player.artist, color = scheme.onSurfaceVariant,
                fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
            IconButton(onClick = controls::skipToPrevious, modifier = Modifier.size(38.dp)) { Icon(Icons.Outlined.SkipPrevious, "Previous") }
            IconButton(onClick = { if (player.playing) controls.pause() else controls.play() }, modifier = Modifier.size(40.dp)) {
                if (player.playing) Icon(Icons.Outlined.Pause, "Pause") else Icon(Icons.Outlined.PlayArrow, "Play")
            }
            IconButton(onClick = controls::skipToNext, modifier = Modifier.size(38.dp)) { Icon(Icons.Outlined.SkipNext, "Next") }
        }
    }
}

@Composable
fun WidgetStack(owner: String) {
    val vm = model
    val host = activity
    val controller = host.widgets
    val popup = vm.setup.popup(owner)
    val ids = popup.widgets
    if (ids.isEmpty()) return
    val columns = if (LocalWide.current && owner == HOME && vm.behavior.twoWidgets && ids.size > 1) 2 else 1
    val pages = ids.chunked(columns)
    val pager = rememberPagerState(pageCount = { pages.size })
    val edit = { vm.open(Page.WidgetList, owner) }
    Column(Modifier.padding(vertical = 6.dp)) {
        HorizontalPager(pager, Modifier.fillMaxWidth().height(popup.widgetHeight.dp)
            .semantics { customActions = listOf(CustomAccessibilityAction("Edit widgets") { edit(); true }) },
            pageSpacing = 10.dp) { index ->
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pages[index].forEach { id ->
                    key(id) {
                        val info = remember(id, vm.resumeTick) { controller.manager.getAppWidgetInfo(id) }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(21.dp))) {
                            if (info == null) {
                                OutlinedButton(onClick = { vm.open(Page.WidgetPicker, owner, id.toString()) },
                                    modifier = Modifier.align(Alignment.Center)) {
                                    Text("Replace unavailable widget")
                                }
                            } else {
                                val width = maxWidth.value.toInt()
                                val height = maxHeight.value.toInt()
                                AndroidView(
                                    factory = { context ->
                                        controller.host.createView(context, id, info).apply {
                                            setPadding(0, 0, 0, 0)
                                            (this as? LauncherWidgetView)?.edit = edit
                                        }
                                    },
                                    update = { view: AppWidgetHostView ->
                                        @Suppress("DEPRECATION")
                                        view.updateAppWidgetSize(null, width, height, width, height)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
                if (pages[index].size < columns) Spacer(Modifier.weight(1f))
            }
        }
        if (pages.size > 1) Row(Modifier.align(Alignment.CenterHorizontally)
            .clickable(onClick = edit).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pages.size) { i -> Box(Modifier.size(6.dp).background(if (i == pager.currentPage) accent else ink.copy(.35f), CircleShape)) }
        }
    }
}
