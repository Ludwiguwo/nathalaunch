package org.nathalaunch.launcher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Process
import androidx.activity.result.contract.ActivityResultContracts

/** RemoteViews may consume every touch themselves. Cancel a pending click when a hold wins. */
class LauncherWidgetView(context: Context) : AppWidgetHostView(context) {
    var edit: (() -> Unit)? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var x = 0f
    private var y = 0f
    private var down = 0L
    private var handled = false
    private val hold = Runnable {
        if (isAttachedToWindow && isShown && edit != null) {
            handled = true
            val cancel = MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, x, y, 0)
            try { super.dispatchTouchEvent(cancel) } finally { cancel.recycle() }
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            edit?.invoke()
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handled = false
                x = event.x
                y = event.y
                down = event.downTime
                removeCallbacks(hold)
                postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (kotlin.math.abs(event.x - x) > slop || kotlin.math.abs(event.y - y) > slop) {
                removeCallbacks(hold)
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP -> removeCallbacks(hold)
        }
        if (handled) return true
        super.dispatchTouchEvent(event)
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hold)
        super.onDetachedFromWindow()
    }
}

/** Each outstanding Android permission/configuration flow owns exactly one allocated widget ID. */
class WidgetController(private val activity: MainActivity) {
    val host: AppWidgetHost by lazy {
        object : AppWidgetHost(activity, 1024) {
            override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo): AppWidgetHostView =
                LauncherWidgetView(context)
        }
    }
    val manager by lazy { AppWidgetManager.getInstance(activity) }
    private val vm get() = activity.vm
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID
    private var owner = HOME
    private var replacing: Int? = null

    private val bind = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) configure() else discard()
    }
    private val configure = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) finish() else discard()
    }

    fun save(out: Bundle) {
        out.putInt("widget.id", id)
        out.putString("widget.owner", owner)
        replacing?.let { out.putInt("widget.replacing", it) }
    }

    fun restore(state: Bundle?) {
        id = state?.getInt("widget.id") ?: AppWidgetManager.INVALID_APPWIDGET_ID
        owner = state?.getString("widget.owner") ?: HOME
        replacing = state?.getInt("widget.replacing")?.takeIf { it > 0 }
    }

    fun start() {
        runCatching { host.startListening() }.onFailure { activity.message("Widgets are unavailable right now.") }
    }

    fun stop() { runCatching { host.stopListening() } }

    fun providers(): List<AppWidgetProviderInfo> = manager.installedProviders.filter {
        it.profile == Process.myUserHandle() && it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0
    }.sortedBy { it.loadLabel(activity.packageManager).lowercase() }

    fun add(target: String, provider: AppWidgetProviderInfo, old: Int?) {
        if (!allocate(target, old)) return
        runCatching {
            if (manager.bindAppWidgetIdIfAllowed(id, provider.profile, provider.provider, null)) configure()
            else bind.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, provider.profile))
        }.onFailure { failed() }
    }

    private fun allocate(target: String, old: Int? = null): Boolean {
        val capacity = if (target == CLOCK_WIDGET) 1 else 4
        if (old != null && (old !in vm.setup.popup(target).widgets || manager.getAppWidgetInfo(old) != null)) {
            activity.message("The widget has changed. Reopen this stack to continue.")
            return false
        }
        if (old == null && vm.setup.popup(target).widgets.size >= capacity) {
            activity.message("This stack is full. Remove a widget first.")
            return false
        }
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) return false
        owner = target
        replacing = old
        id = runCatching { host.allocateAppWidgetId() }.getOrElse {
            activity.message("Could not allocate a widget.")
            return false
        }
        return true
    }

    private fun configure() {
        val info = manager.getAppWidgetInfo(id) ?: return failed()
        if (info.configure == null) finish()
        else runCatching {
            configure.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                .setComponent(info.configure).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        }.onFailure { failed() }
    }

    private fun finish() {
        val info = manager.getAppWidgetInfo(id) ?: return failed()
        val suggestedHeight = (info.minHeight / activity.resources.displayMetrics.density + 16).toInt().coerceIn(96, 360)
        vm.update { it.placeWidget(owner, id, suggestedHeight, replacing) }
        replacing?.takeUnless { it == id }?.let { previous -> runCatching { host.deleteAppWidgetId(previous) } }
        replacing = null
        id = AppWidgetManager.INVALID_APPWIDGET_ID
        if (vm.current?.page == Page.WidgetPicker || vm.current?.page == Page.Pin) vm.back()
    }

    private fun failed() {
        discard()
        activity.message("This widget could not be added.")
    }

    private fun discard() {
        replacing = null
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) runCatching { host.deleteAppWidgetId(id) }
        id = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    fun remove(target: String, widgetId: Int) {
        vm.editPopup(target) { it.copy(widgets = it.widgets - widgetId) }
        runCatching { host.deleteAppWidgetId(widgetId) }
    }

    fun pin(request: LauncherApps.PinItemRequest) {
        if (!request.isValid) {
            vm.back()
            activity.message("This request expired.")
            return
        }
        runCatching {
            when (request.requestType) {
                LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT -> {
                    val shortcut = checkNotNull(request.shortcutInfo)
                    check(shortcut.userHandle == Process.myUserHandle())
                    check(request.accept())
                    val key = shortcutKey(shortcut, "")
                    vm.update { it.copy(favorites = (it.favorites + key).distinct()) }
                    vm.refresh()
                    vm.home()
                }
                LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET -> {
                    if (!allocate(HOME)) return
                    check(request.accept(Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) }))
                    finish()
                }
            }
        }.onFailure {
            discard()
            activity.message("Could not pin this item.")
            vm.back()
        }
    }
}
