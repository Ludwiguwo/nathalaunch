package org.nathalaunch.launcher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.util.SizeF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.math.roundToInt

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

    private val resize = Runnable { publishSize(width, height) }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        removeCallbacks(resize)
        if (oldw == 0 || oldh == 0) publishSize(w, h)
        else postDelayed(resize, 100)
    }

    // Remote providers can rebuild expensive lists on every resize. Coalesce a drag.
    @Suppress("DEPRECATION")
    private fun publishSize(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || appWidgetId <= 0) return
        val scale = resources.displayMetrics.density
        val width = (w / scale).roundToInt()
        val height = (h / scale).roundToInt()
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                updateAppWidgetSize(Bundle(), listOf(SizeF(width.toFloat(), height.toFloat())))
            } else updateAppWidgetSize(null, width, height, width, height)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hold)
        removeCallbacks(resize)
        super.onDetachedFromWindow()
    }
}

val AppWidgetProviderInfo.reconfigurable get() = configure != null &&
    widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0

fun AppWidgetProviderInfo.suggestedHeight(density: Float): Int {
    val cells = if (Build.VERSION.SDK_INT >= 31) targetCellHeight else 0
    return maxOf((minHeight / density + 16).roundToInt(), cells.coerceIn(0, 6) * 72).coerceIn(72, 420)
}

