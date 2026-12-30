package org.nathalaunch.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
fun WidgetTextDialog(
    heading: String, initial: String, limit: Int, label: String, close: () -> Unit,
    multi: Boolean = false, allowBlank: Boolean = false, delete: (() -> Unit)? = null, save: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = close, title = { Text(heading) },
        text = {
            OutlinedTextField(text, { text = it.take(limit) }, Modifier.fillMaxWidth(),
                label = { Text(label) }, singleLine = !multi, minLines = if (multi) 4 else 1, maxLines = if (multi) 10 else 1,
                supportingText = { Text(text.length.toString() + " / " + limit) })
        },
        confirmButton = {
            TextButton(onClick = { save(text.trim()); close() }, enabled = allowBlank || text.isNotBlank()) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (delete != null) TextButton(onClick = { delete(); close() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = close) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun NoteCard(id: Int, spec: WidgetSpec, size: CardSize) {
    var writing by rememberSaveable(id) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().clickable(onClickLabel = "Edit note") { writing = true }
        .padding(horizontal = size.margin, vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardText(spec.title.ifBlank { "Quick note" }, Modifier.weight(1f), size = 16, bright = true, weight = FontWeight.Medium)
            Icon(Icons.Outlined.Edit, null, Modifier.size(19.dp), tint = LocalWidgetAccent.current)
        }
        Spacer(Modifier.height(7.dp))
        if (spec.note.isBlank()) CardText("Tap to write", size = 15, muted = true)
        else CardText(spec.note, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            size = if (size.narrow) 14 else 16, lines = Int.MAX_VALUE)
    }
    if (writing) NoteDialog(id, spec) { writing = false }
}

@Composable
fun NoteDialog(id: Int, spec: WidgetSpec, close: () -> Unit) {
    val vm = model
    WidgetTextDialog("Edit note", spec.note, 4000, "Note", close, multi = true, allowBlank = true) { note ->
        vm.editWidget(id) { it.copy(note = note) }
    }
}

@Composable
fun ChecklistCard(id: Int, spec: WidgetSpec, size: CardSize) {
    val vm = model
    var editing by rememberSaveable(id) { mutableStateOf<Int?>(null) }
    val complete = spec.tasks.count { it.done }
    Column(Modifier.fillMaxSize().padding(horizontal = if (size.narrow) 4.dp else 10.dp, vertical = 7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CardText(spec.title.ifBlank { "Checklist" }, Modifier.padding(start = 5.dp).weight(1f),
                size = if (size.narrow) 14 else 16, bright = true, weight = FontWeight.Medium)
            if (spec.tasks.isNotEmpty() && !size.narrow) {
                CardText("$complete/" + spec.tasks.size, Modifier.padding(end = 8.dp), 13, muted = true)
            }
            if (spec.tasks.size < 100) CardButton(Icons.Outlined.Add, "Add task", filled = true, small = true) { editing = -1 }
        }
        if (spec.tasks.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f).clickable { editing = -1 }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart) { CardText("Add your first task", lines = 2, muted = true) }
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(spec.tasks) { index, task ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp))
                            .semantics {
                                role = Role.Checkbox
                                toggleableState = androidx.compose.ui.state.ToggleableState(task.done)
                            }.clickable {
                                vm.editWidget(id) { it.copy(tasks = it.tasks.mapIndexed { i, t ->
                                    if (i == index) t.copy(done = !t.done) else t
                                }) }
                            }.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (task.done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                null, Modifier.size(if (size.narrow) 17.dp else 21.dp), tint = LocalWidgetAccent.current)
                            Spacer(Modifier.width(6.dp))
                            Text(task.text, fontFamily = face, fontSize = if (size.narrow) 13.sp else 15.sp,
                                color = LocalContentColor.current.copy(alpha = if (task.done) .6f else 1f),
                                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp,
                                textDecoration = if (task.done) TextDecoration.LineThrough else null)
                        }
                        CardButton(Icons.Outlined.Edit, "Edit task " + (index + 1), small = true) { editing = index }
                    }
                }
            }
        }
    }
    editing?.let { index -> TaskDialog(id, spec, index) { editing = null } }
}

@Composable
fun TaskDialog(id: Int, spec: WidgetSpec, index: Int, close: () -> Unit) {
    val vm = model
    val task = spec.tasks.getOrNull(index)
    WidgetTextDialog(if (task == null) "New task" else "Edit task", task?.text.orEmpty(), 160, "Task", close,
        delete = if (task == null) null else ({
            vm.editWidget(id) { it.copy(tasks = it.tasks.filterIndexed { i, _ -> i != index }) }
        })) { text ->
        vm.editWidget(id) { current ->
            val next = if (task == null) (listOf(WidgetTask(text)) + current.tasks).take(100)
                else current.tasks.mapIndexed { i, t -> if (i == index) t.copy(text = text) else t }
            current.copy(tasks = next)
        }
    }
}

