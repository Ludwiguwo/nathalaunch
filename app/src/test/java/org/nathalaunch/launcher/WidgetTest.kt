package org.nathalaunch.launcher

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class WidgetTest {
    @Test fun draggingUsesStableIdsAndKeepsContentsEvenWhenAnAreaIsFull() {
        val note = WidgetSpec(Builtin.Note, note = "Local", width = 64)
        val start = Setup().addBuiltin(HOME, note).placeWidget(HOME, 21, 181)
            .placeWidget(HOME, 22, 126).placeWidget(HOME, 23, 195).placeWidget(CLOCK_WIDGET, 24, 117)
        val bound = WidgetRef(CLOCK_WIDGET, 24)
        assertEquals(start, start.dropWidget(bound, WidgetDrop(HOME, before = 21)))
        val arranged = start.dropWidget(WidgetRef(HOME, 23), WidgetDrop(HOME, before = 21))
        assertEquals(listOf(-1, 23, 21, 22), arranged.popup(HOME).widgets)
        val gap = favoriteGap(2)
        val moved = arranged.dropWidget(WidgetRef(HOME, -1), WidgetDrop(gap, position = 78))
        assertEquals(note.copy(position = 78), moved.widget(gap, -1))
        assertEquals(moved, moved.dropWidget(WidgetRef(HOME, -1), WidgetDrop(ABOVE_WIDGETS)))
        val placed = moved.dropWidget(bound, WidgetDrop(gap, before = -1, layout = WidgetLayout.Stack))
        assertEquals(listOf(24, -1), placed.popup(gap).widgets)
        assertEquals(117, placed.widget(gap, 24).height)
        assertEquals(WidgetLayout.Stack, placed.popup(gap).layout)
        assertTrue(placed.popup(CLOCK_WIDGET).widgets.isEmpty())
        assertEquals(placed, placed.dropWidget(WidgetRef(gap, 24), WidgetDrop(gap, before = 24)))
        assertEquals(5, placed.popups.values.flatMap { it.widgets }.distinct().size)
    }

    @Test fun resizingAnchorsTheOppositeEdgeAndClampsDimensions() {
        val note = WidgetSpec(Builtin.Note, width = 60, position = 25, height = 190)
        // The widget occupies 30..210 dp in a 300 dp row.
        val start = note.resized(300f, -30f, 0f, -65f)
        assertEquals(70, start.width)
        assertEquals(0, start.position)
        assertEquals(125, start.height)
        val end = note.resized(300f, 0f, 30f, 15f)
        assertEquals(70, end.width)
        assertEquals(33, end.position)
        assertEquals(205, end.height)
        assertEquals(note.copy(height = 88), note.resized(300f, 0f, 0f, -600f))
        val small = note.resized(300f, 0f, -700f, 800f)
        assertEquals(50, small.width)
        assertEquals(20, small.position)
        assertEquals(540, small.height)
        assertEquals(100, note.resized(90f, -20f, 0f, 0f).width)
        assertEquals(note, note.resized(0f, -300f, 0f, 0f))
    }

    @Test fun placementSurvivesBackupWithoutExportingPrivateWidgetData() {
        val gap = favoriteGap(3)
        val note = WidgetSpec(Builtin.Note, width = 68, position = 47, note = "Confidential")
        val setup = Setup().addBuiltin(gap, note).placeWidget(gap, 98275, 156)
        val file = Archives.encode(setup, false)
        assertFalse(file.contains("Confidential"))
        assertFalse(file.contains("98275"))
        val restored = Archives.restore(file, Setup())
        assertEquals(listOf(gap), restored.widgetGaps())
        assertEquals(note.copy(note = ""), restored.widgetSpecs.getValue(restored.popup(gap).widgets.single()))
        assertEquals(100, note.copy(position = 370).normalized().horizontalPosition)
        assertEquals(0, note.copy(position = null, align = WidgetAlign.Start).horizontalPosition)
        assertFalse(favoriteGap(0).isHomeArea())
        assertFalse(favoriteGap(3001).isHomeArea())
        assertFalse("favorite-gap:+2".isHomeArea())
    }

    @Test fun migratingThePreviousSetupKeepsBindingsAndIndependentSizes() {
        val legacy = """{"ready":true,"popups":{"home":{"widgets":[8,9],"widgetHeight":211},
            "camera":{"widgets":[72],"widgetHeight":98}}}"""
        val original = Archives.json.decodeFromString<Setup>(legacy)
        val resized = original.changeWidget(9) { it.copy(height = 360, width = 73) }
        val moved = resized.moveWidget("camera", 72, HOME)
        val saved = Archives.json.decodeFromString<Setup>(Archives.json.encodeToString(moved))
        assertEquals(listOf(8, 9, 72), saved.popup(HOME).widgets)
        assertTrue(saved.popup("camera").widgets.isEmpty())
        assertEquals(211, saved.widget(HOME, 8).height)
        assertEquals(360, saved.widget(HOME, 9).height)
        assertEquals(73, saved.widget(HOME, 9).width)
        assertEquals(98, saved.widget(HOME, 72).height)
        assertEquals(WidgetLayout.Adaptive, saved.popup(HOME).layout)
    }

    @Test fun duplicateBuiltinTypesDoNotShareContentsAndMovesKeepStyles() {
        val note = WidgetSpec(Builtin.Note, note = "Local", surface = WidgetSurface.Tint, radius = 11)
        val s = Setup().addBuiltin(HOME, note).addBuiltin(HOME, note.copy(note = "Other"))
        val (first, second) = s.popup(HOME).widgets
        assertTrue(first < 0 && second < 0 && first != second)
        val changed = s.changeWidget(first) { it.copy(note = "Changed") }.moveWidget(HOME, first, "mail")
        assertEquals(note.copy(note = "Changed"), changed.widget("mail", first))
        assertEquals("Other", changed.widget(HOME, second).note)
        val removed = changed.removeWidget("mail", first)
        assertFalse(first in removed.widgetSpecs)
        assertEquals(listOf(second), removed.popup(HOME).widgets)
        assertEquals(changed, changed.removeWidget(HOME, first))
        assertEquals(removed, removed.changeWidget(first) { it.copy(note = "Stale edit") })
    }

    @Test fun fullDestinationsAndStaleReplacementsDoNotDiscardTheOriginal() {
        val s = Setup().placeWidget(HOME, 3, 92).placeWidget(HOME, 4, 190)
            .addBuiltin(HOME, WidgetSpec(Builtin.Focus)).addBuiltin(HOME, WidgetSpec(Builtin.Month))
            .placeWidget(CLOCK_WIDGET, 55, 121)
        assertEquals(s, s.moveWidget(CLOCK_WIDGET, 55, HOME))
        assertEquals(s, s.addBuiltin(HOME, WidgetSpec(Builtin.Checklist)))
        assertEquals(s, s.addBuiltin(HOME, WidgetSpec(Builtin.Checklist), 555))
        assertEquals(s, s.placeWidget(HOME, 20, 120, 555))
        val next = s.addBuiltin(HOME, WidgetSpec(Builtin.Clock), 4)
        assertEquals(3, next.popup(HOME).widgets.first())
        assertEquals(Builtin.Clock, next.widgetSpecs[next.popup(HOME).widgets[1]]?.kind)
        assertFalse(4 in next.widgetSpecs)
        val replaceId = next.popup(HOME).widgets[1]
        val bound = next.placeWidget(HOME, 77, 149, replaceId)
        assertFalse(replaceId in bound.widgetSpecs)
        assertEquals(77, bound.popup(HOME).widgets[1])
        assertEquals(149, bound.widget(HOME, 77).height)
    }

    @Test fun restoringMultiWidgetClockRequiresRoomAndPreservesLegacyHeights() {
        val s = Setup(popups = mapOf(HOME to Popup(widgets = listOf(1, 2), widgetHeight = 99),
            CLOCK_WIDGET to Popup(widgets = listOf(3, 4), widgetHeight = 275)))
        assertEquals(s, s.useAsClock(1))
        val full = s.placeWidget(HOME, 5, 194)
        assertEquals(full, full.useAsClock(null))
        val restored = s.useAsClock(null)
        assertEquals(listOf(3, 4, 1, 2), restored.popup(HOME).widgets)
        assertEquals(listOf(275, 275, 99, 99), restored.popup(HOME).widgets.map { restored.widget(HOME, it).height })
        assertTrue(restored.popup(CLOCK_WIDGET).widgets.isEmpty())
    }

    @Test fun folderDeletionDropsOnlyThatFoldersWidgetData() {
        val initial = Setup(folders = setOf("folder:1")).addBuiltin(HOME, WidgetSpec(Builtin.Today))
            .addBuiltin("folder:1", WidgetSpec(Builtin.Note, note = "Disappear"))
        val s = initial.withoutFolder("folder:1")
        assertEquals(s.popup(HOME).widgets.toSet(), s.widgetSpecs.keys)
        assertFalse(Archives.json.encodeToString(s).contains("Disappear"))
    }

    @Test fun templatesTravelWithoutPrivateContentsOrGrantsAndNeverOverwriteLocalWidgets() {
        val card = WidgetSpec(Builtin.Checklist, height = 265, surface = WidgetSurface.Tint,
            tasks = listOf(WidgetTask("private-task")), title = "private-title", note = "private-note",
            date = 234567L, zone = "Europe/Vienna", apps = listOf("private-app"), endMillis = 123456789L)
        val s = Setup().addBuiltin(ABOVE_WIDGETS, card).placeWidget(ABOVE_WIDGETS, 654321, 128)
            .withPopup(ABOVE_WIDGETS) { it.copy(layout = WidgetLayout.Grid) }
        val exported = Archives.encode(s, false)
        for (sensitive in listOf("private-", "234567", "Vienna", "123456789", "654321"))
            assertFalse(sensitive, exported.contains(sensitive))
        val restored = Archives.restore(exported, Setup())
        assertEquals(WidgetLayout.Grid, restored.popup(ABOVE_WIDGETS).layout)
        val fresh = restored.widgetSpecs.getValue(restored.popup(ABOVE_WIDGETS).widgets.single())
        assertEquals(WidgetSpec(Builtin.Checklist, height = 265, surface = WidgetSurface.Tint), fresh)
        val local = Setup().addBuiltin(ABOVE_WIDGETS, WidgetSpec(Builtin.Note, note = "Keep"))
        val merged = Archives.restore(exported, local)
        assertEquals(local.widgetSpecs, merged.widgetSpecs)
        assertEquals(local.popup(ABOVE_WIDGETS).widgets, merged.popup(ABOVE_WIDGETS).widgets)
        assertTrue(Archives.json.decodeFromString<Archive>(Archives.encode(s, true)).widgetTemplates.isEmpty())
    }

    @Test fun importedWidgetIdsContentAndAlarmsAreUntrusted() {
        val forged = WidgetSpec(Builtin.Focus, height = 100000, opacity = -42, radius = 1000, width = 3,
            minutes = -5, endMillis = Long.MAX_VALUE, pausedMillis = 111, note = "payload")
        val fake = Setup(widgetSpecs = mapOf(-4 to forged), popups = mapOf(
            HOME to Popup(widgets = listOf(-4, 21), rotateSeconds = -100)))
        val file = Archive(setup = fake, widgetTemplates = mapOf(HOME to List(10) { forged }, "mail" to listOf(forged)))
        val current = Setup().placeWidget(CLOCK_WIDGET, 15, 103)
        val s = Archives.restore(Archives.json.encodeToString(file), current)
        assertEquals(listOf(15), s.popup(CLOCK_WIDGET).widgets)
        assertEquals(0, s.popup(HOME).rotateSeconds)
        assertEquals(4, s.popup(HOME).widgets.size)
        assertTrue(s.popup("mail").widgets.isEmpty())
        val safe = WidgetSpec(Builtin.Focus, height = 540, width = 50, opacity = 0, radius = 40, minutes = 1)
        s.popup(HOME).widgets.forEach { id ->
            assertTrue(id < 0)
            assertEquals(safe, s.widget(HOME, id))
        }
    }

    @Test fun headerTracksTheActivePageIncludingTabletPairsAndIndependentMediaPlacement() {
        val setup = Setup().addBuiltin(HOME, WidgetSpec(Builtin.Month))
            .addBuiltin(HOME, WidgetSpec(Builtin.Agenda))
            .addBuiltin(HOME, WidgetSpec(Builtin.Focus))
            .addBuiltin(BELOW_WIDGETS, WidgetSpec(Builtin.Music))
        assertEquals(setOf(Builtin.Month, Builtin.Music), setup.headerCards(false) { -1 })
        assertEquals(setOf(Builtin.Agenda, Builtin.Music), setup.headerCards(false) { -2 })
        assertEquals(setOf(Builtin.Month, Builtin.Agenda, Builtin.Music), setup.headerCards(true) { -2 })
        assertEquals(setOf(Builtin.Focus, Builtin.Music), setup.headerCards(true) { -3 })
        val list = setup.withPopup(HOME) { it.copy(layout = WidgetLayout.Column) }
        assertEquals(4, list.headerCards(false) { 0 }.size)
        assertTrue(list.copy(behavior = Behavior(avoidRepeats = false)).headerCards(false) { 0 }.isEmpty())
    }

    @Test fun focusSessionsSurvivePausesRestartsAndExpiry() {
        val start = 1_800_000_000_000L
        val base = WidgetSpec(Builtin.Focus, minutes = 2)
        val running = base.toggleTimer(start)
        assertEquals(89_000L, running.remaining(start + 31_000))
        val paused = running.toggleTimer(start + 31_000)
        assertEquals(0L, paused.endMillis)
        val read = Archives.json.decodeFromString<WidgetSpec>(Archives.json.encodeToString(paused))
        assertEquals(89_000L, read.remaining(start + 1_000_000))
        val resumed = read.toggleTimer(start + 1_000_000)
        assertEquals(0L, resumed.remaining(start + 1_090_000))
        assertEquals(120_000L, resumed.toggleTimer(start + 1_200_000).remaining(start + 1_200_000))
        assertEquals(base, resumed.resetTimer())
    }

    @Test fun countdownUsesCalendarDaysAcrossLeapYearsAndTimeZones() {
        val card = WidgetSpec(Builtin.Countdown, date = LocalDate.of(2028, 3, 1).toEpochDay())
        assertEquals(2L, card.daysFrom(LocalDate.of(2028, 2, 28)))
        assertEquals(-1L, card.daysFrom(LocalDate.of(2028, 3, 2)))
        assertEquals(0L, card.daysFrom(LocalDate.of(2028, 3, 1)))
        assertEquals(ZoneId.systemDefault(), card.copy(zone = "invalid").zoneId())
        assertEquals(ZoneId.of("Asia/Kathmandu"), card.copy(zone = "Asia/Kathmandu").zoneId())
    }

    @Test fun providerBoundsDoNotClipControlsOrAllowHugeAllocations() {
        assertEquals(330, providerDimension(165, 330, 0, 2f))
        assertEquals(500, providerDimension(720, 230, 500, 2f))
        assertEquals(720, providerDimension(720, 230, 100, 2f))
        assertEquals(1600, providerDimension(400, Int.MAX_VALUE, Int.MAX_VALUE, 2f))
    }
}
