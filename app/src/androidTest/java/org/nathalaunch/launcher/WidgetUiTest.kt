package org.nathalaunch.launcher

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private lateinit var original: Setup
    private lateinit var clean: Setup
    private lateinit var selected: Map<String, Int>

    @Before fun arrange() {
        ui.waitUntil(15_000) { ui.activity.vm.loaded }
        ui.runOnIdle {
            val vm = ui.activity.vm
            original = vm.setup
            selected = homeWidgetAreas.associateWith(ui.activity.widgets::selected)
            val app = vm.catalog.apps.first { it.activity != null && !it.privateSpace }
            vm.wantsRole = false
            vm.home()
            clean = Setup(ready = true, favorites = listOf(app.id),
                behavior = Behavior(suggested = false, twoWidgets = false),
                look = Look(topSpace = 1, clock = ClockStyle.Hidden, showDate = false))
            vm.update { clean }
        }
    }

    @After fun reset() {
        ui.runOnIdle {
            if (::original.isInitialized) {
                val vm = ui.activity.vm
                vm.home()
                vm.wantsRole = false
                vm.update { original }
                selected.forEach { (owner, id) -> ui.activity.widgets.select(owner, id) }
            }
        }
    }

    private fun place(vararg cards: WidgetSpec) {
        ui.runOnIdle { ui.activity.vm.update { cards.fold(clean) { s, card -> s.addBuiltin(HOME, card) } } }
    }

    private fun current(): WidgetSpec = ui.runOnIdle {
        val setup = ui.activity.vm.setup
        setup.widget(HOME, setup.popup(HOME).widgets.first())
    }

    private fun onHome() = ui.runOnIdle { ui.activity.vm.home() }

    @Test fun galleryAddsChecklistAndEditsPersistAcrossRecreation() {
        ui.runOnIdle { ui.activity.vm.open(Page.Settings) }
        ui.onNodeWithText("Widgets").performScrollTo().performClick()
        ui.onNodeWithText("Below date").performScrollTo().performClick()
        ui.onNodeWithText("Built-in").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("check")
        ui.onNodeWithText("Checklist").performClick()
        ui.onNodeWithText("Add task").performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).performTextInput("Pick up camera")
        ui.onNodeWithText("Save").performClick()
        onHome()
        ui.onNodeWithText("Pick up camera").performClick()
        assertTrue(current().tasks.single().done)
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("Pick up camera").assertIsDisplayed()
        ui.onNodeWithContentDescription("Edit task 1").performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("Take photos")
        ui.onNodeWithText("Save").performClick()
        val saved = ui.runOnIdle {
            val prefs = ui.activity.getSharedPreferences("launcher", Context.MODE_PRIVATE)
            Archives.json.decodeFromString<Setup>(checkNotNull(prefs.getString("setup", null)))
        }
        assertEquals(WidgetTask("Take photos", true), saved.widgetSpecs.values.single().tasks.single())
    }

    @Test fun holdOnClickableContentResizesByTapAndDragAndAppliesStyle() {
        place(WidgetSpec(Builtin.Note, note = "Hold this"))
        ui.onNodeWithText("Hold this").performTouchInput { longClick() }
        ui.onNodeWithText("Size").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Width").performScrollTo().performTouchInput { click(Offset(width * .6f, centerY)) }
        assertTrue("Slider tap was lost", current().width in 76..84)
        ui.onNodeWithContentDescription("Drag to resize widget").performScrollTo().performTouchInput {
            swipe(center, center + Offset(0f, 84f), 400)
        }
        assertTrue("Resize was lost", current().height > Builtin.Note.height)
        ui.onNodeWithText("Style").performScrollTo().performClick()
        ui.onNodeWithText("Tint").performScrollTo().performClick()
        assertEquals(WidgetSurface.Tint, current().surface)
        ui.onNodeWithContentDescription("Blue").performScrollTo().performClick()
        assertEquals(0xff84c6ff.toInt(), current().color)
        ui.onNodeWithText("Done").performClick()
        ui.onNodeWithText("Hold this").performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("New note")
        ui.onNodeWithText("Save").performClick()
        ui.onNodeWithText("New note").assertIsDisplayed()
    }

    @Test fun moveWithoutDroppingDataAndRestorePreviousClockSlot() {
        place(WidgetSpec(Builtin.Note, title = "A label", note = "Move this"))
        ui.onNodeWithText("Move this").performTouchInput { longClick() }
        ui.onNodeWithContentDescription("Move widget").performClick()
        ui.onNodeWithText("In place of clock").performScrollTo().performClick()
        ui.runOnIdle {
            val setup = ui.activity.vm.setup
            assertTrue(setup.popup(HOME).widgets.isEmpty())
            assertEquals("Move this", setup.widget(CLOCK_WIDGET, setup.popup(CLOCK_WIDGET).widgets.single()).note)
        }
        ui.onNodeWithText("Layout").performScrollTo().performClick()
        ui.onNodeWithText("Restore launcher clock").performScrollTo().performClick()
        assertEquals("A label", current().title)
        ui.onNodeWithContentDescription("Remove widget").performClick()
        ui.onNodeWithText("Remove").performClick()
        ui.runOnIdle {
            assertTrue(ui.activity.vm.setup.widgetSpecs.isEmpty())
            assertTrue(ui.activity.vm.setup.popup(HOME).widgets.isEmpty())
        }
    }

    @Test fun pageButtonsSwipesAndGridUseTheSameTwoInstances() {
        ui.runOnIdle { ui.activity.widgets.select(HOME, -1) }
        place(WidgetSpec(Builtin.Note, note = "First"), WidgetSpec(Builtin.Note, note = "Second", height = 201))
        ui.onNodeWithText("First").assertIsDisplayed()
        ui.onNodeWithContentDescription("Widget page 2 of 2").performClick()
        ui.onNodeWithText("Second").assertIsDisplayed()
        ui.onNodeWithText("Second").performTouchInput {
            swipe(center, center + Offset(430f, 0f), 240)
        }
        ui.onNodeWithText("First").assertIsDisplayed()
        ui.runOnIdle { ui.activity.vm.editPopup(HOME) { it.copy(layout = WidgetLayout.Grid) } }
        ui.onNodeWithText("First").assertIsDisplayed()
        ui.onNodeWithText("Second").assertIsDisplayed()
        ui.onNodeWithContentDescription("Widget page 1 of 2").assertDoesNotExist()
    }

    @Test fun cancelledReplacementRetainsPrivateContent() {
        place(WidgetSpec(Builtin.Note, note = "Do not replace"))
        ui.onNodeWithText("Do not replace").performTouchInput { longClick() }
        ui.onNodeWithContentDescription("Replace widget").performClick()
        ui.onNodeWithText("Today").performClick()
        ui.onNodeWithText("Cancel").performClick()
        assertEquals("Do not replace", current().note)
        ui.onNodeWithText("Today").performClick()
        ui.onNodeWithText("Replace").performClick()
        assertEquals(Builtin.Today, current().kind)
        assertTrue(current().note.isEmpty())
    }

    @Test fun focusTimerPausesResumesAndResets() {
        place(WidgetSpec(Builtin.Focus, minutes = 2))
        ui.onNodeWithContentDescription("Start timer").performClick()
        assertTrue(current().endMillis > System.currentTimeMillis())
        ui.onNodeWithContentDescription("Pause timer").performClick()
        assertTrue(current().pausedMillis in 1..120_000L)
        ui.onNodeWithContentDescription("Resume timer").performClick()
        assertEquals(0L, current().pausedMillis)
        ui.onNodeWithContentDescription("Reset timer").performClick()
        ui.onNodeWithText("02:00").assertIsDisplayed()
        assertEquals(0L, current().endMillis)
    }

    @Test fun calendarNavigationAndClockZones() {
        place(WidgetSpec(Builtin.Month))
        val format = DateTimeFormatter.ofPattern("MMMM yyyy")
        val month = YearMonth.from(LocalDate.now())
        ui.onNodeWithContentDescription("Next month").performClick()
        ui.onNodeWithText(month.plusMonths(1).format(format)).performClick()
        ui.onNodeWithText(month.format(format)).assertIsDisplayed()
        place(WidgetSpec(Builtin.Clock))
        ui.runOnIdle { ui.activity.vm.editArea(HOME, -1) }
        ui.onNodeWithText("Time zone").performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).performTextInput("kathmandu")
        ui.onNodeWithText("Asia/Kathmandu").performClick()
        ui.onNodeWithText("Analog clock").performScrollTo().performClick()
        ui.onNodeWithText("Show seconds").performScrollTo().performClick()
        assertEquals("Asia/Kathmandu", current().zone)
        assertTrue(current().analog && current().seconds)
    }

    @Test fun shelfPickerPersistsChosenPublicAppsOnly() {
        place(WidgetSpec(Builtin.Launchpad))
        val app = ui.runOnIdle {
            ui.activity.vm.catalog.apps.first { it.activity != null && !it.privateSpace }
        }
        ui.onNodeWithText("Choose apps").performClick()
        ui.onNode(hasSetTextAction()).performTextInput(app.title)
        ui.onAllNodes(hasText(app.title) and hasAnyAncestor(isDialog()) and hasClickAction() and !hasSetTextAction())
            .onFirst().performClick()
        ui.onNodeWithText("1 of 16 selected").assertIsDisplayed()
        ui.onNodeWithText("Save").performClick()
        val chosen = current().apps.single()
        ui.runOnIdle {
            val catalog = ui.activity.vm.catalog
            assertTrue(catalog.apps.none { it.privateSpace && it.id == chosen })
            assertTrue(catalog.apps.any { it.id == chosen && it.title == app.title })
        }
        ui.onNodeWithContentDescription("Choose apps").performClick()
        ui.onNodeWithText("1 of 16 selected").assertIsDisplayed()
        ui.onNodeWithText("Cancel").performClick()
        assertEquals(listOf(chosen), current().apps)
    }

    @Test fun dateSelectionAndCompactCardLayouts() {
        place(WidgetSpec(Builtin.Countdown))
        ui.onNodeWithText("Pick a date").performClick()
        ui.onNodeWithText("Save").performClick()
        assertEquals(LocalDate.now().toEpochDay(), current().date)
        ui.onNodeWithText("Today").assertIsDisplayed()
        for (pair in Builtin.entries.chunked(2)) {
            ui.runOnIdle {
                ui.activity.vm.update {
                    pair.fold(clean) { s, kind ->
                        s.addBuiltin(HOME, WidgetSpec(kind, height = kind.minimum, width = 50, surface = WidgetSurface.Light,
                            analog = true, note = "Small", tasks = listOf(WidgetTask("One"))))
                    }.withPopup(HOME) { it.copy(layout = WidgetLayout.Grid) }
                }
            }
            ui.waitForIdle()
            ui.onNodeWithContentDescription("App index").assertIsDisplayed()
        }
    }

    @Test fun appPopupSupportsEditingTasksAndMovingTheInstanceHome() {
        val app = ui.runOnIdle {
            val vm = ui.activity.vm
            val key = vm.setup.favorites.first()
            vm.update { it.addBuiltin(key, WidgetSpec(Builtin.Checklist, tasks = listOf(WidgetTask("Folder task")))) }
            vm.open(Page.Popup, key)
            key
        }
        ui.onNodeWithText("Folder task").performScrollTo().performClick()
        ui.onNodeWithText("Folder task").performTouchInput { longClick() }
        ui.onNodeWithContentDescription("Move widget").performClick()
        ui.onNodeWithText("Below date").performScrollTo().performClick()
        assertEquals(WidgetTask("Folder task", true), current().tasks.single())
        ui.runOnIdle { assertTrue(ui.activity.vm.setup.popup(app).widgets.isEmpty()) }
        onHome()
        ui.onNodeWithText("Folder task").assertIsDisplayed()
    }
}
