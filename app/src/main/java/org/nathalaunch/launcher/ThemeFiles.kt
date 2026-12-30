package org.nathalaunch.launcher

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import java.io.File
import java.util.UUID

/**
 * Imported photos and fonts are installed by atomic rename. A hard link keeps the
 * previous file alive for a saved look without duplicating it or requesting storage access.
 */
internal class ThemeFiles(private val root: File) {
    private val saved = File(root, "theme-files")

    private fun find(id: String, fallback: String): File {
        if (id.isNotBlank() && id.length == 36 && id.all { it in "0123456789abcdef-" }) {
            val file = File(saved, id)
            if (file.isFile) return file
        }
        return File(root, fallback)
    }

    fun photo(id: String = "") = find(id, "wallpaper")
    fun font(id: String = "") = find(id, "custom-font")

    private fun retain(file: File): String {
        if (!file.isFile) return ""
        if (file.parentFile == saved) return file.name
        check(saved.isDirectory || saved.mkdirs())
        val copy = File(saved, UUID.randomUUID().toString())
        try {
            Os.link(file.path, copy.path)
        } catch (_: ErrnoException) {
            file.copyTo(copy)
        }
        return copy.name
    }

    fun snapshot(look: Look) = look.copy(
        photoId = if (look.background == Background.Photo) retain(photo(look.photoId)) else "",
        fontId = if (look.font == FontStyle.Custom) retain(font(look.fontId)) else "",
    )

    /** Only discard unreferenced private copies, never the active look or the original imports. */
    fun discardUnused(setup: Setup) {
        val references = (setup.savedThemes.values + setup.look).flatMap { listOf(it.photoId, it.fontId) }.toSet()
        saved.listFiles()?.forEach { if (it.isFile && it.name !in references) it.delete() }
    }
}

internal val Context.themeFiles: ThemeFiles get() = ThemeFiles(filesDir)
