package org.nathalaunch.launcher

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class LauncherTest {
    @Test fun nestedAndIncompleteExpressions() {
        val examples = mapOf(
            "2(1 + 3)^2" to "32", "1.5e2 + .75" to "150.75", "-2^2" to "-4",
            "2^3^2" to "512", "(-2)^2" to "4", "max(1, abs(-8), 4)" to "8",
            "round(pi, 2)" to "3.14", "log10(100)" to "2", "6 % 4" to "2",
            "!(1 > 2) && (sin(rad(90)) == 1)" to "true", "3 < 2 || false" to "false",
            "FACT(5)" to "120", "asin(1)" to "90", "2×3−1" to "5",
        )
        examples.forEach { (text, expected) -> assertEquals(text, expected, Calculator.evaluate(text)) }
        for (invalid in listOf("launcher", "2026", "1/0", "3+", "(1+2", "Clipboard(1)", "sqrt(-1)",
            "1 2+3", "!false + 3", "3**2", "(-1)^.5", "fact(1e8)", "(".repeat(80) + "0")) {
            assertNull(invalid, Calculator.evaluate(invalid))
        }
    }

    @Test fun searchPrefersTitleThenInitialsThenPackage() {
        val alias = Label("a", "Café Express", "My Coffee", "com.favorite.beans")
        assertTrue(alias.searchRank("cafe") < alias.searchRank("ce"))
        assertTrue(alias.searchRank("coffee") < alias.searchRank("beans"))
        assertTrue(alias.searchRank("cfx") < Int.MAX_VALUE)
        assertEquals(Int.MAX_VALUE, alias.searchRank("no match"))
    }

    @Test fun alphabetAndUsage() {
        val labels = listOf(Label("a", "Äpfel"), Label("b", "Atlas"), Label("c", "Zoo"), Label("d", "42"))
        val english = Alphabet(Locale.ENGLISH)
        val usage = mapOf("b" to Frequency(5, 4000))
        assertEquals(listOf("A", "Z", "#"), english.groups(labels, usage, true).keys.toList())
        assertEquals("b", english.groups(labels, usage, true).getValue("A").first().id)
        assertEquals("a", english.groups(labels, usage, false).getValue("A").first().id)
        assertEquals(listOf("A", "Z", "Ä", "#"),
            Alphabet(Locale.forLanguageTag("sv")).groups(labels, usage, false).keys.toList())
        assertEquals("N", Alphabet(Locale.ENGLISH) { "Nihongo" }.letter("日本語"))
    }

    @Test fun suggestionsRespectVisibilityAndAudio() {
        val setup = Setup(favorites = listOf("a"), hidden = setOf("b"), noSuggest = setOf("c"),
            headphones = setOf("a", "d", "b"))
        val keys = setOf("a", "b", "c", "d", "e", "f")
        val uses = keys.associateWith { Frequency(if (it == "d") 0 else 4, if (it == "f") 10_000 else 0) }
        assertEquals(listOf("d", "f", "e"), suggestedIds(setup, keys, uses, true, 10_000))
        assertEquals(listOf("f", "e"), suggestedIds(setup, keys, uses, false, 10_000))
    }

    @Test fun railClampsAndWavePeaksAtFinger() {
        for (height in listOf(70f, 260f, 1800f)) {
            val rail = RailGeometry(height, 29, 2.5f)
            assertEquals(0, rail.at(-600f))
            assertEquals(28, rail.at(height + 10f))
            for (i in 0..28) assertEquals(i, rail.at(rail.center(i)))
            assertEquals(1f, rail.wave(rail.center(9), 9), .00001f)
            assertEquals(rail.wave(rail.center(14), 12), rail.wave(rail.center(14), 16), .0001f)
        }
    }

    @Test fun selectedLetterFollowsTheThumbAndClearsAllFourEdges() {
        for (density in listOf(1f, 1.75f, 3f)) {
            val width = 320f * density
            val rail = RailGeometry(480f * density, 27, density)
            val near = rail.focus(8f * density, 240f * density, width)
            val middle = rail.focus(160f * density, 240f * density, width)
            assertEquals(152f * density, middle.inward - near.inward, .001f)
            assertEquals(240f * density, middle.y, .01f)
            for (px in 0..320 step 4) for (py in listOf(0, 3, 70, 145, 336, 479, 480)) {
                val x = px * density
                val y = py * density
                val focus = rail.focus(x, y, width)
                assertTrue(focus.inward in 25f * density..width - 25f * density)
                assertTrue(focus.y in 25f * density..rail.height - 25f * density)
                assertTrue(kotlin.math.hypot(focus.inward - x, focus.y - y) >= 57.99f * density)
            }
        }
    }

    @Test fun reminderKeepsShortInterruptionsAndResetsAfterLongBreaks() {
        val timer = BreakTimer(1000)
        timer.resume(1200)
        timer.pause(290_000)
        assertTrue(timer.brieflyAway(312_000))
        timer.resume(314_000)
        assertTrue(timer.foreground)
        assertEquals(1000L, timer.since)
        timer.pause(330_000)
        timer.pause(410_000)
        assertFalse(timer.brieflyAway(421_000))
        assertFalse(timer.foreground)
        timer.resume(490_000)
        assertEquals(490_000L, timer.since)
        assertEquals(20, BreakTimer.next(14))
        assertNull(BreakTimer.next(240))
    }

    @Test fun representativeColorIgnoresTransparentPixelsAndDownweightsWhite() {
        assertNull(dominantIconColor(intArrayOf(0x00001111, 0x40112233)))
        val blue = 0xff2288dd.toInt()
        assertEquals(blue, dominantIconColor(IntArray(10) { -1 } + intArrayOf(blue)))
    }

    @Test fun summaryRoundsToTheNextLocalBatch() {
        val zone = java.time.ZoneId.of("Asia/Kathmandu")
        val time = java.time.ZonedDateTime.of(2026, 12, 31, 21, 40, 0, 0, zone)
        val due = java.time.Instant.ofEpochMilli(nextSummary(time.toInstant().toEpochMilli(), zone)).atZone(zone)
        assertEquals(4, due.hour)
        assertEquals(0, due.minute)
        assertEquals(2027, due.year)
    }

    @Test fun restoringAnUnavailableWidgetKeepsItsPlaceAndReclaimsRecycledIds() {
        val setup = Setup(popups = mapOf(HOME to Popup(widgets = listOf(8, 3, 5), widgetHeight = 155),
            "camera" to Popup(widgets = listOf(2, 4))))
        val restored = setup.placeWidget(HOME, 4, 97, 3)
        assertEquals(listOf(8, 4, 5), restored.popup(HOME).widgets)
        assertEquals(155, restored.popup(HOME).widgetHeight)
        assertEquals(listOf(2), restored.popup("camera").widgets)
        assertEquals(restored, restored.placeWidget(HOME, 4, 100, 4))
        assertEquals(110, restored.placeWidget("mail", 9, 110).popup("mail").widgetHeight)
    }

    @Test fun swappingClockNeverDuplicatesOrDiscardsWidgetBindings() {
        val setup = Setup(popups = mapOf(HOME to Popup(widgets = listOf(1, 2, 3, 4), widgetHeight = 170)))
        val moved = setup.useAsClock(3)
        assertEquals(listOf(1, 2, 4), moved.popup(HOME).widgets)
        assertEquals(listOf(3), moved.popup(CLOCK_WIDGET).widgets)
        assertEquals(170, moved.popup(CLOCK_WIDGET).widgetHeight)
        val swapped = moved.useAsClock(1)
        assertEquals(listOf(3, 2, 4), swapped.popup(HOME).widgets)
        val full = swapped.withPopup(HOME) { it.copy(widgets = it.widgets + 5) }
        assertEquals(full, full.useAsClock(null))
        val restored = swapped.useAsClock(null)
        assertEquals(listOf(1, 3, 2, 4), restored.popup(HOME).widgets)
        assertTrue(restored.popup(CLOCK_WIDGET).widgets.isEmpty())
    }

    @Test fun archiveCannotChangeWebSuggestionProviderOrOptIntoKustom() {
        val setup = Setup(behavior = Behavior(web = "Bing", webSuggestions = true, excludedCalendars = setOf(32L)))
        val imported = Setup(behavior = Behavior(web = "Google", webSuggestions = true, kustom = true,
            excludedCalendars = setOf(45L)))
        val result = Archives.restore(Archives.encode(imported, false), setup)
        assertFalse(result.behavior.kustom)
        assertFalse(result.behavior.webSuggestions)
        assertEquals(setOf(32L), result.behavior.excludedCalendars)
    }

    @Test fun reorderedMembershipCannotCreateNestedOrRecursivePopups() {
        val source = Setup(folders = setOf("folder:1", "folder:2"),
            popups = mapOf("folder:1" to Popup(listOf("folder:1", "folder:2", "a", "a", "b"))))
        val result = Archives.restore(Archives.encode(source, false), Setup())
        assertEquals(listOf("a", "b"), result.popup("folder:1").members)
        assertEquals(listOf("a", "b"), result.popup("folder:1").members.move(-1, 0))
    }

    @Test fun archivesKeepLocalWidgetBindingsAndPermissions() {
        val old = Setup(popups = mapOf(HOME to Popup(widgets = listOf(42))))
        val imported = old.copy(favorites = listOf("a", "a", "b").move(2, 0),
            behavior = Behavior(contacts = true, events = true, weather = Place("Vienna", 48.0, 16.0)),
            look = Look(fontSize = 100), popups = mapOf(HOME to Popup(widgets = listOf(666))))
        val backup = Archives.encode(imported, false)
        val restored = Archives.restore(backup, old)
        assertFalse(backup.contains("Vienna"))
        assertFalse(backup.contains("666"))
        assertEquals(listOf(42), restored.popup(HOME).widgets)
        assertEquals(listOf("b", "a"), restored.favorites)
        assertEquals(26, restored.look.fontSize)
        assertFalse(restored.behavior.contacts || restored.behavior.events)
        assertEquals(old.favorites, Archives.restore(Archives.encode(imported, true), old).favorites)
        assertThrows(IllegalArgumentException::class.java) {
            Archives.restore("""{"version":99,"theme":{}}""", old)
        }
    }
}
