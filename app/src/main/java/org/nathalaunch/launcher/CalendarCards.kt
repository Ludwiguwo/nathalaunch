package org.nathalaunch.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WeatherCard(id: Int, spec: WidgetSpec, size: CardSize) {
    val vm = model
    val day = LocalDaily.current
    val forecast = day.forecast
    val imperial = vm.behavior.fahrenheit
    val is24 = activity.hours24(vm.look.format)
    if (forecast == null) {
        val missing = vm.behavior.weather == null
        EmptyCard(size, Builtin.Weather.symbol, if (missing) "Forecast" else if (day.checking) "Updating" else "No forecast",
            if (missing) "Choose a city" else "Weather settings") { vm.open(Page.Weather) }
        return
    }
    val city = forecast.place.name.substringBefore(',')
    val open = { vm.open(Page.Agenda) }
    val strip = size.height >= 160 && (!size.narrow || size.width >= 144)
    Column(Modifier.fillMaxSize().clickable(onClick = open).padding(horizontal = size.margin, vertical = 7.dp),
        verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardText(city, Modifier.weight(1f).clickable { vm.open(Page.Weather) }, size = 15, bright = true,
                weight = FontWeight.Medium)
            if (day.checking) {
                CircularProgressIndicator(Modifier.padding(8.dp).size(18.dp), color = LocalWidgetAccent.current, strokeWidth = 2.dp)
            } else {
                CardButton(Icons.Outlined.Refresh, "Refresh forecast", small = true) { day.refreshWeather() }
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Icon(weatherSymbol(forecast.code), weatherName(forecast.code), Modifier.size(if (size.narrow) 24.dp else 36.dp),
                tint = LocalWidgetAccent.current)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                CardNumber(temperature(forecast.current, imperial), 46)
            }
            if (!size.narrow) {
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = (size.width * .42f).dp)) {
                    CardText(weatherName(forecast.code), weight = FontWeight.Medium)
                    val range = forecast.days.firstOrNull()
                    if (forecast.stale) CardText("Cached", size = 12, muted = true)
                    else if (range != null) CardText(temperature(range.high, imperial) + " / " + temperature(range.low, imperial),
                        size = 13, muted = true)
                }
            }
        }
        if (strip) {
            val count = (size.width / 51).coerceIn(2, 7)
            val reports = if (spec.daily) {
                forecast.days.drop(1).take(count).map {
                    Triple(it.date.format(DateTimeFormatter.ofPattern("EEE")), it.code, it.high)
                }
            } else {
                forecast.hours.filter { it.time > forecast.time }.take(count).map {
                    Triple(it.time.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h a")), it.code, it.degrees)
                }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(
                onClickLabel = if (spec.daily) "Show hourly forecast" else "Show daily forecast",
            ) { vm.editWidget(id) { it.copy(daily = !it.daily) } }.padding(vertical = 5.dp)) {
                reports.forEach { (label, code, temp) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        CardText(label, size = 11, muted = true)
                        Icon(weatherSymbol(code), weatherName(code), Modifier.padding(vertical = 2.dp).size(18.dp),
                            tint = LocalWidgetAccent.current)
                        CardText(temperature(temp, imperial), size = 14, weight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
fun AgendaCard(size: CardSize, sample: Boolean) {
    val host = activity
    val vm = model
    val day = LocalDaily.current
    val events = day.appointments
    if (!sample && (!vm.behavior.events || !host.can(Manifest.permission.READ_CALENDAR))) {
        EmptyCard(size, Builtin.Agenda.symbol, "Agenda", "Connect calendar") {
            if (host.can(Manifest.permission.READ_CALENDAR)) vm.options { it.copy(events = true) }
            else host.request(Manifest.permission.READ_CALENDAR)
        }
        return
    }
    val open = { vm.open(Page.Agenda) }
    Column(Modifier.fillMaxSize().padding(horizontal = size.margin, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CardText("Agenda", Modifier.weight(1f).clickable(onClick = open), size = 17, bright = true, weight = FontWeight.SemiBold)
            CardButton(Icons.Outlined.Add, "New calendar event", filled = true, small = true) {
                host.startSafe(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI))
            }
        }
        if (events.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f).clickable(onClick = open), contentAlignment = Alignment.CenterStart) {
                CardText("No upcoming events", size = 14, muted = true, lines = 2)
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(events) { event ->
                    val date = when (event.day) {
                        day.today() -> "Today"
                        day.today().plusDays(1) -> "Tomorrow"
                        else -> event.day.format(DateTimeFormatter.ofPattern("EEE d"))
                    }
                    val time = host.eventTime(event)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { host.showEvent(event) }
                        .heightIn(min = 50.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!size.narrow) {
                            Column(Modifier.width(78.dp)) {
                                CardText(time, bright = true, weight = FontWeight.Medium, size = 14)
                                CardText(date, muted = true, size = 12)
                            }
                            Box(Modifier.width(3.dp).height(31.dp).clip(CircleShape).background(LocalWidgetAccent.current.copy(.52f)))
                            Spacer(Modifier.width(11.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            CardText(event.title, size = 15, weight = FontWeight.Medium)
                            if (size.narrow) CardText("$date $time", size = 12, muted = true)
                            else if (event.location.isNotBlank()) CardText(event.location, size = 12, muted = true)
                        }
                    }
                }
            }
        }
    }
}

/** Calendar dots are local-only and cover the displayed month, independently of the agenda's horizon. */
@SuppressLint("MissingPermission")
private fun datesWithEvents(host: MainActivity, month: YearMonth, behavior: Behavior): Set<LocalDate> {
    val zone = ZoneId.systemDefault()
    val first = month.atDay(1)
    val last = month.atEndOfMonth()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(uri, first.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
    ContentUris.appendId(uri, last.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli())
    val columns = arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_ID)
    return runCatching {
        buildSet {
            host.contentResolver.query(uri.build(), columns, "visible=1 AND (selfAttendeeStatus IS NULL OR selfAttendeeStatus!=2)",
                null, null)?.use { cursor ->
                while (size < month.lengthOfMonth() && cursor.moveToNext()) {
                    if (cursor.getLong(3) in behavior.excludedCalendars) continue
                    val allDay = cursor.getInt(2) != 0
                    if (allDay && !behavior.allDayEvents) continue
                    val eventZone = if (allDay) ZoneOffset.UTC else zone
                    val start = Instant.ofEpochMilli(cursor.getLong(0)).atZone(eventZone).toLocalDate()
                    val end = Instant.ofEpochMilli(cursor.getLong(1) - 1).atZone(eventZone).toLocalDate()
                    var day = maxOf(start, first)
                    while (day <= minOf(last, maxOf(end, start))) {
                        add(day)
                        day = day.plusDays(1)
                    }
                }
            }
        }
    }.getOrDefault(emptySet())
}

@Composable
fun MonthCard(size: CardSize, active: Boolean, sample: Boolean) {
    val vm = model
    val host = activity
    val day = LocalDaily.current
    val today = day.today()
    val locale = Locale.getDefault()
    val first = WeekFields.of(locale).firstDayOfWeek
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(today).plusMonths(offset.toLong())
    val start = (month.atDay(1).dayOfWeek.value - first.value + 7) % 7
    val rows = (start + month.lengthOfMonth() + 6) / 7
    val behavior = vm.behavior
    val enabled = active && behavior.events && host.can(Manifest.permission.READ_CALENDAR)
    val dots by produceState(emptySet(), month, enabled, day.now, day.calendarVersion, vm.resumeTick,
        behavior.allDayEvents, behavior.excludedCalendars) {
        value = when {
            sample -> setOf(6, 12, 14, 21).map { month.atDay(it) }.toSet()
            enabled -> withContext(Dispatchers.IO) { datesWithEvents(host, month, behavior) }
            else -> emptySet()
        }
    }
    val color = LocalWidgetAccent.current
    Column(Modifier.fillMaxSize().padding(horizontal = if (size.narrow) 4.dp else 10.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardButton(Icons.Outlined.ChevronLeft, "Previous month", small = true) { offset-- }
            Box(Modifier.weight(1f).height(36.dp).clickable(onClickLabel = "Return to today") { offset = 0 },
                contentAlignment = Alignment.Center) {
                CardNumber(month.format(DateTimeFormatter.ofPattern(if (size.width < 150) "MMM" else if (size.narrow)
                    "MMM yy" else "MMMM yyyy", locale)), 18)
            }
            CardButton(Icons.Outlined.ChevronRight, "Next month", small = true) { offset++ }
        }
        Row(Modifier.height(24.dp)) {
            repeat(7) { index ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    CardText(first.plus(index.toLong()).getDisplayName(TextStyle.NARROW_STANDALONE, locale), size = 12, muted = true)
                }
            }
        }
        repeat(rows) { row ->
            Row(Modifier.weight(1f)) {
                repeat(7) { column ->
                    val number = row * 7 + column - start + 1
                    if (number !in 1..month.lengthOfMonth()) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val date = month.atDay(number)
                        val selected = date == today
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                            .background(if (selected) color.copy(.22f) else Color.Transparent)
                            .semantics {
                                contentDescription = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy")) +
                                    if (date in dots) ", events" else ""
                                this.selected = selected
                            }.clickable {
                                val time = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                                host.startSafe(Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon()
                                    .appendPath("time").appendPath(time.toString()).build()))
                            }, contentAlignment = Alignment.Center) {
                            CardText(number.toString(), size = if (size.width < 150) 10 else if (size.narrow) 12 else 14,
                                weight = if (selected) FontWeight.Bold else FontWeight.Normal, bright = selected)
                            if (date in dots) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
                                .size(4.dp).clip(CircleShape).background(color))
                        }
                    }
                }
            }
        }
    }
}
