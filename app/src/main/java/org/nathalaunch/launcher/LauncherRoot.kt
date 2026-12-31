package org.nathalaunch.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs

val LocalNotices = compositionLocalOf { emptyList<Notice>() }
val LocalDigest = compositionLocalOf { emptyList<Notice>() }

@Composable
fun LauncherRoot() {
    val vm = model
    val host = activity
    KustomIntegration()
    val all by NotificationBridge.notices.collectAsStateWithLifecycle()
    val shown = if (vm.behavior.showNotifications) all.filter { it.pkg !in vm.setup.muted } else emptyList()
    val (digest, notices) = shown.partition {
        it.pkg in vm.setup.summaries || (vm.behavior.summarizeSilent && it.silent)
    }
    val start = !vm.setup.ready
    val page = vm.current
    val home = rememberLazyListState()
    val touch = host.widgets.touch
    BackHandler(enabled = vm.selectedWidget != null || touch.drag != null ||
        page != null || vm.allApps || vm.wantsRole || (vm.defaultHome && !start)) {
        when {
            touch.drag != null || touch.resizing != null -> touch.cancel()
            vm.selectedWidget != null -> vm.selectWidget(null)
            page != null -> vm.back()
            vm.wantsRole -> vm.wantsRole = false
            else -> vm.home()
        }
    }
    CompositionLocalProvider(LocalNotices provides notices, LocalDigest provides digest, LocalWave provides remember { WaveMotion() }) {
        Box(Modifier.fillMaxSize().watchWidgetDrag(home)) {
            if (!vm.loaded) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = accent)
                }
            } else {
                if (start) FavoriteEditor(firstRun = true)
                else {
                    val hidden = page?.page == Page.Search || page?.page == Page.Favorites
                    val desktop = if (page == null && vm.selectedWidget == null) Modifier else Modifier.clearAndSetSemantics { }
                    Box(desktop.graphicsLayer { alpha = if (hidden) 0f else 1f }) { Desktop(home) }
                }
                if (page != null) {
                    val holder = rememberSaveableStateHolder()
                    val keys = remember { mutableSetOf<String>() }
                    val stack = vm.panelStack.mapIndexed { i, panel -> "$i/" + panel.page.name + "/" + panel.id }
                    SideEffect {
                        (keys - stack.toSet()).forEach { holder.removeState(it); keys.remove(it) }
                        keys.add(stack.last())
                    }
                    holder.SaveableStateProvider(stack.last()) {
                        if (page.page == Page.WidgetPicker) {
                            // Keep the gallery's pointer stream alive until the drag ends.
                            Box(Modifier.graphicsLayer { alpha = if (touch.drag == null) 1f else 0f }) { PanelHost(page) }
                        } else PanelHost(page)
                    }
                }
                HomeWidgetOverlay(home)
                if (vm.wantsRole && !vm.defaultHome) {
                    AlertDialog(
                        onDismissRequest = { vm.wantsRole = false },
                        icon = { Icon(Icons.Outlined.Home, null) },
                        title = { Text("Use Nathalaunch as Home?") },
                        text = { Text("Choose Nathalaunch in the Android Home app picker. You can switch back in Android settings at any time.") },
                        confirmButton = { TextButton(onClick = host::chooseHome) { Text("Choose Home") } },
                        dismissButton = { TextButton(onClick = { vm.wantsRole = false }) { Text("Try it first") } },
                    )
                }
            }
        }
    }
}

private data class ListLine(val section: String, val items: List<Entry> = emptyList())

