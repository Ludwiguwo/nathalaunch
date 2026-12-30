package org.nathalaunch.launcher

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

val actionNames = linkedMapOf(
    SEARCH to "Search", ALL_APPS to "All apps", SETTINGS to "Nathalaunch settings", AGENDA to "Agenda",
    "alarms" to "Clock", "calendar" to "Calendar", SHADE to "Notifications", LOCK to "Lock screen", NONE to "Nothing",
)

fun actionIcon(id: String) = when (id) {
    SETTINGS -> Icons.Outlined.Settings
    ALL_APPS -> Icons.Outlined.Apps
    AGENDA -> Icons.AutoMirrored.Outlined.EventNote
    SHADE -> Icons.Outlined.NotificationsNone
    LOCK -> Icons.Outlined.Lock
    "alarms" -> Icons.Outlined.Alarm
    "calendar" -> Icons.Outlined.CalendarToday
    NONE -> Icons.Outlined.DoNotDisturb
    else -> Icons.Outlined.Search
}

@Composable
fun AppRow(item: Entry, favorite: Boolean = false, inPanel: Boolean = false) {
    val vm = model
    val host = activity
    val look = vm.look
    val notices = if (item.profile?.user != android.os.Process.myUserHandle() || item.shortcut != null)
        emptyList() else LocalNotices.current.filter { it.pkg == item.pkg }
    val popup = vm.setup.popup(item.id)
    val indicator = popup.members.isNotEmpty() || popup.widgets.isNotEmpty()
    val preview = if (vm.behavior.previews) notices.firstOrNull()?.preview.orEmpty() else ""
    val showIcon = inPanel || look.icons != IconStyle.Hidden
    val size = if (inPanel) 36.dp else look.iconSize.dp
    val height = if (inPanel) 56.dp else maxOf(look.rowHeight.dp, size + 8.dp)
    val showLabel = !favorite || look.labels || !showIcon
    val foreground = if (inPanel) MaterialTheme.colorScheme.onSurface else ink
    val open = { if (!item.privateSpace) vm.open(Page.Popup, item.id) else host.showInfo(item) }
    val dismiss = { notices.forEach { it.dismiss() } }
    val currentDismiss by rememberUpdatedState(dismiss)
    var dx by remember(item.id) { mutableFloatStateOf(0f) }
    val offset by animateFloatAsState(dx, label = "Row swipe")
    Row(
        Modifier.then(if (inPanel) Modifier else Modifier.followWave()).fillMaxWidth().heightIn(min = height).clip(RoundedCornerShape(15.dp))
            .semantics(mergeDescendants = true) {
                if (!showLabel) contentDescription = item.title
                customActions = buildList {
                    add(CustomAccessibilityAction("Open pop-up") { open(); true })
                    if (notices.isNotEmpty()) add(CustomAccessibilityAction("Dismiss notifications") { dismiss(); true })
                }
            }
            .pointerInput(item.id, item.privateSpace) {
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = {
                        if (dx > 31.dp.toPx()) open()
                        else if (dx < -31.dp.toPx()) currentDismiss()
                        dx = 0f
                    },
                    onDragCancel = { dx = 0f },
                ) { change, amount ->
                    change.consume()
                    dx = (dx + amount).coerceIn(-74.dp.toPx(), 74.dp.toPx())
                }
            }
            .combinedClickable(
                onClick = { host.launch(item) },
                onLongClickLabel = "App options",
                onLongClick = {
                    if (item.privateSpace) host.showInfo(item) else vm.open(Page.Actions, item.id)
                },
            )
            .graphicsLayer { translationX = offset * .69f; alpha = 1f - (abs(offset) / 1400f).coerceAtMost(.25f) }
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showIcon) {
            Box {
                AppIcon(item, size, inPanel)
                if (notices.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).size(10.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape).padding(1.5.dp).background(accent, CircleShape))
            }
            Spacer(Modifier.width(if (inPanel) 16.dp else 22.dp))
        }
        Column(Modifier.weight(1f)) {
            if (showLabel) Text(item.title, color = foreground, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontFamily = face, fontSize = (if (inPanel) 17 else look.fontSize).sp,
                style = LocalTextStyle.current.copy(shadow = if (inPanel) null else shadow))
            if (preview.isNotBlank()) Text(preview, color = foreground.copy(.83f), maxLines = 1,
                overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontFamily = face,
                style = LocalTextStyle.current.copy(shadow = if (inPanel) null else shadow))
        }
        when {
            notices.size > 1 -> Text(notices.size.toString(), color = accent, fontSize = 13.sp)
            indicator && !item.folder -> Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                "Pop-up available", Modifier.size(19.dp), tint = foreground.copy(.62f))
        }
    }
}

@Composable
fun HomeLink(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.followWave().fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(15.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(model.look.iconSize.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(22.dp))
        Text(label, color = ink, fontFamily = face, fontSize = 17.sp, style = LocalTextStyle.current.copy(shadow = shadow))
    }
}

@Composable
fun Option(
    icon: ImageVector,
    title: String,
    detail: String? = null,
    checked: Boolean? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val color = if (selected) scheme.primary else scheme.onSurface
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .then(if (selected) Modifier.background(scheme.primaryContainer) else Modifier)
        .semantics { if (checked != null) { role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(checked) } }
        .clickable(onClick = onClick)
        .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = scheme.primary)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = color, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp)
            if (!detail.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(detail, color = scheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        if (checked != null) {
            Spacer(Modifier.width(10.dp))
            Switch(checked = checked, onCheckedChange = null)
        } else if (selected) Icon(Icons.Outlined.Check, null, tint = scheme.primary)
    }
}

@Composable
fun Caption(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 12.dp, top = 23.dp, bottom = 8.dp), fontSize = 14.sp)
}

@Composable
fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 14.sp, lineHeight = 21.sp)
}

@Composable
fun RangeSetting(title: String, value: Int, limits: IntRange, unit: String = "", change: (Int) -> Unit) {
    var pending by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, modifier = Modifier.weight(1f), fontSize = 16.sp)
            Text(pending.toInt().toString() + unit, color = MaterialTheme.colorScheme.primary)
        }
        Slider(pending, onValueChange = { pending = it },
            valueRange = limits.first.toFloat()..limits.last.toFloat(), onValueChangeFinished = { change(pending.toInt()) })
    }
}

@Composable
fun Header(title: String, back: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
        Text(title, fontSize = 21.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 6.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}