@Composable
fun CountdownCard(id: Int, spec: WidgetSpec, size: CardSize) {
    var choosing by rememberSaveable(id) { mutableStateOf(false) }
    val remaining = spec.daysFrom(LocalDaily.current.today())
    if (remaining == null || spec.date == null) {
        EmptyCard(size, Builtin.Countdown.symbol, spec.title.ifBlank { "Countdown" }, "Pick a date") { choosing = true }
    } else {
        val date = LocalDate.ofEpochDay(spec.date)
        Column(Modifier.fillMaxSize().clickable(onClickLabel = "Choose date") { choosing = true }
            .padding(horizontal = size.margin, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
            CardText(spec.title.ifBlank { if (remaining < 0) "Days since" else "Countdown" },
                size = 15, bright = true, weight = FontWeight.Medium)
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f, fill = false)) { CardNumber(if (remaining == 0L) "Today" else abs(remaining).toString(), 64) }
                if (remaining != 0L) {
                    val unit = if (abs(remaining) == 1L) "day" else "days"
                    CardText(unit + if (remaining < 0) " ago" else if (size.narrow) "" else " left",
                        Modifier.padding(start = 7.dp), size = if (size.narrow) 13 else 17)
                }
            }
            if (!size.compact) CardText(date.format(DateTimeFormatter.ofPattern(if (size.narrow) "MMM d, yy" else "EEEE, MMM d, yyyy")),
                size = 14, muted = true)
        }
    }
    if (choosing) CountdownDateDialog(id, spec) { choosing = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountdownDateDialog(id: Int, spec: WidgetSpec, close: () -> Unit) {
    val vm = model
    val date = spec.date?.let { LocalDate.ofEpochDay(it) } ?: LocalDaily.current.today()
    val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(onDismissRequest = close, confirmButton = {
        TextButton(onClick = {
            state.selectedDateMillis?.let { millis ->
                val selected = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                vm.editWidget(id) { it.copy(date = selected.toEpochDay()) }
            }
            close()
        }, enabled = state.selectedDateMillis != null) { Text("Save") }
    }, dismissButton = { TextButton(onClick = close) { Text("Cancel") } }) {
        DatePicker(state)
    }
}

@Composable
fun ShelfCard(id: Int, spec: WidgetSpec, size: CardSize, sample: Boolean) {
    val dir = directory
    val host = activity
    var choosing by rememberSaveable(id) { mutableStateOf(false) }
    val apps = if (sample) dir.visible.filterNot { it.folder }.take(4) else spec.apps.mapNotNull(dir.entries::get)
    if (apps.isEmpty()) {
        EmptyCard(size, Builtin.Launchpad.symbol, spec.title.ifBlank { "App shelf" }, "Choose apps") { choosing = true }
    } else {
        Column(Modifier.fillMaxSize().padding(horizontal = if (size.narrow) 4.dp else 10.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CardText(spec.title.ifBlank { "App shelf" }, Modifier.weight(1f), size = 15, bright = true, weight = FontWeight.Medium)
                CardButton(Icons.Outlined.Edit, "Choose apps", small = true) { choosing = true }
            }
            val across = ((size.width - 14) / 55).coerceIn(2, 8)
            val labels = size.height > 120 && size.width >= 145
            val rows = apps.chunked(across)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                items(rows.size) { index ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        rows[index].forEach { app ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .semantics { if (!labels) contentDescription = app.title }
                                .clickable { host.launch(app) }.padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                AppIcon(app, if (labels) 40.dp else 34.dp, forceVisible = true)
                                if (labels) CardText(app.title, Modifier.padding(top = 5.dp), size = 11)
                            }
                        }
                        repeat(across - rows[index].size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    if (choosing) ShelfDialog(id, spec) { choosing = false }
}

@Composable
fun FocusCard(id: Int, spec: WidgetSpec, size: CardSize, active: Boolean) {
    val vm = model
    val now = widgetNow(active && spec.endMillis > 0 && spec.endMillis > LocalDaily.current.now)
    val running = spec.endMillis > now
    val done = spec.endMillis in 1..now
    val seconds = (spec.remaining(now) + 999) / 1000
    val label = when {
        done -> "Session complete"
        spec.pausedMillis > 0 -> "Paused"
        else -> spec.title.ifBlank { "Focus" }
    }
    val action = when {
        running -> "Pause timer"
        spec.pausedMillis > 0 -> "Resume timer"
        else -> "Start timer"
    }
    Column(Modifier.fillMaxSize().padding(horizontal = size.margin, vertical = 10.dp),
        verticalArrangement = Arrangement.Center) {
        CardText(label, size = 15, weight = FontWeight.Medium, bright = true)
        val vertical = size.narrow && !size.compact
        if (vertical) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { CardNumber(timerText(seconds), 44) }
        }
        Row(Modifier.fillMaxWidth().then(if (vertical) Modifier.padding(bottom = 5.dp) else Modifier.weight(1f)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
            if (!vertical) Box(Modifier.weight(1f)) { CardNumber(timerText(seconds), 52) }
            CardButton(if (running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, action, filled = true, small = size.narrow) {
                vm.editWidget(id) { it.toggleTimer(System.currentTimeMillis()) }
            }
            CardButton(Icons.Outlined.RestartAlt, "Reset timer", small = size.narrow) {
                vm.editWidget(id) { it.resetTimer() }
            }
        }
        ProgressStrip(1f - spec.remaining(now).toFloat() / spec.durationMillis)
    }
}

private fun timerText(seconds: Long) = (seconds / 60).toString().padStart(2, '0') + ":" +
    (seconds % 60).toString().padStart(2, '0')
