package org.nathalaunch.launcher

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import androidx.core.content.getSystemService

/** Use a main-loop callback while the process runs. Android's inexact alarm survives process death. */
class FocusAlerts : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        complete(context.applicationContext, intent.getIntExtra("widget", 0), intent.getLongExtra("end", 0))
    }

    companion object {
        private const val CHANNEL = "focus"
        private val handler = Handler(Looper.getMainLooper())
        private val waiting = mutableMapOf<Int, Runnable>()

        fun resume(context: Context, setup: Setup) {
            for ((id, card) in setup.widgetSpecs) {
                if (card.kind == Builtin.Focus && card.endMillis > System.currentTimeMillis()) {
                    arm(context, id, card.endMillis)
                }
            }
        }

        fun sync(context: Context, before: Setup, after: Setup) {
            if (before.widgetSpecs === after.widgetSpecs) return
            for (id in before.widgetSpecs.keys + after.widgetSpecs.keys) {
                val previous = before.widgetSpecs[id]
                val next = after.widgetSpecs[id]
                if (previous?.kind != Builtin.Focus && next?.kind != Builtin.Focus) continue
                val end = next?.endMillis ?: 0
                if ((previous?.endMillis ?: 0) == end) continue
                disarm(context, id)
                context.getSystemService<NotificationManager>()?.cancel(id)
                context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE).edit { remove(id.toString()) }
                if (end > System.currentTimeMillis()) arm(context, id, end)
            }
        }

        private fun arm(context: Context, id: Int, end: Long) {
            waiting.remove(id)?.let(handler::removeCallbacks)
            val callback = Runnable { complete(context, id, end) }
            waiting[id] = callback
            handler.postDelayed(callback, (end - System.currentTimeMillis()).coerceAtLeast(0))
            val intent = Intent(context, FocusAlerts::class.java).putExtra("widget", id).putExtra("end", end)
            val pending = PendingIntent.getBroadcast(context, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            runCatching { context.getSystemService<AlarmManager>()?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, pending) }
        }

        private fun disarm(context: Context, id: Int) {
            waiting.remove(id)?.let(handler::removeCallbacks)
            val intent = Intent(context, FocusAlerts::class.java)
            val pending = PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pending != null) context.getSystemService<AlarmManager>()?.cancel(pending)
        }

        private fun complete(context: Context, id: Int, end: Long) {
            if (id >= 0 || end <= 0) return
            val saved = context.getSharedPreferences("launcher", Context.MODE_PRIVATE).getString("setup", null) ?: return
            val spec = runCatching { Archives.json.decodeFromString<Setup>(saved).widgetSpecs[id] }.getOrNull()
            if (spec?.kind != Builtin.Focus || spec.endMillis != end) return
            if (end > System.currentTimeMillis()) return arm(context, id, end)
            disarm(context, id)
            // Both the callback and the alarm may already be queued when the device wakes up.
            val prefs = context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
            if (prefs.getLong(id.toString(), 0) == end || !Reminders.canNotify(context)) return
            val manager = context.getSystemService<NotificationManager>() ?: return
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Focus timer", NotificationManager.IMPORTANCE_DEFAULT))
            val home = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val open = PendingIntent.getActivity(context, id, home, PendingIntent.FLAG_IMMUTABLE)
            val note = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.mark)
                .setContentTitle("Focus session complete")
                .setContentText("Your timer has finished.")
                .setAutoCancel(true).setContentIntent(open).build()
            if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED) {
                manager.notify(id, note)
                prefs.edit { putLong(id.toString(), end) }
            }
        }
    }
}
