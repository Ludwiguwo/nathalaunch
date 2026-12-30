package org.nathalaunch.launcher

import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.hypot

@RunWith(AndroidJUnit4::class)
class ArtworkTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun savedLookKeepsItsMediaAcrossImportsWithoutDuplicatingTheNextSave() {
        val root = Files.createTempDirectory(context.cacheDir.toPath(), "theme-test").toFile()
        try {
            val files = ThemeFiles(root)
            files.photo().writeText("first photo")
            files.font().writeText("first font")
            val look = files.snapshot(Look(background = Background.Photo, font = FontStyle.Custom))
            assertTrue(look.photoId.isNotBlank() && look.fontId.isNotBlank())
            assertEquals(look, files.snapshot(look))
            // The import flow replaces each file in one rename, never writing over the old inode.
            val next = root.resolve("pending")
            next.writeText("next photo")
            assertTrue(next.renameTo(files.photo()))
            next.writeText("next font")
            assertTrue(next.renameTo(files.font()))
            val savedPhoto = files.photo(look.photoId)
            val savedFont = files.font(look.fontId)
            files.discardUnused(Setup(savedThemes = mapOf("First" to look)))
            assertEquals("first photo", savedPhoto.readText())
            assertEquals("first font", savedFont.readText())
            files.discardUnused(Setup(look = look))
            assertTrue(savedPhoto.isFile && savedFont.isFile)
            files.discardUnused(Setup())
            assertFalse(savedPhoto.exists() || savedFont.exists())
            assertEquals("next photo", files.photo().readText())
            assertEquals("next font", files.font().readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun markHasVisibleDetailInsideAndroidsAdaptiveIconSafeCircle() {
        val icon = context.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
        val layers = mutableListOf(icon.foreground)
        if (Build.VERSION.SDK_INT >= 33) layers += requireNotNull(icon.monochrome)
        for (layer: Drawable in layers) {
            val art = layer.toBitmap(324, 324)
            var painted = 0
            var radius = 0.0
            for (x in 0 until art.width) {
                for (y in 0 until art.height) {
                    if (Color.alpha(art.getPixel(x, y)) <= 127) continue
                    painted++
                    radius = maxOf(radius, hypot(x - 161.5, y - 161.5))
                }
            }
            assertTrue("The mark must remain legible at launcher size ($painted pixels)", painted > 7900)
            assertTrue("Sparrow tips must fit inside the 66 dp safe circle ($radius px)", radius <= 99.0)
        }
    }

    @Test fun themeArtworkIsOpaqueAndReadableUnderAppNames() {
        val failures = mutableListOf<String>()
        for ((width, height) in listOf(360 to 800, 800 to 480, 800 to 1100)) {
            for ((name, preset) in builtInThemes) {
                val wide = width >= 620
                val image = context.renderBackground(preset.background, width, height, wide)
                if (preset.background == Background.Ink) assertNull(image) else assertNotNull(name, image)
                val ink = preset.foreground().toArgb()
                var worst = Double.MAX_VALUE
                fun sample(columns: IntRange, rows: IntRange) {
                    for (u in columns step 3) for (v in rows step 2) {
                        val at = image?.getPixel(u * width / 100, v * height / 100) ?: preset.background.base().toArgb()
                        assertEquals(name, 255, Color.alpha(at))
                        worst = minOf(worst, ColorUtils.calculateContrast(ink, at))
                    }
                }
                sample(11..44, 10..93)
                if (wide) sample(56..80, (if (width > height) 40 else 27)..92)
                if (worst < 4.5) failures += "$name at ${width}x$height has a minimum contrast of $worst"
                image?.recycle()
            }
        }
        assertTrue(failures.joinToString(), failures.isEmpty())
    }
}
