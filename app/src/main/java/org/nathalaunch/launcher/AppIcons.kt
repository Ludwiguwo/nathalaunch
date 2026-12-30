package org.nathalaunch.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import android.util.Xml
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.getSystemService
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File

data class Pack(val pkg: String, val name: String)

fun installedPacks(context: Context): List<Pack> {
    val pm = context.packageManager
    return listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme")
        .flatMap { pm.queryIntentActivities(Intent(it), 0) }
        .map { Pack(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .distinctBy { it.pkg }.sortedBy { it.name.lowercase() }
}

// Third-party appfilter XML supplies resource names, not resource IDs.
@android.annotation.SuppressLint("DiscouragedApi")
class IconPack(context: Context, private val pkg: String) {
    private val res: Resources = context.packageManager.getResourcesForApplication(pkg)
    private val icons = mutableMapOf<String, String>()
    private val fallback = mutableMapOf<String, String>()
    val drawables by lazy { icons.values.distinct().sorted() }
    private val byName by lazy { drawables.associateBy { iconName(it) } }

    init {
        val filter = res.getIdentifier("appfilter", "xml", pkg)
        if (filter != 0) res.getXml(filter).use { read(it) }
        else res.assets.open("appfilter.xml").use { stream ->
            read(Xml.newPullParser().apply { setInput(stream, "UTF-8") })
        }
    }

    private fun read(xml: XmlPullParser) {
        while (xml.next() != XmlPullParser.END_DOCUMENT && icons.size < 60_000) {
            if (xml.eventType != XmlPullParser.START_TAG || xml.name != "item") continue
            val key = xml.getAttributeValue(null, "component")?.removePrefix("ComponentInfo{")?.removeSuffix("}") ?: continue
            val name = xml.getAttributeValue(null, "drawable") ?: continue
            icons[key] = name
            fallback.putIfAbsent(key.substringBefore('/'), name)
        }
    }

    fun drawable(name: String): Drawable? {
        val id = res.getIdentifier(name, "drawable", pkg)
        return if (id == 0) null else res.getDrawable(id, null)
    }

    private fun direct(item: Entry): String? {
        val component = item.activity?.componentName ?: return null
        return icons[component.flattenToString()] ?: icons[component.flattenToShortString()] ?: fallback[item.pkg]
    }

    fun suggestions(item: Entry): List<String> {
        val candidates = listOf(item.label.original, item.title, item.pkg.substringAfterLast('.'), symbolName(item).orEmpty())
        return (listOfNotNull(direct(item)) + candidates.mapNotNull { byName[iconName(it).takeIf { s -> s.length >= 3 }] })
            .distinct()
    }

    fun match(item: Entry, auto: Boolean): Drawable? {
        val name = direct(item) ?: (if (auto) suggestions(item).firstOrNull() else null) ?: return null
        return drawable(name)
    }

    private fun iconName(name: String) = normalize(name).filter { it.isLetterOrDigit() }
}

fun Context.iconFile(id: String) = File(filesDir, "icon-" + java.util.UUID.nameUUIDFromBytes(id.toByteArray()))

object IconLoader {
    private val images = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val packs = LruCache<String, IconPack>(2)
    private val colors = LruCache<String, Int>(1200)

    @Synchronized
    fun pack(context: Context, pkg: String): IconPack? {
        if (pkg.isBlank()) return null
        return packs.get(pkg) ?: runCatching { IconPack(context, pkg) }.getOrNull()?.also { packs.put(pkg, it) }
    }

    fun invalidate() { images.evictAll(); packs.evictAll(); colors.evictAll() }

    fun dot(context: Context, item: Entry): Int? {
        colors.get(item.id)?.let { return it }
        val bitmap = image(context, item, "", null, themed = false, auto = false) ?: return null
        return runCatching {
            val small = bitmap.scale(16, 16)
            val readable = if (small.config == Bitmap.Config.HARDWARE) small.copy(Bitmap.Config.ARGB_8888, false) else small
            val pixels = IntArray(256)
            readable.getPixels(pixels, 0, 16, 0, 0, 16, 16)
            dominantIconColor(pixels)?.also { colors.put(item.id, it) }
        }.getOrNull()
    }

    fun image(context: Context, item: Entry, packId: String, override: String?, themed: Boolean, auto: Boolean): Bitmap? {
        val key = listOf(item.id, packId, override, themed, auto).joinToString("|")
        images.get(key)?.let { return it }
        val bitmap = runCatching {
            if (override == "photo" && context.iconFile(iconKey(item.id, packId)).isFile) {
                return@runCatching context.readPicture(context.iconFile(iconKey(item.id, packId)), 192)
            }
            val pack = pack(context, packId)
            val custom = override?.takeIf { it.startsWith("pack:") }?.substringAfter("pack:")?.let { pack?.drawable(it) }
            val icon = custom ?: pack?.match(item, auto) ?: item.activity?.getBadgedIcon(0) ?: item.shortcut?.let {
                context.getSystemService<LauncherApps>()?.getShortcutBadgedIconDrawable(it, 0)
            } ?: return@runCatching null
            val source = if (themed && Build.VERSION.SDK_INT >= 33 && icon is AdaptiveIconDrawable) {
                icon.monochrome ?: return@runCatching null
            } else if (themed) return@runCatching null else icon
            source.toBitmap(156, 156)
        }.getOrNull()
        if (bitmap != null) images.put(key, bitmap)
        return bitmap
    }
}

val glyphs = linkedMapOf(
    "Folder" to Icons.Outlined.Folder, "Star" to Icons.Outlined.StarOutline,
    "Phone" to Icons.Outlined.Phone, "Messages" to Icons.Outlined.ChatBubbleOutline,
    "Mail" to Icons.Outlined.MailOutline, "Internet" to Icons.Outlined.Language,
    "Camera" to Icons.Outlined.PhotoCamera, "Photos" to Icons.Outlined.PhotoLibrary,
    "Music" to Icons.Outlined.Headphones, "Video" to Icons.Outlined.PlayCircleOutline,
    "Clock" to Icons.Outlined.Schedule, "Calendar" to Icons.Outlined.CalendarToday,
    "Maps" to Icons.Outlined.Map, "People" to Icons.Outlined.PeopleOutline,
    "Settings" to Icons.Outlined.Settings, "Files" to Icons.Outlined.FolderOpen,
    "Games" to Icons.Outlined.SportsEsports, "Reading" to Icons.AutoMirrored.Outlined.MenuBook,
    "Calculator" to Icons.Outlined.Calculate, "Health" to Icons.Outlined.FavoriteBorder,
    "Notes" to Icons.Outlined.EditNote, "Weather" to Icons.Outlined.WbSunny,
    "Work" to Icons.Outlined.WorkOutline, "Travel" to Icons.Outlined.Flight,
    "Home" to Icons.Outlined.Home, "Shopping" to Icons.Outlined.ShoppingBag,
    "Money" to Icons.Outlined.AccountBalanceWallet, "Security" to Icons.Outlined.Lock,
    "Tools" to Icons.Outlined.Build, "Code" to Icons.Outlined.Code, "Apps" to Icons.Outlined.Apps,
)

private val patterns = listOf(
    "dialer|phone|call" to "Phone", "mail|inbox" to "Mail", "sms|messag|signal|telegram|chat|whatsapp" to "Messages",
    "browser|chrome|firefox|vivaldi|web" to "Internet", "camera" to "Camera", "photos|gallery" to "Photos",
    "music|spotify|audio|podcast" to "Music", "clock|alarm" to "Clock", "video|youtube|movie" to "Video",
    "calendar|agenda" to "Calendar", "map|navigat" to "Maps", "contacts|people" to "People",
    "settings" to "Settings", "file|document|download" to "Files", "calculator" to "Calculator",
    "note|todo|task" to "Notes", "weather" to "Weather", "books|reader" to "Reading",
    "wallet|bank" to "Money", "store|shop" to "Shopping", "pass|auth" to "Security",
).map { Regex(it.first) to it.second }

private fun symbolName(item: Entry): String? {
    if (item.folder) return "Folder"
    val name = item.label.normalized + " " + item.pkg.lowercase()
    val key = patterns.firstOrNull { it.first.containsMatchIn(name) }?.second ?: when (item.activity?.applicationInfo?.category) {
        ApplicationInfo.CATEGORY_GAME -> "Games"
        ApplicationInfo.CATEGORY_AUDIO -> "Music"
        ApplicationInfo.CATEGORY_VIDEO -> "Video"
        ApplicationInfo.CATEGORY_IMAGE -> "Photos"
        ApplicationInfo.CATEGORY_SOCIAL -> "People"
        ApplicationInfo.CATEGORY_NEWS -> "Reading"
        ApplicationInfo.CATEGORY_MAPS -> "Maps"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Work"
        else -> null
    }
    return key
}

fun symbol(item: Entry): ImageVector? = glyphs[symbolName(item)]

fun IconStyle.displayName() = if (this == IconStyle.Colors) "App-colored dots" else name

fun iconKey(id: String, pack: String) = "$pack|$id"

@Composable
fun AppIcon(item: Entry, size: Dp, forceVisible: Boolean = false) {
    val context = LocalContext.current
    val vm = model
    val look = vm.look
    val mode = if (forceVisible && look.icons == IconStyle.Hidden) IconStyle.Original else look.icons
    if (mode == IconStyle.Hidden) return
    val custom = vm.setup.customIcons[iconKey(item.id, look.pack)]
    val glyph = glyphs[custom]
    val style = if (custom != null) IconStyle.Original else mode
    val themed = style == IconStyle.Themed
    val dot by produceState<Int?>(null, item, style, vm.artVersion) {
        value = if (style == IconStyle.Colors) withContext(Dispatchers.IO) { IconLoader.dot(context, item) } else null
    }
    val bitmap by produceState<Bitmap?>(null, item, look.pack, style, custom, vm.artVersion, look.matchIcons) {
        value = null
        if ((!item.folder || custom != null) && glyph == null && (style == IconStyle.Original || themed)) {
            value = withContext(Dispatchers.IO) { IconLoader.image(context, item, look.pack, custom, themed, look.matchIcons) }
        }
    }
    val color = accent
    val dark = vm.look.lightText
    val baseColor = if (dark) Color(0xff102229) else Color(0xfffdf5ec)
    val symbol = glyph ?: if (style != IconStyle.Letters) symbol(item) else null
    val image = bitmap
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        when {
            style == IconStyle.Dots || style == IconStyle.Colors -> {
                val tone = dot?.let { Color(it) } ?: color
                val fill = when {
                    dark && tone.luminance() < .18f -> lerp(tone, Color.White, .42f)
                    !dark && tone.luminance() > .5f -> lerp(tone, Color.Black, .35f)
                    else -> tone
                }
                Box(Modifier.size(size * .32f).background(fill, CircleShape))
            }
            image != null && !themed -> Image(image.asImageBitmap(), null, Modifier.fillMaxSize())
            else -> Box(
                Modifier.fillMaxSize().background(lerp(color, ink, .15f), RoundedCornerShape(34)),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    image != null -> Image(image.asImageBitmap(), null, Modifier.fillMaxSize(.88f),
                        colorFilter = ColorFilter.tint(baseColor))
                    symbol != null -> Icon(symbol, null, Modifier.size(size * .59f), tint = baseColor)
                    else -> Text(item.title.take(1).uppercase(), fontFamily = face, color = baseColor,
                        fontSize = (size.value * .46f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        if (item.profile?.user != null && item.profile.user != android.os.Process.myUserHandle() &&
            (image == null || themed || look.pack.isNotEmpty())) {
            Icon(if (item.privateSpace) Icons.Outlined.Lock else Icons.Outlined.Work,
                if (item.privateSpace) "Private" else "Work",
                Modifier.align(Alignment.BottomEnd).size(size * .43f).background(baseColor, CircleShape).padding(2.dp),
                tint = color)
        }
    }
}
