package org.nathalaunch.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherUserInfo
import android.content.pm.ShortcutInfo
import android.icu.text.Transliterator
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.core.content.getSystemService
import java.util.Locale

data class Profile(
    val user: UserHandle,
    val quiet: Boolean,
    val privateSpace: Boolean,
    val hideLocked: Boolean,
)

data class Entry(
    val label: Label,
    val activity: LauncherActivityInfo? = null,
    val shortcut: ShortcutInfo? = null,
    val profile: Profile? = null,
) {
    val id get() = label.id
    val title get() = label.text
    val pkg get() = label.pkg
    val folder get() = id.startsWith("folder:")
    val privateSpace get() = profile?.privateSpace == true
}

data class Catalog(
    val apps: List<Entry> = emptyList(),
    val profiles: List<Profile> = emptyList(),
    val hostPermission: Boolean = false,
)

private fun loadProfile(launcher: LauncherApps, users: UserManager, user: UserHandle): Profile {
    val info = if (Build.VERSION.SDK_INT >= 35) checkNotNull(launcher.getLauncherUserInfo(user)) else null
    val privateSpace = Build.VERSION.SDK_INT >= 35 && info?.userType == UserManager.USER_TYPE_PROFILE_PRIVATE
    val hidden = Build.VERSION.SDK_INT >= 36 &&
        info?.userConfig?.getBoolean(LauncherUserInfo.PRIVATE_SPACE_ENTRYPOINT_HIDDEN) == true
    return Profile(user, users.isQuietModeEnabled(user), privateSpace, hidden)
}

fun shortcutKey(info: ShortcutInfo, prefix: String) = "shortcut:${prefix}${info.`package`}:${info.id}"

fun loadCatalog(context: Context): Catalog {
    val launcher = checkNotNull(context.getSystemService<LauncherApps>())
    val users = checkNotNull(context.getSystemService<UserManager>())
    val owner = Process.myUserHandle()
    val profiles = (listOf(owner) + launcher.profiles).distinct().mapNotNull { user ->
        if (user == owner) Profile(user, false, false, false)
        else runCatching { loadProfile(launcher, users, user) }.getOrNull()
    }
    val canQuery = runCatching { launcher.hasShortcutHostPermission() }.getOrDefault(false)
    val entries = mutableListOf<Entry>()
    for (profile in profiles) {
        if (profile.quiet) continue
        val user = profile.user
        val prefix = if (user == owner) "" else "${users.getSerialNumberForUser(user)}:"
        val activities = runCatching { launcher.getActivityList(null, user) }.getOrNull().orEmpty()
        for (item in activities) {
            val component = item.componentName
            if (component.packageName == context.packageName) continue
            val name = runCatching { item.label?.toString()?.trim() }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: component.packageName
            entries += Entry(
                Label(prefix + component.flattenToShortString(), name, pkg = component.packageName),
                activity = item, profile = profile,
            )
        }
        if (!canQuery || profile.privateSpace) continue
        val query = LauncherApps.ShortcutQuery().setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
        )
        val shortcuts = runCatching { launcher.getShortcuts(query, user) }.getOrNull().orEmpty()
        for (item in shortcuts.filter { it.isEnabled }.sortedBy { it.rank }) {
            val name = item.shortLabel?.toString()?.trim()?.takeIf(String::isNotEmpty) ?: continue
            entries += Entry(
                Label(shortcutKey(item, prefix), name, pkg = item.`package`),
                shortcut = item, profile = profile,
            )
        }
    }
    return Catalog(entries.distinctBy { it.id }, profiles.filter { it.user != owner }, canQuery)
}

/** Only the private section can resolve private entries, even if a restored file contains their IDs. */
class Directory(catalog: Catalog, setup: Setup, usage: Map<String, Frequency>) {
    val privateApps = catalog.apps.filter { it.privateSpace && it.profile?.quiet == false }.sortedBy { it.label.normalized }
    val entries = (catalog.apps.filterNot { it.privateSpace }.map { item ->
        val alias = setup.names[item.id]
        if (alias == null) item else item.copy(label = item.label.copy(text = alias))
    } + setup.folders.map { Entry(Label(it, setup.names[it] ?: "Folder")) }).associateBy { it.id }
    val public = entries.values
    val apps = public.filter { it.shortcut == null }
    val shortcuts = public.filter { it.shortcut != null }
    val visible = apps.filter { it.id !in setup.hidden && (!it.folder || it.id in setup.listFolders) }
    val personalIds = public.mapTo(mutableSetOf()) { it.id }
    val profiles = catalog.profiles
    val hasShortcuts = catalog.hostPermission
    private val alphabet = Alphabet(Locale.getDefault()) {
        if (Build.VERSION.SDK_INT >= 29) Romanizer.latin(it) else it
    }
    val sections = alphabet.groups(visible.map { it.label }, usage, setup.behavior.usageOrder)
        .mapValues { (_, labels) -> labels.map { entries.getValue(it.id) } }
    val favorites = setup.favorites.filter { it in personalIds }.mapNotNull(entries::get)

    fun homeEntries(setup: Setup, usage: Map<String, Frequency>, connected: Boolean): List<Entry> {
        val suggestions = suggestedIds(setup, apps.mapTo(mutableSetOf()) { it.id }, usage, connected)
        return favorites + suggestions.mapNotNull(entries::get)
    }

    fun shortcutsFor(item: Entry) = shortcuts.filter {
        it.pkg == item.pkg && it.profile == item.profile &&
            (it.shortcut?.activity == null || it.shortcut.activity == item.activity?.componentName)
    }

    fun search(query: String, setup: Setup, usage: Map<String, Frequency>): List<Entry> {
        val key = normalize(query)
        if (key.isEmpty()) return usage.entries.sortedByDescending { it.value.lastUse }
            .filter { it.key !in setup.hidden && it.key in personalIds }
            .mapNotNull { entries[it.key] }.take(8)
        return public.asSequence().filter {
            (setup.behavior.hiddenInSearch || it.id !in setup.hidden) &&
                (setup.behavior.shortcutsInSearch || it.shortcut == null)
        }.map { it to it.label.searchRank(key) }.filter { it.second < Int.MAX_VALUE }
            .sortedWith(compareBy<Pair<Entry, Int>> { it.second }
                .thenBy { it.first.shortcut != null }
                .thenByDescending { usage[it.first.id]?.count ?: 0 }
                .thenBy { it.first.label.normalized })
            .map { it.first }.take(80).toList()
    }

    @androidx.annotation.RequiresApi(29)
    private object Romanizer {
        private val service by lazy { Transliterator.getInstance("Any-Latin; Latin-ASCII") }
        fun latin(name: String): String = service.transliterate(name)
    }
}
