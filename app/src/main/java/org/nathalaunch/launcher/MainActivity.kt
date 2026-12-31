package org.nathalaunch.launcher

import android.Manifest
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.core.net.toUri
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    val vm by viewModels<LauncherModel>()
    val widgets = WidgetController(this)
    val files = FileActions(this)
    var headphonesConnected = false
    private var leftAt = 0L
    private var stillVisible = false
    private val requestRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updateRole()
        vm.wantsRole = false
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        result.forEach { (name, granted) ->
            when (name) {
                Manifest.permission.READ_CONTACTS -> vm.options { it.copy(contacts = granted) }
                Manifest.permission.READ_CALENDAR -> vm.options { it.copy(events = granted) }
                Manifest.permission.ACCESS_COARSE_LOCATION -> if (granted) locateWeather()
            }
        }
        if (result.containsValue(false)) message("Permission declined. You can enable it later in Android settings.")
        vm.resumeTick++
    }
    private val profiles = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_PROFILE_INACCESSIBLE || intent.action == Intent.ACTION_PROFILE_UNAVAILABLE) {
                vm.concealPrivateApps()
                vm.home()
            }
            vm.refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        widgets.restore(savedInstanceState)
        files.restore(savedInstanceState)
        ContextCompat.registerReceiver(this, profiles, IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            if (Build.VERSION.SDK_INT >= 35) {
                addAction(Intent.ACTION_PROFILE_ACCESSIBLE)
                addAction(Intent.ACTION_PROFILE_INACCESSIBLE)
                addAction(Intent.ACTION_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
            }
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        updateRole()
        if (savedInstanceState == null && !handlePin(intent)) handleLink(intent)
        setContent { LauncherDesign(vm) { DailyProvider { LauncherRoot() } } }
    }

    @Suppress("DEPRECATION")
    @Deprecated("For AppWidgetHost configuration results")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!widgets.onResult(requestCode, resultCode)) super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        widgets.save(outState)
        files.save(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (handlePin(intent) || handleLink(intent)) return
        if (!vm.setup.ready) return
        if (vm.selectedWidget != null || widgets.touch.drag != null) {
            widgets.touch.cancel()
            vm.home()
        } else if (stillVisible && intent.hasCategory(Intent.CATEGORY_HOME) && !vm.allApps && vm.current == null && vm.behavior.swipeSearch) {
            vm.open(Page.Search)
        } else if (stillVisible || SystemClock.elapsedRealtime() - leftAt > 3000 || vm.current != null) {
            vm.home()
        }
    }

    private fun handleLink(intent: Intent): Boolean {
        if (intent.action != Intent.ACTION_VIEW || intent.data?.scheme != "nathalaunch" ||
            intent.data?.host != "agenda" || !vm.setup.ready) return false
        vm.home()
        vm.open(Page.Agenda)
        return true
    }

    private fun handlePin(intent: Intent): Boolean {
        if (intent.action != LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT &&
            intent.action != LauncherApps.ACTION_CONFIRM_PIN_APPWIDGET) return false
        val request = runCatching { getSystemService<LauncherApps>()?.getPinItemRequest(intent) }.getOrNull()
        if (request?.isValid != true) return false
        vm.home()
        vm.pinRequest = request
        vm.open(Page.Pin)
        return true
    }

    override fun onStart() {
        super.onStart()
        widgets.start()
    }

    override fun onResume() {
        super.onResume()
        stillVisible = true
        updateRole()
        vm.resumeTick++
        if (vm.catalog.profiles.isNotEmpty()) vm.refresh()
        Reminders.returned(this)
    }

    override fun onPause() {
        leftAt = SystemClock.elapsedRealtime()
        // Android pauses a resumed Home activity before delivering another HOME intent.
        // Only onStop means another app actually covered us.
        super.onPause()
    }

    override fun onStop() {
        stillVisible = false
        widgets.touch.cancel()
        widgets.stop()
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(profiles)
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        handleLauncherKey(event) || super.onKeyDown(keyCode, event)

    fun handleLauncherKey(event: KeyEvent): Boolean {
        if (!vm.setup.ready || event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0 || vm.wantsRole) {
            return false
        }
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_ESCAPE) {
            widgets.touch.cancel()
            vm.back()
            return true
        }
        if (vm.current != null || event.isAltPressed) return false
        val command = event.isMetaPressed || event.isCtrlPressed
        when {
            code == KeyEvent.KEYCODE_SEARCH || (command && code == KeyEvent.KEYCODE_F) -> vm.open(Page.Search)
            command && (code == KeyEvent.KEYCODE_S || code == KeyEvent.KEYCODE_COMMA) -> vm.open(Page.Settings)
            command && code == KeyEvent.KEYCODE_A -> vm.open(Page.Agenda)
            command -> return false
            code == KeyEvent.KEYCODE_TAB -> vm.showAllApps()
            event.unicodeChar in '1'.code..'9'.code -> {
                // A keyboard event may arrive between a preference change and the next rendered frame.
                val dir = Directory(vm.catalog, vm.setup, vm.usage)
                val list = if (vm.allApps) dir.sections.values.flatten()
                    else dir.homeEntries(vm.setup, vm.usage, headphonesConnected)
                list.getOrNull(event.unicodeChar - '1'.code)?.let(::launch)
            }
            event.isPrintingKey && event.unicodeChar > 0 ->
                vm.open(Page.Search, extra = String(Character.toChars(event.unicodeChar)))
            else -> return false
        }
        return true
    }

    fun can(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    fun request(permissionName: String) = permission.launch(arrayOf(permissionName))

    private fun updateRole() {
        val isHome = if (Build.VERSION.SDK_INT >= 29) {
            getSystemService<RoleManager>()?.isRoleHeld(RoleManager.ROLE_HOME) == true
        } else {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
        }
        if (vm.defaultHome != isHome) {
            vm.defaultHome = isHome
            if (!isHome) vm.concealPrivateApps()
            vm.refresh()
        }
        if (isHome) vm.wantsRole = false
    }

    fun chooseHome() {
        if (!vm.defaultHome && Build.VERSION.SDK_INT >= 29) {
            val manager = getSystemService<RoleManager>()
            if (manager?.isRoleAvailable(RoleManager.ROLE_HOME) == true) {
                val launched = runCatching { requestRole.launch(manager.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                if (launched.isSuccess) return
            }
        }
        startSafe(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    fun startSafe(intent: Intent): Boolean = runCatching {
        startActivity(intent)
        true
    }.getOrElse { message("No app is available for this action."); false }

    fun web(url: String) = startSafe(Intent(Intent.ACTION_VIEW, url.toUri()))

    fun showInfo(item: Entry) {
        val component = item.activity?.componentName
        if (component != null) {
            val result = runCatching {
                checkNotNull(getSystemService<LauncherApps>()).startAppDetailsActivity(component, item.activity.user, null, null)
            }
            if (result.isSuccess) return
        }
        startSafe(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:" + item.pkg).toUri()))
    }

    fun launch(item: Entry) {
        if (item.folder) {
            vm.open(Page.Popup, item.id)
            return
        }
        val launcher = checkNotNull(getSystemService<LauncherApps>())
        val result = runCatching {
            when {
                item.shortcut != null -> launcher.startShortcut(item.shortcut, null, null)
                item.activity != null -> launcher.startMainActivity(item.activity.componentName, item.activity.user, null, null)
                else -> error("Missing launcher target")
            }
        }
        if (result.isSuccess) {
            vm.launched(item)
            vm.setup.reminders[item.id]?.let { Reminders.schedule(this, item, it) }
            vm.panelStack.clear()
            vm.query = ""
        } else {
            message("This app or shortcut is unavailable.")
            vm.refresh()
        }
    }

    fun privateSettings() {
        val result = runCatching {
            if (Build.VERSION.SDK_INT >= 36) {
                val sender = checkNotNull(getSystemService<LauncherApps>()?.privateSpaceSettingsIntent)
                startIntentSender(sender, null, 0, 0, 0)
            } else startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
        }
        if (result.isFailure) startSafe(Intent(Settings.ACTION_SECURITY_SETTINGS))
    }

    fun profileMode(profile: Profile) {
        if (profile.privateSpace && !profile.quiet) vm.concealPrivateApps()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { checkNotNull(getSystemService<UserManager>()).requestQuietModeEnabled(!profile.quiet, profile.user) }
            }
            if (result.isFailure) message("Set Nathalaunch as Home to manage this profile.")
            vm.refresh()
        }
    }

    fun action(key: String, dir: Directory) {
        when (key) {
            NONE -> return
            SEARCH -> vm.open(Page.Search)
            SETTINGS -> vm.open(Page.Settings)
            ALL_APPS -> vm.showAllApps()
            AGENDA -> vm.open(Page.Agenda)
            SHADE -> if (!HomeGestures.notifications()) vm.open(Page.Shade)
            LOCK -> if (!HomeGestures.lock()) vm.open(Page.Access)
            "alarms" -> startSafe(Intent(AlarmClock.ACTION_SHOW_ALARMS))
            "calendar" -> openCalendar()
            else -> dir.entries[key]?.takeUnless { it.privateSpace }?.let(::launch)
                ?: message("That app is unavailable. Choose a different action in settings.")
        }
    }

    fun openCalendar() = startSafe(Intent(Intent.ACTION_VIEW,
        CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(System.currentTimeMillis().toString()).build()))
}
