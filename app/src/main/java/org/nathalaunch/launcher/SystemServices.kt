package org.nathalaunch.launcher

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.*
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.getSystemService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Invoked only by an explicit gesture on Home. No window content or event stream is requested. */
class HomeGestures : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private var instance: HomeGestures? = null
        val available get() = instance != null
        fun notifications() = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) == true
        fun lock() = instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true
    }
}

data class Notice(val item: StatusBarNotification, val silent: Boolean) {
    val pkg get() = item.packageName
    val key get() = item.key
    val title = item.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val body = (item.notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
        ?: item.notification.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
    val preview = listOf(title, body).filter(String::isNotBlank).distinct().joinToString("  ").replace('\n', ' ')

    fun open(context: Context) {
        val content = item.notification.contentIntent ?: return
        val sent = runCatching { content.send() }.isSuccess
        if (!sent) context.message("This notification expired.")
        else if (item.notification.flags and Notification.FLAG_AUTO_CANCEL != 0) dismiss()
    }

    fun dismiss() {
        if (item.isClearable) NotificationBridge.dismiss(key)
    }

    fun snooze(context: Context) {
        if (item.isClearable && !item.isOngoing && NotificationBridge.snooze(key)) {
            context.message("Snoozed for one hour")
        } else context.message("Unable to snooze this notification.")
    }

    fun respond(context: Context, action: Notification.Action, message: String? = null): Boolean {
        return runCatching {
            val result = Intent()
            if (message != null) {
                val input = action.remoteInputs.first { it.allowFreeFormInput }
                RemoteInput.addResultsToIntent(arrayOf(input), result, Bundle().apply {
                    putCharSequence(input.resultKey, message)
                })
            }
            action.actionIntent.send(context, 0, result)
        }.onFailure { context.message("This action is no longer available.") }.isSuccess
    }
}

class NotificationBridge : NotificationListenerService() {
    override fun onListenerConnected() { instance = this; update() }
    override fun onNotificationPosted(sbn: StatusBarNotification) = update()
    override fun onNotificationRemoved(sbn: StatusBarNotification) = update()
    override fun onListenerDisconnected() = disconnect()
    override fun onDestroy() { disconnect(); super.onDestroy() }

    private fun disconnect() {
        if (instance === this) {
            instance = null
            state.value = emptyList()
        }
    }

    private fun update() {
        if (instance !== this) return
        val rank = Ranking()
        val ranking = currentRanking
        state.value = runCatching { activeNotifications }.getOrNull().orEmpty()
            .filter { it.user == Process.myUserHandle() && it.packageName != packageName &&
                it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
                it.notification.visibility != Notification.VISIBILITY_SECRET }
            .sortedByDescending { it.postTime }
            .mapNotNull { item -> runCatching {
                val silent = ranking.getRanking(item.key, rank) && rank.importance < NotificationManager.IMPORTANCE_DEFAULT
                Notice(item, silent)
            }.getOrNull() }
    }

