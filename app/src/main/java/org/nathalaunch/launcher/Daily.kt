package org.nathalaunch.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.compose.runtime.*
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

data class Appointment(
    val id: Long, val start: Long, val end: Long, val title: String, val allDay: Boolean, val location: String,
) {
    val day: LocalDate get() = Instant.ofEpochMilli(start)
        .atZone(if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()).toLocalDate()
}

data class Player(
    val controller: MediaController,
    val title: String,
    val artist: String,
    val cover: Bitmap?,
    val playing: Boolean,
)

data class Daily(
    val now: Long = System.currentTimeMillis(),
    val battery: Int = 0,
    val appointments: List<Appointment> = emptyList(),
    val forecast: Forecast? = null,
    val checking: Boolean = false,
    val headphones: Boolean = false,
    val player: Player? = null,
    val refreshWeather: () -> Unit = {},
    val calendarVersion: Int = 0,
)

val LocalDaily = compositionLocalOf { Daily() }

@SuppressLint("MissingPermission")
private fun loadCalendar(context: MainActivity, now: Long, behavior: Behavior): List<Appointment> {
    if (!context.can(Manifest.permission.READ_CALENDAR)) return emptyList()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(uri, now - 86_400_000)
    ContentUris.appendId(uri, now + 8 * 86_400_000L)
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val fields = arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.TITLE,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.CALENDAR_ID)
    return runCatching {
        buildList {
            context.contentResolver.query(uri.build(), fields, "visible=1 AND (selfAttendeeStatus IS NULL OR selfAttendeeStatus!=2)",
                null, CalendarContract.Instances.BEGIN + " ASC")?.use { cursor ->
                while (cursor.moveToNext() && size < 150) {
                    if (cursor.getLong(6) in behavior.excludedCalendars) continue
                    val allDay = cursor.getInt(4) != 0
                    if (allDay && !behavior.allDayEvents) continue
                    val end = cursor.getLong(2)
                    if (allDay && Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate() <= today) continue
                    if (!allDay && end < now) continue
                    add(Appointment(cursor.getLong(0), cursor.getLong(1), end,
                        cursor.getString(3)?.takeIf(String::isNotBlank) ?: "Event", allDay, cursor.getString(5).orEmpty()))
                }
            }
        }
    }.getOrDefault(emptyList())
}

@Composable
private fun audioConnected(): Boolean {
    val host = activity
    var connected by remember { mutableStateOf(false) }
    DisposableEffect(host) {
        val audio = host.getSystemService<AudioManager>()
        fun check() {
            connected = audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any {
                it.type in setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET) ||
                    (android.os.Build.VERSION.SDK_INT >= 31 && (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
            } == true
        }
        check()
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = check()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = check()
        }
        audio?.registerAudioDeviceCallback(callback, null)
        onDispose { audio?.unregisterAudioDeviceCallback(callback) }
    }
    return connected
}

@Composable
private fun currentPlayer(enabled: Boolean): Player? {
    val host = activity
    val tick = model.resumeTick
    var current by remember { mutableStateOf<Player?>(null) }
    DisposableEffect(host, enabled, tick) {
        val manager = host.getSystemService<MediaSessionManager>()
        val observer = ComponentName(host, NotificationBridge::class.java)
        var active: MediaController? = null
        fun publish() {
            val session = active
            val meta = session?.metadata
            val status = session?.playbackState?.state
            current = if (session == null || status == PlaybackState.STATE_STOPPED || status == PlaybackState.STATE_NONE) null
            else Player(session, meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: meta?.description?.title?.toString() ?: session.packageName,
                meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: meta?.description?.subtitle?.toString().orEmpty(),
                meta?.description?.iconBitmap, status == PlaybackState.STATE_PLAYING)
        }
        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
            override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
            override fun onSessionDestroyed() { current = null }
        }
        val listener = MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
            active?.unregisterCallback(callback)
            active = sessions?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions?.firstOrNull()
            active?.registerCallback(callback)
            publish()
        }
        current = null
        if (enabled && NotificationBridge.enabled(host)) {
            runCatching {
                manager?.addOnActiveSessionsChangedListener(listener, observer)
                listener.onActiveSessionsChanged(manager?.getActiveSessions(observer))
            }
        }
        onDispose {
            active?.unregisterCallback(callback)
            runCatching { manager?.removeOnActiveSessionsChangedListener(listener) }
        }
    }
    return if (enabled) current else null
}

@Composable
fun DailyProvider(content: @Composable () -> Unit) {
    val vm = model
    val host = activity
    val lifecycle = LocalLifecycleOwner.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var battery by remember { mutableIntStateOf(0) }
    val tick = vm.resumeTick
    LaunchedEffect(lifecycle, tick) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                now = System.currentTimeMillis()
                battery = host.getSystemService<BatteryManager>()?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0
                delay(60050L - now % 60000L)
            }
        }
    }
    val events = vm.behavior.events && host.can(Manifest.permission.READ_CALENDAR)
    var eventVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(events, host) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { eventVersion++ }
        }
        if (events) runCatching {
            host.contentResolver.registerContentObserver(CalendarContract.Events.CONTENT_URI, true, observer)
        }
        onDispose { host.contentResolver.unregisterContentObserver(observer) }
    }
    val behavior = vm.behavior
    val appointments by produceState(emptyList<Appointment>(), events, eventVersion, now, tick,
        behavior.allDayEvents, behavior.excludedCalendars) {
        value = if (events) withContext(Dispatchers.IO) { loadCalendar(host, now, behavior) } else emptyList()
    }
    val place = vm.behavior.weather
    var forecast by remember(place) { mutableStateOf<Forecast?>(null) }
    var checking by remember { mutableStateOf(false) }
    var manual by remember { mutableIntStateOf(0) }
    var lastManual by remember { mutableIntStateOf(0) }
    LaunchedEffect(place, manual, now / 1800000L) {
        checking = place != null
        if (place != null) {
            val forced = manual != lastManual
            lastManual = manual
            forecast = withContext(Dispatchers.IO) { Weather.forecast(host, place, forced) }
        }
        checking = false
    }
    val connected = audioConnected()
    SideEffect { host.headphonesConnected = connected }
    val player = currentPlayer(vm.behavior.media)
    CompositionLocalProvider(LocalDaily provides Daily(now, battery, appointments, forecast,
        checking, connected, player, refreshWeather = { manual++ }, calendarVersion = eventVersion), content = content)
}
