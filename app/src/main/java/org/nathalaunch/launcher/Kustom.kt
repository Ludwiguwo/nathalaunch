package org.nathalaunch.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

private const val KUSTOM = "org.kustom.action."

private fun Color.argb() = "#" + toArgb().toUInt().toString(16).padStart(8, '0').uppercase()

/** Package-scoped, opt-in variables. Keep names, titles, coordinates, and queries out of this payload. */
internal fun kustomIntent(pkg: String, data: Map<String, String>): Intent =
    Intent(KUSTOM + "SEND_VAR").setPackage(pkg)
        .putExtra(KUSTOM + "EXT_NAME", "nathalaunch")
        .putExtra(KUSTOM + "VAR_NAME_ARRAY", data.keys.toTypedArray())
        .putExtra(KUSTOM + "VAR_VALUE_ARRAY", data.values.toTypedArray())

private fun Context.publish(data: Map<String, String>) {
    for (pkg in listOf("org.kustom.wallpaper", "org.kustom.widget")) {
        runCatching { sendBroadcast(kustomIntent(pkg, data)) }
    }
}

@Composable
fun KustomIntegration() {
    val vm = model
    if (!vm.behavior.kustom || !vm.setup.ready) return
    val host = activity
    val day = LocalDaily.current
    val scheme = MaterialTheme.colorScheme
    val screen = when {
        vm.current != null -> 2
        vm.allApps -> 1
        else -> 0
    }
    val data = mapOf(
        "screen" to screen.toString(),
        "calendar-event" to day.appointments.isNotEmpty().toString(),
        "media-player" to (day.player != null).toString(),
        "wallpaper-color" to accent.argb(),
        "on-wallpaper-color" to scheme.onPrimary.argb(),
        "text-color" to ink.argb(),
        "accent-color" to scheme.primary.argb(),
        "surface-color" to scheme.surface.argb(),
        "on-surface-color" to scheme.onSurface.argb(),
    )
    val latest by rememberUpdatedState(data)
    DisposableEffect(host) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) host.publish(latest + ("screen" to "-1"))
        }
        host.lifecycle.addObserver(observer)
        onDispose { host.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(data, vm.resumeTick) {
        if (host.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) host.publish(data)
    }
}
