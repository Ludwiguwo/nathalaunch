package org.nathalaunch.launcher

import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

private fun InputStream.limited(maxBytes: Int): ByteArray {
    val bytes = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        require(bytes.size() + read <= maxBytes)
        bytes.write(buffer, 0, read)
    }
    return bytes.toByteArray()
}

class FileActions(private val activity: MainActivity) {
    private val vm get() = activity.vm
    private var operation = ""
    private var target = ""
    private var pack = ""
    private val open = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) receive(uri)
    }
    private val create = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val snapshot = vm.setup
            val themeOnly = operation == "theme"
            activity.lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = Archives.encode(snapshot, themeOnly).toByteArray()
                        require(bytes.size <= Archives.MAX_BYTES)
                        checkNotNull(activity.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                    }
                }
                activity.message(if (result.isSuccess) "Saved" else "Could not save this file.")
            }
        }
    }

    fun restore(state: Bundle?) {
        operation = state?.getString("files.op").orEmpty()
        target = state?.getString("files.target").orEmpty()
        pack = state?.getString("files.pack").orEmpty()
    }

    fun save(out: Bundle) {
        out.putString("files.op", operation)
        out.putString("files.target", target)
        out.putString("files.pack", pack)
    }

    fun export(theme: Boolean) {
        operation = if (theme) "theme" else "setup"
        runCatching { create.launch("nathalaunch-$operation.json") }
            .onFailure { activity.message("No document provider found.") }
    }

    fun choose(type: String, id: String = "") {
        operation = type
        target = id
        pack = vm.look.pack
        val formats = when (type) {
            "font" -> arrayOf("*/*")
            "restore", "theme" -> arrayOf("application/json", "text/plain", "application/octet-stream")
            else -> arrayOf("image/*")
        }
        runCatching { open.launch(formats) }.onFailure { activity.message("No document provider found.") }
    }

    private fun receive(uri: Uri) {
        val op = operation
        val id = target
        val key = iconKey(id, pack)
        val current = vm.setup
        activity.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = requireNotNull(activity.contentResolver.openInputStream(uri))
                    if (op == "restore" || op == "theme") {
                        val text = stream.use { it.limited(Archives.MAX_BYTES).decodeToString() }
                        if (op == "theme") require(Archives.json.decodeFromString<Archive>(text).theme != null)
                        Archives.restore(text, current)
                    } else {
                        val output = when (op) {
                            "font" -> activity.themeFiles.font()
                            "icon" -> activity.iconFile(key)
                            else -> activity.themeFiles.photo()
                        }
                        val temp = File.createTempFile("pending-", ".file", activity.filesDir)
                        try {
                            stream.use { input -> temp.writeBytes(input.limited(if (op == "font") 12_000_000 else 32_000_000)) }
                            if (op == "font") Typeface.Builder(temp).build() ?: error("Invalid font")
                            else activity.readPicture(temp, 128).recycle()
                            check(temp.renameTo(output))
                        } finally {
                            temp.delete()
                        }
                        null
                    }
                }
            }
            if (result.isFailure) {
                activity.message("Unable to read this file. Check its format and size.")
                return@launch
            }
            when (op) {
                "restore", "theme" -> {
                    vm.update { checkNotNull(result.getOrNull()) }
                    vm.home()
                    activity.message("Restored")
                }
                "font" -> vm.appearance { it.copy(font = FontStyle.Custom, fontId = "") }
                "icon" -> {
                    vm.update { it.copy(customIcons = it.customIcons + (key to "photo")) }
                    if (vm.current?.page == Page.IconChoice && vm.current?.id == id) vm.back()
                }
                else -> vm.appearance { it.copy(background = Background.Photo, photoId = "") }
            }
            IconLoader.invalidate()
            vm.artVersion++
        }
    }
}
