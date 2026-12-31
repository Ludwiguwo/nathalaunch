package org.nathalaunch.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Shortcut
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs

@Composable
fun FavoriteEditor(firstRun: Boolean = false) {
    val vm = model
    val host = activity
    val dir = directory
    val selected = dir.favorites
    val keyboard = LocalSoftwareKeyboardController.current
    var filter by rememberSaveable { mutableStateOf("") }
    var typing by rememberSaveable { mutableStateOf(false) }
    var includeShortcuts by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val state = rememberLazyListState()
    val key = normalize(filter)
    val choices = remember(dir, key, includeShortcuts) {
        val entries = if (includeShortcuts) dir.shortcuts else dir.apps
        val available = entries.filter { it.label.searchRank(key) != Int.MAX_VALUE }
        Alphabet(java.util.Locale.getDefault()).groups(available.map { it.label }, emptyMap(), false)
            .mapValues { it.value.mapNotNull { label -> dir.entries[label.id] } }
    }
    val startCount = if (key.isEmpty() && selected.isNotEmpty()) selected.size + 1 else 0
    var index = startCount
    val anchors = choices.mapValues { (_, entries) -> index.also { index += entries.size + 1 } }
    val done: () -> Unit = {
        keyboard?.hide()
        if (firstRun) {
            vm.update { it.copy(ready = true) }
            vm.home()
            vm.wantsRole = !vm.defaultHome
        } else vm.back()
    }
    val overlay = if (vm.look.lightText) Color(0x63061120) else Color(0x84fffcf4)
    val wide = LocalWide.current
    Box(Modifier.fillMaxSize().background(overlay).windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        val inset = if (wide) 72.dp else 38.dp
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = inset, end = 20.dp, top = if (firstRun) 24.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (typing) {
                    BasicTextField(
                        filter, { filter = it; state.requestScrollToItem(0) },
                        Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Filter apps" },
                        singleLine = true, cursorBrush = SolidColor(accent),
                        textStyle = TextStyle(fontFamily = face, fontSize = 21.sp, color = ink),
                        decorationBox = { field ->
                            if (filter.isEmpty()) Text("Filter apps", color = ink.copy(.68f), fontSize = 21.sp)
                            field()
                        },
                    )
                    LaunchedEffect(Unit) { focus.requestFocus() }
                } else {
                    Text(if (firstRun) "Your favorites" else "Edit favorites",
                        Modifier.weight(1f), color = ink, fontFamily = face, fontWeight = FontWeight.Light,
                        fontSize = if (firstRun) 33.sp else 26.sp, lineHeight = 38.sp)
                }
                IconButton(onClick = { if (typing) { filter = ""; keyboard?.hide() }; typing = !typing }) {
                    Icon(if (typing) Icons.Outlined.Close else Icons.Outlined.Search, if (typing) "Clear filter" else "Filter apps", tint = ink)
                }
            }
            if (!typing) Text(if (firstRun) "Choose the apps you want on Home. Eight is a good start."
                else "Drag the handles to change the order.",
                Modifier.padding(start = inset, end = inset, top = 5.dp, bottom = 10.dp), color = ink.copy(.82f),
                fontFamily = face, fontSize = 15.sp, lineHeight = 21.sp)
            BoxWithConstraints(Modifier.weight(1f)) {
                LazyColumn(
                    Modifier.fillMaxSize(), state = state,
                    contentPadding = PaddingValues(start = inset, end = inset + 8.dp, top = 4.dp, bottom = 20.dp),
                ) {
                    if (startCount > 0) {
                        item("selected") { PickerSection("Selected") }
                        items(selected.size, key = { "chosen:" + selected[it].id }) { i ->
                            val item = selected[i]
                            Selectable(item, true, { vm.favorite(item) }, Modifier.animateItem()) {
                                DragHandle(item.id, vm.setup.favorites) { ids -> vm.update { it.copy(favorites = ids) } }
                            }
                        }
                    }
                    choices.forEach { (letter, group) ->
                        item("group:" + letter) { PickerSection(letter) }
                        items(group.size, key = { group[it].id }) { i ->
                            val item = group[i]
                            Selectable(item, item.id in vm.setup.favorites, { vm.favorite(item) })
                        }
                    }
                    item("end") {
                        if (choices.isEmpty()) Text("No matching apps", color = ink.copy(.75f), modifier = Modifier.padding(vertical = 22.dp))
                        if (dir.shortcuts.isNotEmpty()) HomeLink(Icons.AutoMirrored.Outlined.Shortcut,
                            if (includeShortcuts) "Show apps" else "Choose app shortcuts") {
                            includeShortcuts = !includeShortcuts
                            state.requestScrollToItem(0)
                        }
                        if (!firstRun) HomeLink(Icons.Outlined.CreateNewFolder, "Create folder") { vm.open(Page.NewFolder) }
                    }
                }
                WaveRails(constraints.maxWidth.toFloat(), listOf(STAR) + choices.keys + END, null) { letter ->
                    state.requestScrollToItem(when (letter) { STAR -> 0; END -> index; else -> anchors[letter] ?: 0 })
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = inset, end = 24.dp, top = 8.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (!firstRun) {
                    TextButton(onClick = { vm.open(Page.NewFolder) }) {
                        Icon(Icons.Outlined.CreateNewFolder, null)
                        Spacer(Modifier.width(10.dp))
                        Text("New folder")
                    }
                } else Text(if (selected.isEmpty()) "No apps selected" else selected.size.toString() + " selected",
                    color = ink, fontSize = 16.sp, fontFamily = face)
                Spacer(Modifier.weight(1f))
                Button(onClick = done, modifier = Modifier.heightIn(min = 50.dp)) {
                    Icon(Icons.Outlined.Check, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (firstRun && selected.isEmpty()) "Skip" else "Done", fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun PickerSection(text: String) {
    Text(text, color = accent, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, fontFamily = face,
        modifier = Modifier.followWave().padding(top = 17.dp, bottom = 8.dp))
}

@Composable
fun Selectable(
    item: Entry,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tail: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.followWave().fillMaxWidth().height(58.dp).clip(RoundedCornerShape(14.dp))
        .semantics(mergeDescendants = true) {
            role = Role.Checkbox
            toggleableState = ToggleableState(selected)
        }.clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null,
            Modifier.size(23.dp), tint = if (selected) accent else ink.copy(.65f))
        Spacer(Modifier.width(16.dp))
        AppIcon(item, 36.dp, true)
        Spacer(Modifier.width(16.dp))
        Text(item.title, Modifier.weight(1f), color = ink, fontFamily = face, fontSize = 17.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        tail()
    }
}

@Composable
fun <T> DragHandle(id: T, items: List<T>, onChange: (List<T>) -> Unit) {
    val current by rememberUpdatedState(items)
    val move by rememberUpdatedState(onChange)
    var drag by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    fun shift(step: Int): Boolean {
        val index = current.indexOf(id)
        if (index == -1 || index + step !in current.indices) return false
        move(current.move(index, index + step))
        return true
    }
    Box(Modifier.size(46.dp).zIndex(if (dragging) 2f else 0f)
        .graphicsLayer { translationY = drag }.clip(CircleShape)
        .background(if (dragging) accent.copy(.16f) else Color.Transparent)
        .semantics {
            contentDescription = "Reorder"
            customActions = listOf(CustomAccessibilityAction("Move up") { shift(-1) },
                CustomAccessibilityAction("Move down") { shift(1) })
        }
        .pointerInput(id) {
            val row = 58.dp.toPx()
            var order = current
            detectDragGestures(
                onDragStart = { dragging = true; order = current; drag = 0f },
                onDragEnd = { dragging = false; drag = 0f },
                onDragCancel = { dragging = false; drag = 0f },
            ) { change, distance ->
                change.consume()
                drag += distance.y
                while (abs(drag) > row * .54f) {
                    val index = order.indexOf(id)
                    val step = if (drag > 0) 1 else -1
                    if (index < 0 || index + step !in order.indices) { drag = 0f; break }
                    order = order.move(index, index + step)
                    drag -= row * step
                    move(order)
                }
            }
        }, contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.DragIndicator, null, tint = ink.copy(.82f)) }
}
