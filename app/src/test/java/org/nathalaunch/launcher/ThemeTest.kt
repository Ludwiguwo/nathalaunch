package org.nathalaunch.launcher

import org.junit.Assert.*
import org.junit.Test

class ThemeTest {
    @Test fun everyBuiltInThemeTravelsAloneWithoutPersonalData() {
        val existing = Setup(ready = true, favorites = listOf("private-favorite"),
            savedThemes = mapOf("local-only-name" to Look(fontSize = 21)),
            popups = mapOf(HOME to Popup(widgets = listOf(1234))))
        assertEquals(Background.entries.toSet() - Background.Photo - Background.System,
            builtInThemes.values.map { it.background }.toSet())
        for ((name, preset) in builtInThemes) {
            val text = Archives.encode(existing.copy(look = preset), true)
            assertFalse(text.contains("private-favorite"))
            assertFalse(text.contains("local-only-name"))
            assertEquals(name, existing.copy(look = preset), Archives.restore(text, existing))
            assertTrue(name, preset.pack.isEmpty() && preset.font != FontStyle.Custom)
        }
    }

    @Test fun choosingAPresetKeepsPersonalControlsUsable() {
        val custom = Look(format = "24 hour", showDate = false, battery = true, labels = false,
            statusBar = false, topSpace = 23, alphabet = LetterSide.Left, quickButton = false)
        for ((name, preset) in builtInThemes) {
            val result = custom.withPreset(preset)
            assertEquals(name, "24 hour", result.format)
            assertFalse(name, result.showDate || result.statusBar || result.quickButton)
            assertTrue(name, result.battery)
            assertEquals(name, 23, result.topSpace)
            assertEquals(name, LetterSide.Left, result.alphabet)
            assertTrue(name, result.labels || result.icons != IconStyle.Hidden)
            assertEquals(result, result.sanitized())
        }
    }

    @Test fun mediaReferencesNeverCrossTheArchiveBoundary() {
        val local = Look(background = Background.Photo, font = FontStyle.Custom,
            photoId = "local-image", fontId = "local-typeface")
        val setup = Setup(ready = true, look = local, savedThemes = mapOf("Current" to local))
        for (themeOnly in listOf(true, false)) {
            val json = Archives.encode(setup, themeOnly)
            assertFalse(json.contains("local-image") || json.contains("local-typeface"))
            val injected = if (themeOnly) Archive(theme = local) else Archive(setup = setup)
            val restored = Archives.restore(Archives.json.encodeToString(injected), Setup())
            assertEquals(local.portable(), restored.look)
            if (!themeOnly) assertEquals(local.portable(), restored.savedThemes["Current"])
        }
    }

    @Test fun savedThemesRoundTripAndRespectImportBounds() {
        val custom = Setup(ready = true, savedThemes = mapOf(
            "Garden" to Look(background = Background.Bloom, clockSize = 45),
            "Night" to Look(background = Background.Orbit, blur = 125, iconSize = -1),
        ))
        val restored = Archives.restore(Archives.encode(custom, false), Setup())
        assertEquals(custom.savedThemes["Garden"], restored.savedThemes["Garden"])
        assertEquals(40, restored.savedThemes["Night"]?.blur)
        assertEquals(24, restored.savedThemes["Night"]?.iconSize)
        val invalid = Setup(savedThemes = mapOf(" " to Look()))
        assertThrows(IllegalArgumentException::class.java) {
            Archives.restore(Archives.encode(invalid, false), Setup())
        }
        val legacy = """{"version":1,"setup":{"ready":true,"look":{"background":"Dusk"}}}"""
        val old = Archives.restore(legacy, Setup())
        assertEquals(Background.Dusk, old.look.background)
        assertTrue(old.savedThemes.isEmpty())
    }
}
