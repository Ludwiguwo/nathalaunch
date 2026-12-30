package org.nathalaunch.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

val Builtin.symbol: ImageVector
    get() = when (this) {
        Builtin.Today -> Icons.Outlined.WbTwilight
        Builtin.Clock -> Icons.Outlined.Schedule
        Builtin.Weather -> Icons.Outlined.WbSunny
        Builtin.Agenda -> Icons.Outlined.Event
        Builtin.Month -> Icons.Outlined.CalendarMonth
        Builtin.Device -> Icons.Outlined.BatteryFull
        Builtin.Music -> Icons.Outlined.GraphicEq
        Builtin.Note -> Icons.Outlined.EditNote
        Builtin.Checklist -> Icons.Outlined.TaskAlt
        Builtin.Countdown -> Icons.Outlined.HourglassBottom
        Builtin.Launchpad -> Icons.Outlined.Apps
        Builtin.Focus -> Icons.Outlined.Timer
    }

data class CardSize(val width: Int, val height: Int) {
    val narrow get() = width < 196
    val compact get() = height < 128
    val margin get() = (if (narrow) 10 else 16).dp
}

@Composable
fun BuiltinCard(id: Int, spec: WidgetSpec, active: Boolean, sample: Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val size = CardSize(maxWidth.value.toInt(), maxHeight.value.toInt())
        when (spec.kind) {
            Builtin.Today -> TodayCard(size)
            Builtin.Clock -> WorldClockCard(spec, size, active)
            Builtin.Weather -> WeatherCard(id, spec, size)
            Builtin.Month -> MonthCard(size, active, sample)
            Builtin.Agenda -> AgendaCard(size, sample)
            Builtin.Device -> DeviceCard(size, sample)
            Builtin.Music -> MusicCard(size, active, sample)
            Builtin.Note -> NoteCard(id, spec, size)
            Builtin.Checklist -> ChecklistCard(id, spec, size)
            Builtin.Countdown -> CountdownCard(id, spec, size)
            Builtin.Launchpad -> ShelfCard(id, spec, size, sample)
            Builtin.Focus -> FocusCard(id, spec, size, active)
            null -> Unit
        }
    }
}

@Composable
fun CardText(
    text: String, modifier: Modifier = Modifier, size: Int = 15, bright: Boolean = false,
    muted: Boolean = false, weight: FontWeight = FontWeight.Normal, lines: Int = 1,
) {
    val color = if (bright) LocalWidgetAccent.current else LocalContentColor.current
    Text(text, modifier, fontSize = size.sp, color = color.copy(alpha = if (muted) .72f else 1f),
        lineHeight = 1.24.em, maxLines = lines, overflow = TextOverflow.Ellipsis, fontFamily = face, fontWeight = weight)
}

@Composable
fun CardNumber(text: String, max: Int, modifier: Modifier = Modifier) {
    Text(text, modifier, fontFamily = face, fontWeight = FontWeight.Medium, lineHeight = 1.1.em,
        letterSpacing = (-.035).em, maxLines = 1, autoSize = TextAutoSize.StepBased(13.sp, max.sp, 1.sp))
}

@Composable
fun CardButton(icon: ImageVector, label: String, filled: Boolean = false, small: Boolean = false, click: () -> Unit) {
    val color = LocalWidgetAccent.current
    Box(Modifier.size(if (small) 34.dp else 42.dp).clip(CircleShape)
        .background(if (filled) color.copy(alpha = .17f) else Color.Transparent)
        .clickable(role = Role.Button, onClick = click), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(if (small) 19.dp else 24.dp), tint = color)
    }
}

@Composable
fun EmptyCard(size: CardSize, icon: ImageVector, title: String, action: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxSize().clickable(onClick = onClick).padding(horizontal = size.margin),
        verticalArrangement = Arrangement.Center) {
        Icon(icon, null, Modifier.size(if (size.compact) 20.dp else 26.dp), tint = LocalWidgetAccent.current)
        Spacer(Modifier.height(if (size.compact) 4.dp else 10.dp))
        CardText(title, size = if (size.narrow) 14 else 17, weight = FontWeight.Medium)
        CardText(action, size = 13, bright = true, lines = if (size.compact) 1 else 2)
    }
}

@Composable
fun widgetNow(ticking: Boolean): Long {
    val minute = LocalDaily.current.now
    if (!ticking) return minute
    val lifecycle = LocalLifecycleOwner.current
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                clock = System.currentTimeMillis()
                delay(1005 - clock % 1000)
            }
        }
    }
    return clock
}

fun Daily.today(): LocalDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()

private fun ZonedDateTime.clockTime(is24: Boolean, seconds: Boolean): String {
    val format = (if (is24) "HH:mm" else "h:mm") + (if (seconds) ":ss" else "") + (if (is24) "" else " a")
    return format(DateTimeFormatter.ofPattern(format))
}

