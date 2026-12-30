package org.nathalaunch.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.Contacts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.getSystemService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray

val engines = linkedMapOf(
    "DuckDuckGo" to "https://duckduckgo.com/?q=",
    "Google" to "https://www.google.com/search?q=",
    "Brave" to "https://search.brave.com/search?q=",
    "Bing" to "https://www.bing.com/search?q=",
    "Kagi" to "https://kagi.com/search?q=",
    "Perplexity" to "https://www.perplexity.ai/search?q=",
    "Startpage" to "https://www.startpage.com/sp/search?query=",
    "Off" to "",
)

private fun suggestions(engine: String, query: String): List<String> {
    val term = Uri.encode(query)
    val address = when (engine) {
        "DuckDuckGo" -> "https://duckduckgo.com/ac/?q=$term&type=list"
        "Google" -> "https://suggestqueries.google.com/complete/search?client=firefox&q=$term"
        "Bing" -> "https://api.bing.com/osjson.aspx?query=$term"
        else -> return emptyList()
    }
    val raw = JSONArray(requestText(address))
    val results = raw.optJSONArray(1) ?: raw
    return (0 until minOf(results.length(), 4)).map { i ->
        results.optJSONObject(i)?.optString("phrase") ?: results.optString(i)
    }.filter { it.isNotBlank() && it != query }.distinct()
}

private data class Contact(val name: String, val uri: Uri)

@SuppressLint("MissingPermission")
private fun contacts(host: MainActivity, query: String): List<Contact> {
    if (!host.can(Manifest.permission.READ_CONTACTS)) return emptyList()
    val uri = Uri.withAppendedPath(Contacts.CONTENT_FILTER_URI, Uri.encode(query))
    return buildList {
        host.contentResolver.query(uri, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY),
            null, null, Contacts.DISPLAY_NAME_PRIMARY)?.use { c ->
            while (size < 4 && c.moveToNext()) {
                val name = c.getString(2) ?: continue
                val lookup = Contacts.getLookupUri(c.getLong(0), c.getString(1)) ?: continue
                add(Contact(name, lookup))
            }
        }
    }
}

@Composable
fun SearchPane() {
    val vm = model
    val host = activity
    val dir = directory
    val color = MaterialTheme.colorScheme
    var field by remember { mutableStateOf(TextFieldValue(vm.query, selection = TextRange(vm.query.length))) }
    val query = vm.query.trim()
    val behavior = vm.behavior
    val answer = remember(query) { Calculator.evaluate(query) }
    val results = remember(dir, query, behavior, vm.usage) { dir.search(query, vm.setup, vm.usage) }
    val key = remember(query) { normalize(query) }
    val privateAction = (key == "private" || key == "private space") && dir.profiles.any { it.privateSpace }
    val settingsAction = key.isNotEmpty() && "nathalaunch settings".contains(key)
    val engine = behavior.web
    val web = engines[engine].orEmpty()
    val people by produceState(emptyList<Contact>(), query, behavior.contacts) {
        value = emptyList()
        if (behavior.contacts && query.length >= 2) {
            delay(100)
            value = withContext(Dispatchers.IO) { runCatching { contacts(host, query) }.getOrDefault(emptyList()) }
        }
    }
    val hints by produceState(emptyList<String>(), engine, query, behavior.webSuggestions) {
        value = emptyList()
        if (behavior.webSuggestions && query.length in 2..120 && answer == null && !privateAction) {
            delay(350)
            value = withContext(Dispatchers.IO) { runCatching { suggestions(engine, query) }.getOrDefault(emptyList()) }
        }
    }
    fun browse(text: String) {
        if (web.isNotEmpty() && host.web(web + Uri.encode(text))) vm.home()
    }
    fun copy() {
        host.getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText("Result", answer))
        if (android.os.Build.VERSION.SDK_INT < 33) host.message("Copied result")
    }
    val focus = remember { FocusRequester() }
    val state = rememberLazyListState()
    LaunchedEffect(query) { state.scrollToItem(0) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(Modifier.fillMaxSize().background(color.surface.copy(.78f))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.back() }
        .windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.widthIn(max = 630.dp).fillMaxHeight().padding(horizontal = 24.dp, vertical = 12.dp)) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, verticalArrangement = Arrangement.Bottom) {
                if (privateAction) {
                    item { Option(Icons.Outlined.Lock, "Private space") { vm.open(Page.PrivateSpace) } }
                }
                if (answer != null) item { Option(Icons.Outlined.Calculate, "= $answer", "Copy result") { copy() } }
                if (query.isEmpty() && results.isNotEmpty()) item { Caption("Recent") }
                items(results.size, key = { results[it].id }) { i -> AppRow(results[i], inPanel = true) }
                if (query.isEmpty()) {
                    item { Option(Icons.Outlined.Apps, "All apps") { host.action(ALL_APPS, dir) } }
                    item { Option(Icons.Outlined.Settings, "Nathalaunch settings") { vm.open(Page.Settings) } }
                } else {
                    if (settingsAction) {
                        item { Option(Icons.Outlined.Settings, "Nathalaunch settings") { vm.open(Page.Settings) } }
                    }
                    if (people.isNotEmpty()) item { Caption("Contacts") }
                    items(people.size) { i ->
                        Option(Icons.Outlined.PersonOutline, people[i].name) {
                            host.startSafe(Intent(Intent.ACTION_VIEW, people[i].uri))
                        }
                    }
                    if (results.isEmpty() && answer == null && people.isEmpty() && !privateAction && !settingsAction) {
                        item { Hint("No matching apps") }
                    }
                    if (web.isNotEmpty()) {
                        item { Option(Icons.Outlined.Language, "Search with $engine") { browse(query) } }
                        items(hints.size) { i -> Option(Icons.Outlined.Search, hints[i]) { browse(hints[i]) } }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().background(color.surfaceVariant, RoundedCornerShape(32.dp)).padding(5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::back) { Icon(Icons.Outlined.KeyboardArrowDown, "Close search", tint = color.onSurface) }
                BasicTextField(
                    value = field,
                    onValueChange = {
                        field = if (it.text.length <= 240) it else it.copy(text = it.text.take(240))
                        vm.query = field.text
                    },
                    modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Search apps" },
                    textStyle = TextStyle(fontFamily = face, color = color.onSurface, fontSize = 18.sp),
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onSearch = {
                        when {
                            answer != null -> copy()
                            privateAction -> vm.open(Page.PrivateSpace)
                            results.isNotEmpty() -> host.launch(results.first())
                            settingsAction -> vm.open(Page.Settings)
                            people.isNotEmpty() -> host.startSafe(Intent(Intent.ACTION_VIEW, people.first().uri))
                            query.isNotBlank() -> browse(query)
                        }
                    }),
                    decorationBox = { input ->
                        if (vm.query.isEmpty()) Text("Search or calculate", color = color.onSurfaceVariant, fontSize = 17.sp)
                        input()
                    },
                )
                IconButton(onClick = { if (vm.query.isNotEmpty()) { field = TextFieldValue(); vm.query = "" } else vm.open(Page.SearchOptions) }) {
                    if (vm.query.isEmpty()) Icon(Icons.Outlined.Tune, "Search settings", tint = accent)
                    else Icon(Icons.Outlined.Clear, "Clear", tint = color.onSurface)
                }
            }
        }
    }
}
