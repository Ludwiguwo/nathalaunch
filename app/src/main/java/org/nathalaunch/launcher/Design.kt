package org.nathalaunch.launcher

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Typeface
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

val LocalLauncher = staticCompositionLocalOf<LauncherModel> { error("Missing launcher model") }
val LocalDirectory = compositionLocalOf<Directory> { error("Missing catalog") }
val LocalFace = compositionLocalOf<FontFamily> { FontFamily.SansSerif }
val LocalInk = compositionLocalOf { Color.White }
val LocalAccent = compositionLocalOf { Color(0xff9ce5d2) }
val LocalShadow = compositionLocalOf<Shadow?> { null }
val LocalWide = compositionLocalOf { false }

val activity: MainActivity @Composable get() = LocalActivity.current as MainActivity
val model: LauncherModel @Composable get() = LocalLauncher.current
val directory: Directory @Composable get() = LocalDirectory.current
val ink: Color @Composable get() = LocalInk.current
val accent: Color @Composable get() = LocalAccent.current
val face: FontFamily @Composable get() = LocalFace.current
val shadow: Shadow? @Composable get() = LocalShadow.current

fun Context.wallpaperFile() = File(filesDir, "wallpaper")
fun Context.fontFile() = File(filesDir, "custom-font")

internal fun Context.readPicture(source: File, maxSide: Int): Bitmap {
    return ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { decoder, info, _ ->
        val size = info.size
        val ratio = minOf(1f, maxSide.toFloat() / maxOf(size.width, size.height))
        decoder.setTargetSize((ratio * size.width).toInt().coerceAtLeast(1), (ratio * size.height).toInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}

fun Background.tint() = when (this) {
    Background.Dusk -> Color(0xffffbca6)
    Background.Pine -> Color(0xffc7e9ae)
    Background.Ink -> Color(0xffe0d1ff)
    Background.Paper -> Color(0xff724929)
    else -> Color(0xff9eead9)
}

fun Background.base() = when (this) {
    Background.Dusk -> Color(0xff342443)
    Background.Pine -> Color(0xff193535)
    Background.Ink -> Color(0xff050506)
    Background.Paper -> Color(0xffeadac4)
    else -> Color(0xff0a2d3b)
}

private fun systemTint(context: Context): Color? = runCatching {
    val colors = context.getSystemService<WallpaperManager>()?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
    colors?.primaryColor?.toArgb()?.let { Color(it) }
}.getOrNull()

@Composable
fun LauncherDesign(vm: LauncherModel, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val host = activity
    val look = vm.look
    val dark = look.lightText
    val foreground = if (dark) Color(0xfff8fbff) else Color(0xff17191e)
    val raw = remember(look.background, look.accent, vm.resumeTick) {
        when {
            look.accent != 0 -> Color(look.accent)
            look.background == Background.System -> systemTint(context) ?: look.background.tint()
            else -> look.background.tint()
        }
    }
    val tint = when {
        dark && raw.luminance() < .46f -> lerp(raw, Color.White, .55f)
        !dark && raw.luminance() > .33f -> lerp(raw, Color.Black, .55f)
        else -> raw
    }.copy(alpha = 1f)
    val scheme = if (dark) darkColorScheme(
        primary = tint, onPrimary = Color(0xff102528), secondary = tint,
        surface = lerp(Color(0xff101216), tint, .045f), onSurface = foreground,
        surfaceVariant = lerp(Color(0xff14171b), tint, .115f),
        onSurfaceVariant = Color(0xffc1cace),
        primaryContainer = lerp(Color(0xff13171a), tint, .21f), onPrimaryContainer = tint,
    ) else lightColorScheme(
        primary = tint, onPrimary = Color.White, secondary = tint,
        surface = lerp(Color.White, tint, .042f), onSurface = foreground,
        surfaceVariant = lerp(Color.White, tint, .11f),
        primaryContainer = lerp(Color.White, tint, .2f), onPrimaryContainer = tint,
    )
    val family = remember(look.font, vm.artVersion) {
        when (look.font) {
            FontStyle.Rounded -> FontFamily(Typeface.create("sans-serif-rounded", Typeface.NORMAL))
            FontStyle.Serif -> FontFamily.Serif
            FontStyle.Mono -> FontFamily.Monospace
            FontStyle.Condensed -> FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
            FontStyle.Custom -> runCatching { FontFamily(Typeface.createFromFile(context.fontFile())) }
                .getOrDefault(FontFamily.SansSerif)
            else -> FontFamily.SansSerif
        }
    }
    val dir = remember(vm.catalog, vm.setup.names, vm.setup.hidden, vm.setup.folders, vm.setup.listFolders,
        vm.setup.favorites, vm.usage, vm.behavior.usageOrder) { Directory(vm.catalog, vm.setup, vm.usage) }
    val showBar = look.statusBar || !vm.setup.ready
    LaunchedEffect(dark, showBar, vm.resumeTick) {
        val bars = WindowCompat.getInsetsController(host.window, host.window.decorView)
        bars.isAppearanceLightStatusBars = !dark
        bars.isAppearanceLightNavigationBars = !dark
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (showBar) bars.show(WindowInsetsCompat.Type.statusBars())
        else bars.hide(WindowInsetsCompat.Type.statusBars())
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalLauncher provides vm, LocalDirectory provides dir, LocalFace provides family,
            LocalAccent provides tint, LocalInk provides foreground,
            LocalShadow provides if (dark) Shadow(Color(0x70000000), blurRadius = 6f) else null,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                Backdrop(look, vm.artVersion)
                CompositionLocalProvider(LocalWide provides (maxWidth >= 620.dp)) { content() }
            }
        }
    }
}

@Composable
fun Backdrop(look: Look, version: Int) {
    val context = LocalContext.current
    val background = look.background
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        if (background != Background.System) {
            val scale = minOf(1f, 2304f / maxOf(height, width).coerceAtLeast(1))
            val art by produceState<Bitmap?>(null, background, width, height, version) {
                if (width <= 0 || height <= 0) return@produceState
                value = withContext(Dispatchers.Default) {
                    when (background) {
                        Background.Photo -> runCatching { context.readPicture(context.wallpaperFile(), 3000) }.getOrNull()
                        Background.Ink -> null
                        else -> Scenery(background, (width * scale).toInt(), (height * scale).toInt()).draw()
                    }
                }
            }
            Box(Modifier.fillMaxSize().background(background.base()))
            art?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxSize().blur(look.blur.dp), contentScale = ContentScale.Crop)
            }
        }
        val overlay = if (look.lightText) Color.Black else Color.White
        val amount = (look.dim / 100f) + if (background == Background.System || background == Background.Photo) .14f else 0f
        if (amount > 0) Box(Modifier.fillMaxSize().background(overlay.copy(alpha = amount.coerceAtMost(.92f))))
    }
}
