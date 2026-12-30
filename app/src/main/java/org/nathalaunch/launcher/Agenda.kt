package org.nathalaunch.launcher

import android.Manifest
import android.content.Context
import android.provider.CalendarContract.Calendars
import androidx.core.content.edit
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun WeatherSettings() {
    val vm = model
    val host = activity
    val b = vm.behavior
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var cities by remember { mutableStateOf(emptyList<Place>()) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun search() {
        if (busy || query.isBlank()) return
        keyboard?.hide()
        busy = true
        status = ""
        val term = query
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { Weather.cities(term) } }
            cities = result.getOrDefault(emptyList())
            status = when {
                result.isFailure -> "Could not reach Open-Meteo. Try again later."
                cities.isEmpty() -> "No places found. Try a nearby city."
                else -> ""
            }
            busy = false
        }
    }
    Hint("Search sends the city name to Open-Meteo. Forecasts use the selected coordinates. " +
        "Use current area sends a rounded, one-time location.")
    if (b.weather != null) {
        Option(Icons.Outlined.LocationOn, b.weather.name, "Tap to turn weather off", checked = true) {
            vm.options { it.copy(weather = null) }
            host.getSharedPreferences("forecast", Context.MODE_PRIVATE).edit { clear() }
        }
        Option(Icons.Outlined.Thermostat, "Fahrenheit", if (b.fahrenheit) "°F" else "°C", b.fahrenheit) {
            vm.options { it.copy(fahrenheit = !b.fahrenheit) }
        }
        Option(Icons.Outlined.WbSunny, "View forecast") { vm.open(Page.Agenda) }
    }
    OutlinedTextField(query, { query = it.take(100) }, Modifier.fillMaxWidth().padding(10.dp), singleLine = true,
        label = { Text("Search cities") }, trailingIcon = {
            IconButton(onClick = ::search, enabled = !busy) { Icon(Icons.Outlined.Search, "Look up city") }
        }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { search() }))
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (status.isNotEmpty()) Hint(status)
    cities.forEach { place ->
        Option(Icons.Outlined.Place, place.name, selected = place == b.weather) {
            vm.options { it.copy(weather = place) }
            cities = emptyList()
            query = ""
        }
    }
    Option(Icons.Outlined.MyLocation, "Use current area") { host.locateWeather() }
    Attribution()
}

@Composable
private fun Attribution() {
    val host = activity
    TextButton(onClick = { host.web("https://open-meteo.com/") }) { Text("Weather by Open-Meteo") }
    TextButton(onClick = { host.web("https://www.geonames.org/") }) { Text("Location data by GeoNames") }
}

@android.annotation.SuppressLint("MissingPermission")
@Composable
fun CalendarSettings() {
    val host = activity
    val vm = model
    val behavior = vm.behavior
    if (!behavior.events || !host.can(Manifest.permission.READ_CALENDAR)) {
        Option(Icons.Outlined.Event, "Allow calendar access") { host.request(Manifest.permission.READ_CALENDAR) }
        return
    }
    Option(Icons.Outlined.Today, "All-day events", checked = behavior.allDayEvents) {
        vm.options { it.copy(allDayEvents = !it.allDayEvents) }
    }
    Caption("Visible calendars")
    val calendars by produceState<List<Pair<Long, String>>?>(null, vm.resumeTick) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val fields = arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME)
                buildList {
                    host.contentResolver.query(Calendars.CONTENT_URI, fields, "visible=1", null,
                        Calendars.CALENDAR_DISPLAY_NAME)?.use { cursor ->
                        while (cursor.moveToNext()) add(cursor.getLong(0) to (cursor.getString(1) ?: "Calendar"))
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
    if (calendars == null) LinearProgressIndicator(Modifier.fillMaxWidth())
    else if (calendars.isNullOrEmpty()) Hint("No visible calendars were found on this device.")
    calendars.orEmpty().forEach { (id, name) ->
        Option(Icons.Outlined.CalendarToday, name, checked = id !in behavior.excludedCalendars) {
            vm.options { it.copy(excludedCalendars = it.excludedCalendars.toggle(id)) }
        }
    }
    Hint("This filters Home and Agenda only. Your calendar apps keep their own settings.")
}

@Composable
fun AgendaPanel() {
    val vm = model
    val host = activity
    val daily = LocalDaily.current
    val b = vm.behavior
    val forecast = daily.forecast
    val date = LocalDate.now()
    val time = DateTimeFormatter.ofPattern(if (host.hours24(vm.look.format)) "HH:mm" else "h a")
    if (b.weather != null) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(b.weather.name, Modifier.weight(1f), fontSize = 19.sp)
            IconButton(enabled = !daily.checking, onClick = daily.refreshWeather) { Icon(Icons.Outlined.Refresh, "Update forecast") }
            IconButton(onClick = { vm.open(Page.Weather) }) { Icon(Icons.Outlined.Tune, "Weather settings") }
        }
        if (daily.checking) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (forecast != null) {
            if (forecast.stale) Hint("Offline forecast from " + forecast.time.format(DateTimeFormatter.ofPattern("EEE HH:mm")))
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(weatherSymbol(forecast.code), null, Modifier.size(36.dp), tint = accent)
                Spacer(Modifier.width(14.dp))
                Text(temperature(forecast.current, b.fahrenheit), fontSize = 40.sp)
                Spacer(Modifier.width(14.dp))
                Text(weatherName(forecast.code))
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                forecast.hours.forEach { hour ->
                    Column(Modifier.width(66.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(hour.time.format(time), fontSize = 13.sp)
                        Icon(weatherSymbol(hour.code), weatherName(hour.code), Modifier.padding(vertical = 10.dp), tint = accent)
                        Text(temperature(hour.degrees, b.fahrenheit))
                    }
                }
            }
            var expanded by rememberSaveable { mutableStateOf(false) }
            Option(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, "8-day forecast") {
                expanded = !expanded
            }
            forecast.days.take(if (expanded) forecast.days.size else 1).forEach { day ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (day.date == date) "Today" else day.date.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
                        Modifier.weight(1f))
                    Icon(weatherSymbol(day.code), weatherName(day.code), tint = accent)
                    Text(temperature(day.low, b.fahrenheit) + " / " + temperature(day.high, b.fahrenheit),
                        Modifier.width(110.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            Attribution()
        } else if (!daily.checking) Hint("Weather unavailable. Check your connection or try again later.")
    } else Option(Icons.Outlined.WbSunny, "Set up weather") { vm.open(Page.Weather) }
    Option(Icons.Outlined.CalendarToday, "Open calendar") { host.openCalendar() }
    if (b.events && host.can(Manifest.permission.READ_CALENDAR)) {
        Option(Icons.Outlined.FilterList, "Filter calendar events") { vm.open(Page.Calendars) }
        if (daily.appointments.isEmpty()) Hint("No upcoming events in the next week.")
        daily.appointments.groupBy { it.day }.forEach { (day, events) ->
            Caption(if (day == date) "Today" else day.format(DateTimeFormatter.ofPattern("EEEE, MMM d")))
            events.forEach { event ->
                Option(Icons.Outlined.Event, event.title, listOf(host.eventTime(event), event.location)
                    .filter(String::isNotBlank).joinToString("  /  ")) { host.showEvent(event) }
            }
        }
    } else Option(Icons.AutoMirrored.Outlined.EventNote, "Show upcoming events", "Read your on-device calendar.") {
        host.request(Manifest.permission.READ_CALENDAR)
    }
}