@Composable
private fun Desktop(home: LazyListState) {
    val host = activity
    val vm = model
    val dir = directory
    val wide = LocalWide.current
    val apps = rememberLazyListState()
    val lines = remember(dir.sections, wide) {
        buildList {
            dir.sections.forEach { (key, group) ->
                add(ListLine(key))
                group.chunked(if (wide) 2 else 1).forEach { add(ListLine(key, it)) }
            }
        }
    }
    val starts = remember(lines) {
        lines.mapIndexedNotNull { i, line -> if (line.items.isEmpty()) line.section to i else null }.toMap()
    }
    val letters = remember(starts) { listOf(STAR) + starts.keys + END }
    val active by remember(lines) {
        derivedStateOf {
            if (!vm.allApps) STAR else if (!apps.canScrollForward && apps.canScrollBackward) END
            else lines.getOrNull(apps.firstVisibleItemIndex)?.section
        }
    }
    LaunchedEffect(vm.homeTick) {
        if (vm.homeTick > 0) home.scrollToItem(0)
    }
    LaunchedEffect(vm.appListTick) {
        if (vm.appListTick > 0) apps.scrollToItem(0)
    }
    val tint by animateFloatAsState(if (vm.allApps) .28f else 0f, tween(180), label = "List contrast")
    val mask = if (vm.look.lightText) Color.Black else Color.White
    val focus = remember { FocusRequester() }
    LaunchedEffect(vm.current) { if (vm.current == null) focus.requestFocus() }
    Box(Modifier.fillMaxSize().background(mask.copy(alpha = tint))
        .onPreviewKeyEvent { host.handleLauncherKey(it.nativeKeyEvent) }
        .focusRequester(focus).focusable()) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val side = if (wide) maxWidth * .085f else maxOf(44.dp, maxWidth * .118f)
            val height = maxHeight
            val railPadding = if (wide) 16.dp else 0.dp
            val col = if (vm.allApps) apps else home
            val gestures = Modifier.fillMaxSize().launchGestures(vm, host, dir, col)
            if (!vm.allApps) {
                val favoriteTop = height * (vm.look.topSpace / 100f)
                FavoriteColumn(home, gestures, PaddingValues(side, favoriteTop, side, 108.dp))
            } else {
                LazyColumn(
                    modifier = gestures,
                    state = apps,
                    contentPadding = PaddingValues(side, 0.dp, side, 105.dp),
                ) {
                    items(lines.size, key = { i -> lines[i].items.firstOrNull()?.id ?: "header-" + lines[i].section }) { i ->
                        val line = lines[i]
                        if (line.items.isEmpty()) {
                            Text(line.section, fontFamily = face, color = accent, fontSize = 25.sp,
                                modifier = Modifier.followWave().padding(top = 14.dp, bottom = 8.dp), style = LocalTextStyle.current.copy(shadow = shadow))
                        } else AppLine(line.items, wide)
                    }
                    item("footer") { ListFooter() }
                }
            }
            val arranging = vm.selectedWidget != null || host.widgets.touch.drag != null
            if (!arranging) WaveRails(constraints.maxWidth.toFloat(), letters, vm.focusedLetter ?: active) { group ->
                when (group) {
                    STAR -> {
                        vm.allApps = false
                        home.requestScrollToItem(0)
                    }
                    END -> {
                        vm.allApps = true
                        apps.requestScrollToItem(lines.size)
                    }
                    else -> {
                        vm.allApps = true
                        apps.requestScrollToItem(starts[group] ?: 0)
                    }
                }
                vm.focusedLetter = group
            }
            LaunchedEffect(col, col.isScrollInProgress) {
                if (col.isScrollInProgress) vm.focusedLetter = null
            }
            if (vm.look.quickButton && !vm.allApps && !arranging) {
                val left = vm.look.alphabet == LetterSide.Left
                QuickButton(Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd)
                    .padding(horizontal = 27.dp + railPadding, vertical = 23.dp))
            }
        }
    }
}

private fun Modifier.launchGestures(vm: LauncherModel, host: MainActivity, dir: Directory, list: LazyListState) =
    pointerInput(list, dir, vm.behavior.swipeSearch, vm.behavior.swipeShade) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val canUp = list.canScrollForward
            val canDown = list.canScrollBackward
            var moved = false
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                val delta = change.position - down.position
                if (abs(delta.x) > 30.dp.toPx() && abs(delta.x) > abs(delta.y)) moved = true
                if (!change.pressed) {
                    if (host.widgets.lastTouch == down.uptimeMillis || vm.selectedWidget != null || vm.current != null) break
                    if (moved || abs(delta.y) < abs(delta.x) * 1.5f || change.uptimeMillis - down.uptimeMillis > 1050) break
                    val up = delta.y < 0
                    val room = if (up) canUp else canDown
                    val distance = if (room) maxOf(size.height * .32f, 156.dp.toPx()) else 68.dp.toPx()
                    if (abs(delta.y) < distance) break
                    if (up && vm.behavior.swipeSearch) vm.open(Page.Search)
                    if (!up && !canDown && vm.allApps) vm.home()
                    else if (!up && vm.behavior.swipeShade) host.action(SHADE, dir)
                    break
                }
            }
        }
    }