    companion object {
        private var instance: NotificationBridge? = null
        private val state = MutableStateFlow<List<Notice>>(emptyList())
        val notices = state.asStateFlow()
        fun enabled(context: Context) = context.getSystemService<NotificationManager>()
            ?.isNotificationListenerAccessGranted(ComponentName(context, NotificationBridge::class.java)) == true
        fun dismiss(key: String) { runCatching { instance?.cancelNotification(key) } }
        fun snooze(key: String) = runCatching {
            checkNotNull(instance).snoozeNotification(key, 3_600_000L)
        }.isSuccess
    }
}

/** An inexact alarm is only armed for a selected app launched from Nathalaunch. */
class Reminders : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!hasUsageAccess(context) || !canNotify(context)) return
        val pkg = intent.getStringExtra("pkg") ?: return
        val start = intent.getLongExtra("start", 0)
        val now = System.currentTimeMillis()
        if (now - start !in 0L..(5 * 3600000L)) return
        val stats = context.getSystemService<UsageStatsManager>() ?: return
        val events = runCatching { stats.queryEvents(start - 1000, now) }.getOrNull() ?: return
        val e = UsageEvents.Event()
        val session = BreakTimer(start)
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> if (e.packageName == pkg) {
                    session.resume(e.timeStamp.coerceAtLeast(start))
                } else session.pause(e.timeStamp)
                UsageEvents.Event.ACTIVITY_PAUSED -> if (e.packageName == pkg) session.pause(e.timeStamp)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> session.pause(e.timeStamp)
            }
        }
        if (!session.foreground) {
            if (session.brieflyAway(now)) arm(context, intent, 60_000L)
            else active = null
            return
        }
        val minutes = ((now - session.since) / 60_000L).toInt()
        val first = intent.getIntExtra("first", 5)
        val target = if (session.since == start) intent.getIntExtra("target", first) else first
        if (minutes >= target) {
            val manager = context.getSystemService<NotificationManager>() ?: return
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Break reminders", NotificationManager.IMPORTANCE_DEFAULT))
            val openHome = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PendingIntent.FLAG_IMMUTABLE)
            val note = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.mark)
                .setContentTitle("Time for a break?")
                .setContentText("You have spent $minutes minutes in " + intent.getStringExtra("title") + ".")
                .setAutoCancel(true).setContentIntent(openHome).build()
            if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED) manager.notify(REMINDER, note)
        }
        val next = if (minutes < target) target else BreakTimer.next(minutes)
        if (next == null) { active = null; return }
        arm(context, intent.putExtra("target", next).putExtra("start", session.since),
            session.since + next * 60_000L - now)
    }

    companion object {
        private const val REMINDER = 51
        private const val CHANNEL = "breaks"
        // Only retained in this process, so a quick visit to Home can resume the same timer.
        private data class Timer(val pkg: String?, val start: Long, val first: Int, val next: Int, val homeAt: Long? = null)
        private var active: Timer? = null

        fun hasUsageAccess(context: Context): Boolean {
            val ops = context.getSystemService<AppOpsManager>() ?: return false
            return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
                AppOpsManager.MODE_ALLOWED
        }

        fun canNotify(context: Context) = context.getSystemService<NotificationManager>()?.areNotificationsEnabled() == true

        fun schedule(context: Context, entry: Entry, minutes: Int) {
            if (!hasUsageAccess(context) || !canNotify(context) || entry.privateSpace) return
            val now = System.currentTimeMillis()
            val old = active?.takeIf {
                it.pkg == entry.pkg && it.first == minutes && it.homeAt != null && now - it.homeAt in 0..BreakTimer.GRACE
            }
            val start = old?.start ?: now
            val target = old?.next ?: minutes
            val intent = Intent(context, Reminders::class.java)
                .putExtra("start", start).putExtra("pkg", entry.pkg).putExtra("target", target)
                .putExtra("title", entry.title).putExtra("first", minutes)
            arm(context, intent, start + target * 60_000L - now)
        }

        private fun arm(context: Context, intent: Intent, millis: Long) {
            val first = intent.getIntExtra("first", 5)
            active = Timer(intent.getStringExtra("pkg"), intent.getLongExtra("start", 0), first, intent.getIntExtra("target", first))
            val pending = PendingIntent.getBroadcast(context, REMINDER, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            context.getSystemService<AlarmManager>()?.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + millis.coerceAtLeast(5_000L), pending,
            )
        }

        fun returned(context: Context) {
            active = active?.let { if (it.homeAt == null) it.copy(homeAt = System.currentTimeMillis()) else it }
            val pending = PendingIntent.getBroadcast(context, REMINDER, Intent(context, Reminders::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pending != null) context.getSystemService<AlarmManager>()?.cancel(pending)
            context.getSystemService<NotificationManager>()?.cancel(REMINDER)
        }
    }
}