/** A bind/configure flow commits the new ID only after the provider accepts it. */
class WidgetController(private val activity: MainActivity) {
    var revision by mutableIntStateOf(0)
        private set
    val touch = WidgetTouch()
    var lastTouch by mutableLongStateOf(-1L)
    private val currentPages = mutableStateMapOf<String, Int>()
    val host: AppWidgetHost by lazy {
        object : AppWidgetHost(activity, 1024) {
            override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo): AppWidgetHostView =
                LauncherWidgetView(context)

            override fun onProvidersChanged() { revision++ }

            override fun onProviderChanged(appWidgetId: Int, appWidget: AppWidgetProviderInfo) {
                super.onProviderChanged(appWidgetId, appWidget)
                revision++
            }

            // Preserve a placeholder for the user to repair or replace.
            override fun onAppWidgetRemoved(appWidgetId: Int) { revision++ }
        }
    }
    val manager by lazy { AppWidgetManager.getInstance(activity) }
    private val vm get() = activity.vm
    private val prefs by lazy { activity.getSharedPreferences("widget_host", Context.MODE_PRIVATE) }
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID
    private var owner = HOME
    private var replacing: Int? = null
    private var drop: WidgetDrop? = null
    private var editing = false

    private val bind = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) configure() else discard()
    }

    fun save(out: Bundle) {
        out.putInt("widget.id", id)
        out.putString("widget.owner", owner)
        out.putBoolean("widget.editing", editing)
        replacing?.let { out.putInt("widget.replacing", it) }
        drop?.let {
            out.putBoolean("widget.drop", true)
            it.before?.let { before -> out.putInt("widget.before", before) }
            out.putString("widget.layout", it.layout?.name)
        }
    }

    fun restore(state: Bundle?) {
        id = state?.getInt("widget.id") ?: AppWidgetManager.INVALID_APPWIDGET_ID
        owner = state?.getString("widget.owner") ?: HOME
        editing = state?.getBoolean("widget.editing") == true
        replacing = state?.getInt("widget.replacing")?.takeUnless { it == 0 }
        if (state?.getBoolean("widget.drop") == true) {
            drop = WidgetDrop(owner, state.getInt("widget.before").takeUnless { it == 0 },
                WidgetLayout.entries.find { it.name == state.getString("widget.layout") })
        }
        // A killed picker can leave a newly allocated ID behind. Only release our own pending ID.
        val pending = prefs.getInt("pending", 0)
        if (pending > 0 && pending != id) {
            if (vm.setup.popups.values.none { pending in it.widgets }) release(pending)
            prefs.edit { remove("pending") }
        }
    }

    fun start() {
        runCatching { host.startListening() }.onFailure { activity.message("Widgets are unavailable right now.") }
    }

    fun stop() { runCatching { host.stopListening() } }

    fun selected(owner: String) = currentPages[owner] ?: prefs.getInt("page.$owner", 0)

    fun select(owner: String, widgetId: Int) {
        if (widgetId == selected(owner)) return
        currentPages[owner] = widgetId
        prefs.edit { if (widgetId == 0) remove("page.$owner") else putInt("page.$owner", widgetId) }
    }

    fun info(id: Int) = if (id > 0) runCatching { manager.getAppWidgetInfo(id) }.getOrNull() else null

    fun providers(): List<AppWidgetProviderInfo> = manager.installedProviders.filter {
        it.profile == Process.myUserHandle() && it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
            it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0
    }

    fun add(target: String, provider: AppWidgetProviderInfo, old: Int?, placement: WidgetDrop? = null) {
        if (!allocate(target, old)) return
        drop = placement
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
        }
        runCatching {
            if (manager.bindAppWidgetIdIfAllowed(id, provider.profile, provider.provider, options)) configure()
            else bind.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, provider.profile)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options))
        }.onFailure { failed() }
    }

    fun addBuiltin(target: String, kind: Builtin, old: Int?, placement: WidgetDrop? = null) {
        if (!validate(target, old)) return
        val widgetId = vm.setup.nextWidgetId()
        vm.update {
            val next = it.addBuiltin(target, WidgetSpec(kind, analog = kind == Builtin.Clock), old)
            if (placement == null) next else next.dropWidget(WidgetRef(target, widgetId), placement)
        }
        old?.let(::release)
        afterAdd(target, widgetId)
    }

    private fun validate(target: String, old: Int?): Boolean {
        if (!vm.setup.canPlace(target, old)) {
            activity.message(if (old == null) "This area is full. Move or replace a widget."
                else "This widget changed. Reopen this area to continue.")
            return false
        }
        return id == AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private fun allocate(target: String, old: Int? = null): Boolean {
        if (!validate(target, old)) return false
        owner = target
        replacing = old
        id = runCatching { host.allocateAppWidgetId() }.getOrNull()?.takeIf { it > 0 } ?: run {
            replacing = null
            activity.message("Could not allocate a widget.")
            return false
        }
        prefs.edit { putInt("pending", id) }
        return true
    }

    fun reconfigure(target: String, widgetId: Int) {
        if (!validate(target, widgetId) || info(widgetId)?.reconfigurable != true) return
        editing = true
        owner = target
        id = widgetId
        configure()
    }

    private fun configure() {
        val info = info(id) ?: return failed()
        val optional = Build.VERSION.SDK_INT >= 31 && info.reconfigurable &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure == null || (!editing && optional)) finish()
        else runCatching {
            // The host can launch provider configuration even if its activity is not exported.
            host.startAppWidgetConfigureActivityForResult(activity, id, 0, CONFIGURE, null)
        }.onFailure { failed() }
    }

    fun onResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != CONFIGURE) return false
        if (id > 0) {
            if (resultCode == Activity.RESULT_OK) finish() else discard()
        }
        return true
    }

    private fun finish() {
        val info = info(id) ?: return failed()
        if (editing) {
            reset()
            revision++
            return
        }
        if (!vm.setup.canPlace(owner, replacing)) return failed()
        val height = info.suggestedHeight(activity.resources.displayMetrics.density)
        val placement = drop
        vm.update {
            val next = it.placeWidget(owner, id, height, replacing)
            if (placement == null) next else next.dropWidget(WidgetRef(owner, id), placement)
        }
        replacing?.takeUnless { it == id }?.let(::release)
        afterAdd(owner, id)
        reset()
    }

    private fun afterAdd(target: String, widgetId: Int) {
        select(target, widgetId)
        if (target.isHomeArea()) {
            if (vm.current?.page == Page.Pin) vm.back()
            vm.selectWidget(WidgetRef(target, widgetId))
        } else if (vm.current?.page == Page.WidgetPicker) {
            vm.back()
            vm.editArea(target, widgetId)
        }
    }

    private fun reset() {
        if (!editing) prefs.edit { remove("pending") }
        editing = false
        drop = null
        replacing = null
        id = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private fun failed() {
        activity.message(if (editing) "Could not open widget settings." else "This widget could not be added.")
        discard()
    }

    private fun discard() {
        if (!editing && id > 0) release(id)
        reset()
    }

    private fun release(widgetId: Int) {
        if (widgetId > 0) runCatching { host.deleteAppWidgetId(widgetId) }
    }

    fun remove(target: String, widgetId: Int) {
        if (widgetId !in vm.setup.popup(target).widgets) return
        vm.update { it.removeWidget(target, widgetId) }
        if (selected(target) == widgetId) select(target, 0)
        release(widgetId)
    }

    companion object {
        private const val CONFIGURE = 4510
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
                    val provider = checkNotNull(request.getAppWidgetProviderInfo(activity))
                    check(provider.profile == Process.myUserHandle())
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