@Composable
private fun TodayCard(size: CardSize) {
    val host = activity
    val vm = model
    val dir = directory
    val day = LocalDaily.current
    val local = Instant.ofEpochMilli(day.now).atZone(ZoneId.systemDefault())
    val forecast = day.forecast
    val event = day.appointments.firstOrNull()
    val open = { vm.open(Page.Agenda) }
    Column(Modifier.fillMaxSize().clickable(onClick = open).padding(horizontal = size.margin, vertical = 7.dp),
        verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardText(local.format(DateTimeFormatter.ofPattern(if (size.narrow) "EEE d" else "EEEE, MMM d")),
                Modifier.weight(1f), size = 14, weight = FontWeight.Medium, bright = true)
            if (!size.narrow) {
                Icon(Icons.Outlined.BatteryFull, "Battery", Modifier.size(16.dp))
                CardText(day.battery.toString() + "%", size = 13)
            }
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight().clickable { host.action(vm.behavior.clockTap, dir) },
                contentAlignment = Alignment.CenterStart) {
                CardNumber(local.clockTime(host.hours24(vm.look.format), false), 64)
            }
            if (forecast != null && !size.narrow) {
                Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = open).padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!size.compact) Icon(weatherSymbol(forecast.code), weatherName(forecast.code),
                        Modifier.size(28.dp), tint = LocalWidgetAccent.current)
                    CardText(temperature(forecast.current, vm.behavior.fahrenheit), size = 19, weight = FontWeight.Medium)
                }
            }
        }
        if (!size.compact && event != null) {
            Row(Modifier.fillMaxWidth().clickable { host.showEvent(event) }.padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(LocalWidgetAccent.current))
                Spacer(Modifier.width(8.dp))
                val label = if (event.day > day.today()) event.day.format(DateTimeFormatter.ofPattern("EEE")) else host.eventTime(event)
                CardText(label + "  " + event.title, size = 14)
            }
        }
    }
}

@Composable
private fun WorldClockCard(spec: WidgetSpec, size: CardSize, active: Boolean) {
    val host = activity
    val vm = model
    val dir = directory
    val zone = spec.zoneId()
    val time = Instant.ofEpochMilli(widgetNow(spec.seconds && active)).atZone(zone)
    val label = spec.title.ifBlank { zone.id.substringAfterLast('/').replace('_', ' ') }
    val formatted = time.clockTime(host.hours24(vm.look.format), spec.seconds)
    val compact = size.narrow || size.compact
    val content = Modifier.fillMaxSize().clickable { host.action("alarms", dir) }
        .padding(horizontal = size.margin, vertical = if (compact) 7.dp else 12.dp)
    if (spec.analog) {
        Row(content, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            val caption = size.narrow && !size.compact
            val diameter = minOf(size.width - 22, size.height - if (caption) 42 else 26,
                if (size.narrow) 140 else size.width / 2 - 12)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Dial(time, spec.seconds, Modifier.size(diameter.dp).semantics { contentDescription = "$label $formatted" })
                if (caption) CardText(label, Modifier.padding(top = 5.dp), size = 13, weight = FontWeight.Medium)
            }
            if (!size.narrow) {
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    CardText(label, size = 16, bright = true, weight = FontWeight.Medium)
                    CardNumber(formatted, 30)
                    if (!size.compact) CardText(time.format(DateTimeFormatter.ofPattern("EEE, MMM d")), size = 13, muted = true)
                }
            }
        }
    } else {
        Column(content, verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Public, null, Modifier.size(16.dp), tint = LocalWidgetAccent.current)
                Spacer(Modifier.width(6.dp))
                CardText(label, size = 15, bright = true, weight = FontWeight.Medium)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                CardNumber(formatted, 78)
            }
            if (!size.compact) CardText(time.format(DateTimeFormatter.ofPattern(if (size.narrow) "EEE, d" else "EEEE, MMM d")),
                size = 14, muted = true)
        }
    }
}

@Composable
private fun Dial(time: ZonedDateTime, seconds: Boolean, modifier: Modifier) {
    val highlight = LocalWidgetAccent.current
    val primary = LocalContentColor.current
    Canvas(modifier) {
        val r = size.minDimension / 2
        drawCircle(highlight.copy(.09f), r)
        for (i in 0 until 60) rotate(i * 6f) {
            val hour = i % 5 == 0
            drawLine(if (hour) highlight else primary.copy(.3f), center - Offset(0f, r * .93f),
                center - Offset(0f, r * if (hour) .82f else .89f), if (hour) r * .034f else r * .012f, StrokeCap.Round)
        }
        fun hand(degrees: Float, length: Float, width: Float, color: Color) {
            rotate(degrees) {
                drawLine(color, center + Offset(0f, r * .10f), center - Offset(0f, r * length), r * width, StrokeCap.Round)
            }
        }
        hand(time.hour % 12 * 30 + time.minute / 2f, .48f, .08f, primary)
        hand(time.minute * 6 + time.second / 10f, .70f, .048f, primary)
        if (seconds) hand(time.second * 6f, .82f, .018f, highlight)
        drawCircle(highlight, r * .066f)
    }
}
