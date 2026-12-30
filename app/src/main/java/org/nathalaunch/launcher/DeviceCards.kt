package org.nathalaunch.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DeviceCard(size: CardSize, sample: Boolean) {
    val host = activity
    val day = LocalDaily.current
    var battery by remember { mutableIntStateOf(day.battery) }
    var charging by remember { mutableStateOf(false) }
    DisposableEffect(host, sample) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (level >= 0 && scale > 0) battery = level * 100 / scale
                charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            }
        }
        if (!sample) ContextCompat.registerReceiver(host, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { if (!sample) host.unregisterReceiver(receiver) }
    }
    val space by produceState(0L to 0L, day.now, model.resumeTick, sample) {
        value = if (sample) 48_000_000_000L to 128_000_000_000L else withContext(Dispatchers.IO) {
            runCatching { StatFs(Environment.getDataDirectory().path).let { it.availableBytes to it.totalBytes } }
                .getOrDefault(0L to 0L)
        }
    }
    val (free, total) = space
    val label = if (total > 0) Formatter.formatShortFileSize(host, free) else "-"
    Column(Modifier.fillMaxSize().padding(horizontal = size.margin, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        fun batterySettings() { host.startSafe(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
        Meter(if (charging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryFull,
            if (charging) "Charging" else "Battery", "$battery%", battery / 100f, size.narrow, ::batterySettings)
        Meter(Icons.Outlined.Storage, "Storage free", label, if (total > 0) free / total.toFloat() else 0f, size.narrow) {
            host.startSafe(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        }
    }
}

@Composable
private fun ColumnScope.Meter(
    icon: ImageVector, label: String, value: String, fraction: Float, narrow: Boolean, action: () -> Unit,
) {
    val color = LocalWidgetAccent.current
    Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = action),
        verticalArrangement = Arrangement.Center) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, if (narrow) label else null, Modifier.size(19.dp), tint = color)
            Spacer(Modifier.width(6.dp))
            if (!narrow) CardText(label, Modifier.weight(1f), size = 14)
            CardText(value, size = 15, weight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(7.dp))
        ProgressStrip(fraction)
    }
}

@Composable
fun ProgressStrip(fraction: Float) {
    val color = LocalWidgetAccent.current
    val clamped = fraction.coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(color.copy(.16f))
        .semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) }) {
        Box(Modifier.fillMaxWidth(clamped).fillMaxHeight().clip(CircleShape).background(color))
    }
}

@Composable
fun MusicCard(size: CardSize, active: Boolean, sample: Boolean) {
    val vm = model
    val host = activity
    val dir = directory
    val player = LocalDaily.current.player
    val session = player?.controller
    if (player == null && !sample) {
        val access = remember(vm.resumeTick) { NotificationBridge.enabled(host) }
        val allowed = vm.behavior.media && access
        val action = when {
            !access -> "Allow notification access"
            !vm.behavior.media -> "Enable media player"
            else -> "Open a music app"
        }
        EmptyCard(size, Builtin.Music.symbol, if (allowed) "Nothing playing" else "Now playing", action) {
            when {
                !access -> vm.open(Page.Notifications)
                !vm.behavior.media -> vm.options { it.copy(media = true) }
                else -> host.startSafe(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
            }
        }
        return
    }
    val playing = sample || player?.playing == true
    val cover = player?.cover?.takeUnless { it.isRecycled }
    val controls = session?.transportControls
    val duration = session?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    val seek = (session?.playbackState?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO != 0L
    val open = {
        val launched = runCatching { checkNotNull(session?.sessionActivity).send() }.isSuccess
        if (!launched) dir.apps.firstOrNull { it.pkg == session?.packageName }?.let(host::launch)
        Unit
    }
    Column(Modifier.fillMaxSize().padding(horizontal = size.margin, vertical = 8.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = open),
            verticalAlignment = Alignment.CenterVertically) {
            if (!size.narrow) {
                Box(Modifier.size(if (size.compact) 44.dp else 58.dp).clip(RoundedCornerShape(14.dp))
                    .background(LocalWidgetAccent.current.copy(.16f)), contentAlignment = Alignment.Center) {
                    if (cover != null) Image(cover.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Outlined.GraphicEq, null, Modifier.size(32.dp), tint = LocalWidgetAccent.current)
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                CardText(player?.title ?: "Evening light", weight = FontWeight.SemiBold, size = if (size.narrow) 15 else 17)
                val artist = player?.artist ?: "The shore"
                if (artist.isNotBlank()) CardText(artist, size = 13, muted = true)
            }
        }
        if (size.height >= 148 && (duration > 0 || sample)) {
            val state = session?.playbackState
            val tick = widgetNow(playing && active)
            val elapsed = if (state != null && playing && state.lastPositionUpdateTime > 0 && tick > 0)
                (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed else 0f
            val fraction = if (sample) .38f else ((state?.position ?: 0) + elapsed) / duration
            fun seekTo(value: Float): Boolean {
                if (!seek) return false
                controls?.seekTo((duration * value.coerceIn(0f, 1f)).toLong())
                return true
            }
            Box(Modifier.fillMaxWidth().height(24.dp).then(if (seek) Modifier.pointerInput(duration, session) {
                detectTapGestures { seekTo(it.x / this.size.width) }
            }.semantics { contentDescription = "Playback position"; setProgress { seekTo(it) } } else Modifier),
                contentAlignment = Alignment.Center) { ProgressStrip(fraction) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            val small = size.width < 160
            CardButton(Icons.Outlined.SkipPrevious, "Previous", small = small) { controls?.skipToPrevious() }
            CardButton(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (playing) "Pause" else "Play",
                filled = true, small = small) { if (playing) controls?.pause() else controls?.play() }
            CardButton(Icons.Outlined.SkipNext, "Next", small = small) { controls?.skipToNext() }
        }
    }
}
