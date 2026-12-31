package org.nathalaunch.launcher

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private lateinit var original: Setup
    private lateinit var app: Entry

    @Before fun arrange() {
        ui.waitUntil(15_000) { ui.activity.vm.loaded }
        ui.runOnIdle {
            val vm = ui.activity.vm
            original = vm.setup
            app = vm.catalog.apps.first { it.activity != null && !it.privateSpace }
            vm.home()
            vm.wantsRole = false
            vm.update { Setup(ready = true, favorites = listOf(app.id), behavior = Behavior(suggested = false)) }
        }
        ui.waitForIdle()
    }

    @After fun reset() {
        ui.runOnIdle {
            if (::original.isInitialized) {
                val vm = ui.activity.vm
                vm.home()
                vm.wantsRole = false
                vm.update { original }
            }
        }
    }

    @Test fun firstRunFilterSelectAndPersist() {
        ui.runOnIdle { ui.activity.vm.update { Setup() } }
        ui.onNodeWithText("Your favorites").assertIsDisplayed()
        ui.onNodeWithContentDescription("Filter apps").performClick()
        ui.onNode(hasSetTextAction()).performTextInput(app.title)
        ui.onNode(hasText(app.title) and hasClickAction() and !hasSetTextAction()).performScrollTo().performClick()
        ui.onNodeWithText("Done").performClick()
        ui.runOnIdle {
            val prefs = ui.activity.getSharedPreferences("launcher", Context.MODE_PRIVATE)
            val actual = Archives.json.decodeFromString<Setup>(checkNotNull(prefs.getString("setup", null)))
            assertTrue(actual.ready)
            assertEquals(listOf(app.id), actual.favorites)
            ui.activity.vm.wantsRole = false
        }
        ui.onNodeWithText(app.title).assertIsDisplayed()
    }

    @Test fun bothEdgesNavigateAndStarRestoresHome() {
        ui.onNodeWithContentDescription("App index").performTouchInput { click(center) }
        ui.runOnIdle { assertTrue(ui.activity.vm.allApps) }
        ui.onNodeWithContentDescription("App index").performTouchInput { click(Offset(centerX, 2f)) }
        ui.runOnIdle { assertFalse(ui.activity.vm.allApps) }
        ui.onRoot().performTouchInput { swipe(Offset(10f, centerY - 50f), Offset(10f, centerY + 75f), 350) }
        ui.runOnIdle { assertTrue(ui.activity.vm.allApps) }
        ui.onNodeWithContentDescription("App index").performTouchInput { click(Offset(centerX, height - 4f)) }
        ui.onNodeWithText("Nathalaunch settings").performScrollTo().assertIsDisplayed()
    }

    @Test fun highlightedLetterTracksTheFingerAcrossTheScreenFromEitherEdge() {
        val root = ui.onRoot()
        val density = ui.density.density
        fun checkIndicator(x: Float, y: Float) {
            val pixels = root.captureToImage().toPixelMap()
            // Sample the ring outside the glyph. The accent is bright green for this test.
            val ring = listOf(Offset(-16f, 0f), Offset(16f, 0f), Offset(0f, -16f), Offset(0f, 16f))
            val green = ring.count {
                val color = pixels[(x + it.x * density).toInt(), (y + it.y * density).toInt()]
                color.green > .88f && color.red < .25f && color.blue < .25f
            }
            assertTrue("Expected a visible selection at ($x, $y), found $green points", green >= 3)
        }
        for (side in listOf(LetterSide.Right, LetterSide.Left, LetterSide.Invisible)) {
            ui.runOnIdle {
                ui.activity.vm.home()
                ui.activity.vm.appearance { it.copy(alphabet = side, accent = 0xff00ff00.toInt()) }
            }
            val bounds = root.fetchSemanticsNode().boundsInRoot
            val left = side == LetterSide.Left
            val y = bounds.center.y
            val x = if (left) 12f * density else bounds.width - 12f * density
            val offset = if (left) 58f * density else -58f * density
            root.performTouchInput { down(Offset(x, y)) }
            checkIndicator(x + offset, y)
            val group = ui.runOnIdle { ui.activity.vm.focusedLetter }
            assertNotNull(group)
            root.performTouchInput { moveTo(Offset(centerX, y)) }
            checkIndicator(bounds.center.x + offset, y)
            ui.runOnIdle { assertEquals(group, ui.activity.vm.focusedLetter) }
            val next = y + 50f * density
            root.performTouchInput { moveTo(Offset(centerX, next)) }
            checkIndicator(bounds.center.x + offset, next)
            ui.runOnIdle { assertNotEquals(group, ui.activity.vm.focusedLetter) }
            root.performTouchInput { up() }
            ui.runOnIdle { assertTrue(ui.activity.vm.allApps) }
        }
    }

    @Test fun appSwipeOpensPopupAndLongPressOpensOptions() {
        ui.onNodeWithText(app.title).performTouchInput { swipeRight() }
        ui.onNodeWithContentDescription("Edit pop-up").assertIsDisplayed()
        ui.runOnIdle { ui.activity.vm.back() }
        ui.onNodeWithText(app.title).performTouchInput { longClick() }
        ui.onNodeWithText("Rename").assertIsDisplayed()
        ui.onNodeWithText("Remove from favorites").performClick()
        ui.runOnIdle { assertTrue(ui.activity.vm.setup.favorites.isEmpty()) }
    }

    @Test fun searchCalculatesAndFiltersHiddenApps() {
        ui.onRoot().performTouchInput {
            swipe(Offset(centerX, height * .74f), Offset(centerX, height * .22f), 350)
        }
        val field = ui.onNodeWithContentDescription("Search apps")
        field.performTextInput("2(4+3)^2")
        ui.onNodeWithText("= 98").assertIsDisplayed()
        val alias = "QwertyUniqueLauncherTest"
        ui.runOnIdle {
            ui.activity.vm.update {
                it.copy(hidden = setOf(app.id), names = mapOf(app.id to alias))
            }
        }
        field.performTextReplacement(alias)
        ui.onNode(hasText(alias) and !hasSetTextAction()).assertIsDisplayed()
        ui.runOnIdle { ui.activity.vm.options { it.copy(hiddenInSearch = false) } }
        ui.onNodeWithText("No matching apps").assertIsDisplayed()
    }

    @Test fun searchKeyOpensLocalSettingsAndKeepsQueryOnBack() {
        ui.onNodeWithContentDescription("Search").performClick()
        val field = ui.onNodeWithContentDescription("Search apps")
        field.performTextInput("nathalaunch settings")
        ui.onNodeWithText("No matching apps").assertDoesNotExist()
        field.performImeAction()
        ui.onNodeWithText("Appearance").performScrollTo().assertIsDisplayed()
        ui.onNodeWithContentDescription("Back").performClick()
        field.assertTextContains("nathalaunch settings")
    }

    @Test fun quickButtonRespectsDistinctTapAndSwipe() {
        ui.onNodeWithContentDescription("Search").performClick()
        ui.onNodeWithContentDescription("Search apps").assertExists()
        ui.runOnIdle { ui.activity.vm.home() }
        ui.onNodeWithContentDescription("Search").performTouchInput {
            swipe(center, Offset(centerX, centerY - height * 2f), 300)
        }
        ui.onNodeWithText("Nathalaunch settings").assertIsDisplayed()
        ui.onNodeWithText("Appearance").performScrollTo().performClick()
        ui.onNodeWithText("Wallpaper").assertIsDisplayed()
    }

    @Test fun hardwareKeysBrowseLaunchByNumberAndContinueTyping() {
        val keyboard = InstrumentationRegistry.getInstrumentation()
        fun key(code: Int) {
            // Modal sheets use an Android window. Wait for key focus to return to the activity.
            ui.waitForIdle()
            ui.waitUntil(5000) { ui.activity.hasWindowFocus() }
            keyboard.sendKeyDownUpSync(code)
            ui.waitForIdle()
        }
        key(KeyEvent.KEYCODE_TAB)
        ui.runOnIdle { assertTrue(ui.activity.vm.allApps) }
        key(KeyEvent.KEYCODE_ESCAPE)
        ui.runOnIdle {
            assertFalse(ui.activity.vm.allApps)
            val folder = ui.activity.vm.createFolder("Number key target")
            ui.activity.vm.update { it.copy(favorites = listOf(folder)) }
        }
        key(KeyEvent.KEYCODE_1)
        ui.onNodeWithContentDescription("Edit pop-up").assertIsDisplayed()
        ui.runOnIdle { ui.activity.vm.home() }
        key(KeyEvent.KEYCODE_C)
        ui.onNodeWithContentDescription("Search apps").performTextInput("am")
        ui.runOnIdle { assertEquals("cam", ui.activity.vm.query.lowercase()) }
    }

    @Test fun repeatedHomeOpensSearchButReturnFromAnotherTaskDoesNot() {
        val scenario = ui.activityRule.scenario
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        // Android pauses a foreground activity before delivering its next intent.
        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.onActivity { instrumentation.callActivityOnNewIntent(it, home) }
        scenario.moveToState(Lifecycle.State.RESUMED)
        ui.onNodeWithContentDescription("Search apps").assertExists()
        ui.runOnIdle { ui.activity.vm.home() }
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.onActivity { instrumentation.callActivityOnNewIntent(it, home) }
        scenario.moveToState(Lifecycle.State.RESUMED)
        ui.onNodeWithText(app.title).assertIsDisplayed()
        ui.onNodeWithContentDescription("Search apps").assertDoesNotExist()
    }

    @Test fun privateProfileEntriesStayOutOfPublicCollections() {
        val privateProfile = Profile(android.os.Process.myUserHandle(), false, true, false)
        val secret = Entry(Label("private-id", "Private sample"), profile = privateProfile)
        val setup = Setup(favorites = listOf(app.id, secret.id))
        val catalog = Catalog(listOf(app, secret), listOf(privateProfile))
        val dir = Directory(catalog, setup, emptyMap())
        assertEquals(listOf(app.id), dir.favorites.map { it.id })
        assertEquals(listOf(secret), dir.privateApps)
        assertNull(dir.entries[secret.id])
        val locked = secret.copy(profile = privateProfile.copy(quiet = true))
        assertTrue(Directory(catalog.copy(apps = listOf(locked)), setup, emptyMap()).privateApps.isEmpty())
        assertFalse(dir.search("Private sample", setup, emptyMap()).contains(secret))
        assertTrue(dir.sections.values.flatten().none { it.id == secret.id })
    }

    @Test fun allBuiltInThemesApplyFromTheGalleryWithoutChangingFavorites() {
        ui.runOnIdle {
            ui.activity.vm.appearance { it.copy(alphabet = LetterSide.Left, format = "24 hour") }
        }
        builtInThemes.entries.forEachIndexed { index, (name, preset) ->
            ui.runOnIdle { ui.activity.vm.open(Page.Themes) }
            ui.onNodeWithContentDescription("Theme gallery").performScrollToIndex(index)
            ui.onNodeWithContentDescription(name).performClick()
            ui.runOnIdle {
                val vm = ui.activity.vm
                assertNull(vm.current)
                assertEquals(name, preset.copy(alphabet = LetterSide.Left, format = "24 hour"), vm.look)
                assertEquals(listOf(app.id), vm.setup.favorites)
            }
        }
        ui.activityRule.scenario.recreate()
        ui.waitUntil(10_000) { ui.activity.vm.loaded }
        ui.runOnIdle { assertEquals(builtInThemes.values.last().background, ui.activity.vm.look.background) }
    }

    @Test fun customThemeCanBeSavedRenamedRestoredAndRemoved() {
        val custom = Look(background = Background.Sparrow, icons = IconStyle.Letters, fontSize = 23)
        ui.runOnIdle {
            ui.activity.vm.appearance { custom }
            ui.activity.vm.open(Page.Themes)
        }
        ui.onNodeWithText("My themes").performClick()
        ui.onNodeWithText("Save current theme").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("Birdsong")
        ui.onNodeWithText("Save").performClick()
        ui.onNodeWithContentDescription("Theme gallery").performScrollToIndex(1)
        ui.onNodeWithContentDescription("Manage Birdsong").performScrollTo().performClick()
        ui.onNodeWithText("Rename").performClick()
        ui.onNode(hasSetTextAction()).performTextReplacement("Garden")
        ui.onNodeWithText("Save").performClick()
        ui.runOnIdle {
            assertEquals(mapOf("Garden" to custom), ui.activity.vm.setup.savedThemes)
            ui.activity.vm.appearance { Look() }
        }
        ui.onNodeWithContentDescription("Garden").performClick()
        ui.runOnIdle {
            assertEquals(custom, ui.activity.vm.look)
            ui.activity.vm.open(Page.Themes)
        }
        ui.onNodeWithText("My themes").performClick()
        ui.onNodeWithContentDescription("Theme gallery").performScrollToIndex(1)
        ui.onNodeWithContentDescription("Manage Garden").performScrollTo().performClick()
        ui.onNodeWithText("Delete").performClick()
        ui.onNodeWithText("Delete").performClick()
        ui.runOnIdle {
            val vm = ui.activity.vm
            assertTrue(vm.setup.savedThemes.isEmpty())
            assertEquals(custom, vm.look)
        }
    }

    @Test fun folderOpensMembersAndReorderingSurvivesRecreation() {
        lateinit var folder: String
        ui.runOnIdle {
            val vm = ui.activity.vm
            folder = vm.createFolder("Essentials")
            vm.editPopup(folder) { it.copy(members = listOf(app.id)) }
            vm.update { it.copy(favorites = it.favorites.move(1, 0)) }
        }
        ui.activityRule.scenario.recreate()
        ui.waitUntil(10_000) { ui.activity.vm.loaded }
        ui.onNodeWithText("Essentials").performClick()
        ui.onNodeWithContentDescription("Edit pop-up").assertIsDisplayed()
        ui.onNodeWithText(app.title).assertIsDisplayed()
        ui.runOnIdle { assertEquals(folder, ui.activity.vm.setup.favorites.first()) }
    }
}
