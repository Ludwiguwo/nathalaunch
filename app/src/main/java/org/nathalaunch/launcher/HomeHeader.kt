package org.nathalaunch.launcher

import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.time.Instant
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
fun HomeHeader(cards: Set<Builtin>) {
    val vm = model
    val host = activity
    val dir = directory
    val look = vm.look
    val day = LocalDaily.current
    val time = Instant.ofEpochMilli(day.now).atZone(ZoneId.systemDefault())
    val clock = look.clock
    val style = LocalTextStyle.current.copy(shadow = shadow,
        platformStyle = PlatformTextStyle(includeFontPadding = false))
    val clockFace = clock.family(face)
    val edit = { vm.open(Page.Clock) }
    val today = Builtin.Today in cards
    val forecast = day.forecast.takeUnless { today || Builtin.Weather in cards }
    val top = if (LocalWide.current) 8.dp else 0.dp
    Column(Modifier.fillMaxWidth().padding(top = top)) {
        if (vm.setup.popup(CLOCK_WIDGET).widgets.isNotEmpty()) {
            WidgetStack(CLOCK_WIDGET, Modifier.clockDropTarget())
        } else if (!today && clock != ClockStyle.Hidden) {
            val is24 = host.hours24(look.format)
            val h = time.format(DateTimeFormatter.ofPattern(if (is24) "HH" else "h"))
            val m = time.format(DateTimeFormatter.ofPattern("mm"))
            val separator = if (clock == ClockStyle.Stacked) "\n" else ":"
            val size = look.clockSize
            Text(h + separator + m,
                Modifier.clockDropTarget().combinedClickable(onClick = { host.action(vm.behavior.clockTap, dir) }, onLongClick = edit,
                    onLongClickLabel = "Clock and widgets").padding(end = 16.dp, bottom = 1.dp),
                color = ink, fontFamily = clockFace, style = style,
                letterSpacing = (if (clock == ClockStyle.Digital) -2 else -1).sp,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(19.sp, size.sp, 1.sp),
                lineHeight = (if (clock == ClockStyle.Stacked) .93 else 1.15).em,
                maxLines = if (clock == ClockStyle.Stacked) 2 else 1,
                fontWeight = clock.weight())
        }
        if (!today && (look.showDate || forecast != null || look.battery)) {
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
        if (!today && Builtin.Agenda !in cards) day.appointments.firstOrNull()?.let { event ->
            val whenText = if (event.day > time.toLocalDate()) event.day.format(DateTimeFormatter.ofPattern("EEE"))
                else host.eventTime(event)
            Text(whenText + "  " + event.title,
                Modifier.combinedClickable(onClick = { vm.open(Page.Agenda) }, onLongClick = { host.showEvent(event) })
                    .padding(vertical = 4.dp),
                color = ink, fontFamily = face, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun MediaCard(player: Player) {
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