@Composable
private fun FavoriteColumn(state: LazyListState, modifier: Modifier, padding: PaddingValues) {
    val vm = model
    val dir = directory
    val wide = LocalWide.current
    val daily = LocalDaily.current
    val entries = dir.homeEntries(vm.setup, vm.usage, daily.headphones)
    val digest = LocalDigest.current
    val controller = activity.widgets
    val cards = vm.setup.headerCards(wide, controller::selected)
    val rows = buildList {
        val setup = vm.setup
        if (setup.popup(ABOVE_WIDGETS).widgets.isNotEmpty()) add(HomeRow(ABOVE_WIDGETS))
        add(HomeRow("header"))
        if (setup.popup(HOME).widgets.isNotEmpty()) add(HomeRow(HOME))
        if (Builtin.Music !in cards && daily.player != null) add(HomeRow("media"))
        val gaps = setup.widgetGaps().iterator()
        fun nextGap() = if (gaps.hasNext()) gaps.next() else null
        var gap = nextGap()
        var count = 0
        for (row in entries.chunked(if (wide) 2 else 1)) {
            val before = if (count == 0) HOME else favoriteGap(count)
            count += row.size
            val after = if (count == entries.size) BELOW_WIDGETS else favoriteGap(count)
            add(HomeRow(row.first().id, row, before, after))
            while (gap != null && checkNotNull(gap.gapIndex()) <= count) {
                add(HomeRow(gap))
                gap = nextGap()
            }
        }
        if (entries.isEmpty()) add(HomeRow("empty", before = HOME, after = BELOW_WIDGETS))
        // A shorter favorites list must never strand a widget.
        while (gap != null) {
            add(HomeRow(gap))
            gap = nextGap()
        }
        if (setup.popup(BELOW_WIDGETS).widgets.isNotEmpty()) add(HomeRow(BELOW_WIDGETS))
        if (digest.isNotEmpty() && (!vm.behavior.scheduledSummary || daily.now >= vm.behavior.summaryDue)) {
            add(HomeRow("digest"))
        }
    }
    SideEffect { controller.touch.rows = rows }
    val list = modifier.onGloballyPositioned { controller.touch.viewport = it.boundsInRoot() }
    LazyColumn(list, state = state, contentPadding = padding) {
        items(rows, key = { it.key }) { row ->
            when (row.key) {
                "header" -> HomeHeader(cards)
                "media" -> daily.player?.let { MediaCard(it) }
                "empty" -> {
                    HomeLink(Icons.Outlined.Add, "Choose favorites") { vm.open(Page.Favorites) }
                    HomeLink(Icons.Outlined.Apps, "All apps") { vm.showAllApps() }
                }
                "digest" -> HomeLink(Icons.Outlined.NotificationsNone, "Notification summary (" + digest.size + ")") {
                    vm.open(Page.Shade, "digest")
                }
                else -> if (row.apps.isEmpty()) WidgetStack(row.key) else AppLine(row.apps, wide, favorite = true)
            }
        }
    }
}

@Composable
private fun AppLine(items: List<Entry>, wide: Boolean, favorite: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        items.forEach { item -> Box(Modifier.weight(1f)) { AppRow(item, favorite = favorite) } }
        if (wide && items.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ListFooter() {
    val host = activity
    val vm = model
    val dir = directory
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        dir.profiles.filterNot { it.privateSpace && (vm.behavior.hidePrivateSpace || (it.quiet && it.hideLocked)) }.forEach { profile ->
            val title = if (profile.privateSpace) "Private space" else "Work profile"
            HomeLink(if (profile.quiet) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                title + if (profile.quiet) "  /  Unlock" else "  /  Lock") { host.profileMode(profile) }
            if (profile.privateSpace && !profile.quiet) {
                dir.privateApps.filter { it.profile == profile }.forEach { AppRow(it) }
                HomeLink(Icons.Outlined.Shield, "Private space options") { vm.open(Page.PrivateSpace) }
            }
        }
        HomeLink(Icons.Outlined.Search, "Search") { vm.open(Page.Search) }
        HomeLink(Icons.Outlined.StarOutline, "Edit favorites") { vm.open(Page.Favorites) }
        HomeLink(Icons.Outlined.Settings, "Nathalaunch settings") { vm.open(Page.Settings) }
        HomeLink(Icons.Outlined.Tune, "Android settings") { host.startSafe(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)) }
    }
}

@Composable
private fun QuickButton(modifier: Modifier) {
    val host = activity
    val vm = model
    val dir = directory
    val key = vm.behavior.quickTap
    val target = dir.entries[key]?.takeUnless { it.privateSpace }
    val label = target?.title ?: actionNames[key] ?: "Quick action"
    Box(
        modifier.size(54.dp).shadow(5.dp, CircleShape).clip(CircleShape)
            .background(if (target != null) MaterialTheme.colorScheme.surface else accent)
            .semantics { contentDescription = label }
            .pointerInput(vm.behavior.quickSwipe, dir) {
                var dy = 0f
                detectVerticalDragGestures(
                    onDragStart = { dy = 0f },
                    onDragEnd = { if (dy < -32.dp.toPx()) host.action(vm.behavior.quickSwipe, dir) },
                ) { change, amount -> change.consume(); dy += amount }
            }
            .combinedClickable(onClick = { host.action(key, dir) }, onLongClick = { vm.open(Page.Button) }),
        contentAlignment = Alignment.Center,
    ) {
        if (target != null) AppIcon(target, 35.dp, true)
        else Icon(actionIcon(key), null, Modifier.size(25.dp), tint = MaterialTheme.colorScheme.onPrimary)
    }
}
