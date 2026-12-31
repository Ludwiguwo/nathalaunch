# Testing Nathalaunch

## Automated checks

Use a disposable emulator with an unlocked personal profile, a keyboard, and at least one launchable app. Keep a different launcher as the default Home app during instrumentation. Android 9 can reopen the debug activity while the test runner is trying to close it. The UI suite temporarily switches the debug app's setup to a small test list, then restores it after each test. A terminated test process can interrupt that restoration.

```sh
./gradlew check assembleDebug assembleDebugAndroidTest assemblePreview assembleRelease
```

With only the intended test emulators connected, run `./gradlew connectedDebugAndroidTest`. To pick one device explicitly, set `ANDROID_SERIAL` to an entry from `adb devices`, then run these commands from the project root.

```sh
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w org.nathalaunch.launcher.test/androidx.test.runner.AndroidJUnitRunner
```

Check the instrumentation summary for `OK (33 tests)`. The process exit code alone is insufficient. Debug and release share a package name. Avoid installing the debug APK on a device with a production setup.

Verify the optimized preview before installing it.

```sh
apk=app/build/outputs/apk/preview/app-preview.apk
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose "$apk"
"$ANDROID_HOME/build-tools/36.0.0/zipalign" -c -P 16 4 "$apk"
adb install -r "$apk"
adb shell am start -n org.nathalaunch.launcher.preview/org.nathalaunch.launcher.MainActivity
adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

## Preview 0.4.0 Home gesture checks

All 32 local tests passed. They cover thumb clearance at both edges, resize limits, fixed opposite edges, widget IDs, rejected drops, and backups that retain placement without including private widget contents.

All 33 device tests passed on each AOSP emulator running Android 9 (API 28), Android 15 (API 35) and Android 16 (API 36). They include the following checks.

- Pull the index inward from each edge, including with the index hidden. Sample the rendered highlight around the glyph and confirm that a horizontal move preserves the selected letter.
- Hold empty space, drag a preset out of the gallery and resize it from the corner. Recreate the activity and check its saved dimensions.
- Drag a note between favorite rows, reorder a list, swap neighboring cards in a grid, and drop a widget onto another to create a stack. Check that the original contents and tap actions still work.
- Cancel with Back while holding a gallery preview. Cancel a resize after the live preview changes. Confirm neither gesture writes a new placement or size.

For a manual Android 15 upgrade check, start with the published 0.3.0 preview, two favorite apps, an Android Clock widget and a Tokyo clock. Install the new preview with the same signing key using the commands above. Check both pages and move the Android widget between the favorites. The two favorites, time zone and Android widget ID survived the upgrade and move. Tapping the widget opened Clock.

For the Android 15 provider check, hold **Widget test counter** in the gallery and drag it between favorites. Complete Android's binding and setup prompts. Tap the button once, then hold it, resize both axes and drag it across the scrolling list. The reported size changed from 298 x 120 dp to 223 x 183 dp. The counters stayed at one setup and one tap until the next intentional tap.

## Preview 0.3.0 results

- All 28 local tests passed. The widget cases cover migration from 0.2.0, independent copies, moves and replacements, size bounds, timers, calendar dates and backup filtering.
- All 25 instrumented tests passed on each AOSP emulator running Android 9 (API 28), Android 15 (API 35) and Android 16 (API 36). The new interactions include changing a note and a checklist, dragging to resize, changing colors, switching pages, moving a pop-up widget to Home, canceling a replacement, choosing apps and dates, and navigating months and time zones.
- Debug, optimized preview and unsigned release builds succeeded. Lint reported zero errors and five dependency update suggestions.
- Installing the optimized 0.3.0 preview over 0.2.0 kept favorites on all three emulators. The Android 15 phone retained the same Android Clock widget ID. The old clock still worked after adding a Tokyo clock and switching pages. The Android 9 gallery showed two columns at 320 dp. A tablet displayed two different Home widgets side by side.

## Preview 0.3.0 widget checks

The instrumentation APK includes two test providers. Install both debug APKs as above, open **Widgets** in the debug launcher and switch to **Apps** in the gallery. In 0.3.0, choose an empty Home area first. These providers belong to the separate test package and are absent from the preview.

| Scenario | Steps and observed behavior |
| --- | --- |
| Setup and reconfiguration | Choose **Widget test counter**. Cancel setup and verify that the pending ID disappears from `adb shell dumpsys appwidget`. Add it again and save. Tap the button once, then hold the button. The editor opened without another tap. Canceling **Configure widget** kept the original counter. Saving again incremented its setup count. |
| Responsive sizing | Change width and height in **Size**. On Android 15 the counter reported 298 x 120 dp, then 251 x 197 dp. Android 9 reported 216 x 120 dp, then 216 x 232 dp. Moving the counter to a folder retained the live Android binding. |
| Scrolling and setup later | On Android 15 add **Scrolling test list**. It appeared without an initial setup prompt. Scroll the list vertically from items 1-4 to 4-7, swipe sideways to another card and return. The launcher stayed on Home. **Configure widget** opened setup on demand. |
| Missing provider | On Android 9 an update of the test package without the counter provider left a replacement button. Choosing **Today** filled the same slot. |
| Automatic rotation | On Android 15 set a stack to 15 seconds. The active page advanced on Home and stayed put while settings were open. |
| Calendar and forecast | Synthetic events appeared in Agenda and as month markers in Calendar. Selecting Vienna produced an hourly forecast. Tapping the strip changed it to days. |
| Playback | A silent test media session supplied the track and received play and pause callbacks. Placing **Now playing** below favorites removed the duplicate launcher player with **Avoid duplicate details** enabled. |
| Focus timer | With notifications allowed, start a one-minute session and leave Home for Android Settings. Android 15 delivered a single completion notification while the launcher process was alive. The backup alarm is inexact and can run late. |

The Android 15 AOSP Calendar app's own widget failed with populated events in both Launcher3 and Nathalaunch. Logcat reported a `ClassCastException` in the provider's `CalendarAppWidgetService$CalendarFactory.getItemId`. Nathalaunch's built-in Agenda and Calendar displayed the same data. The [widget guide](WIDGETS.md) covers the controls and limitations.

## Preview 0.2.0 results

- The local suite passed all 17 tests, covering calculations, locale grouping, ranking, audio suggestions, wave geometry, reminders, icon colors, widget ownership, theme files and backup boundaries.
- All 15 device tests passed on each AOSP emulator running Android 9 (API 28), Android 15 (API 35), and Android 16 (API 36). They exercise onboarding, persistence, both edges, app actions, calculator search, hidden apps, keyboard controls, quick actions, repeated Home, private-profile exclusion, folders and recreation.
- The tests apply all ten themes from the gallery and exercise saving, renaming, reapplying and deleting a custom theme. They verify that private media survives replacement of the current imports. The artwork tests check the adaptive icon safe circle and sample text contrast on each background in portrait and landscape.
- Lint reported zero errors and five newer-version suggestions. The debug, optimized preview, and unsigned release variants built successfully.
- The preview APK was built from a fresh extraction of the source ZIP. It passed v2 signature verification and 16 KiB alignment validation. An update from the 0.1.0 preview kept the previous favorites on all three emulators.

## Manual checks

| Scenario | How to check it | Evidence from development |
| --- | --- | --- |
| Theme gallery | Open Themes, apply every built-in preset and compare it with its preview. | Captured all ten Home screens using the same favorites. See the [gallery](THEMES.md). |
| App launches and shortcuts | Choose Home, launch a favorite, return, then open a static shortcut and accept a pin request from another app. | Regular launches, a test note shortcut, and a pinned sketch shortcut opened. Returning Home did not trigger a spurious search. |
| Notifications and media | Use a compatible test app with a reply action, then a media session. Swipe right, reply, and toggle playback. | The test receiver got the inline reply. Play and pause callbacks fired in a silent session. |
| Gestures | With the optional service enabled on an emulator, swipe down and double-tap the index. | Android opened its system shade, then the emulator went to sleep on double-tap. |
| Widgets | Add two Android Clock widgets. Reorder, swipe, move one to the clock position, long press to edit, tap to open, then move it back. | Both views rendered and the digital clock advanced. A missing pop-up widget after an emulator restart was replaced through Android's binding dialog in the same slot. |
| Calendar, contacts and weather | Use synthetic local entries. Filter out their calendar, turn it back on, search contacts, then select Vienna in Weather. | The event left and returned to Home. A test contact matched. Open-Meteo supplied current, hourly and daily data. The agenda URL worked. |
| Private Space | On Android 16, put an app only in a test private profile. Lock, unlock, hide the entry and find it again through search. | The private app appeared only in its unlocked section. General search excluded it. Searching for `private space` recovered the controls. |
| Break reminders | Give usage and notification access to a test installation. Start a five-minute timer for Calculator, briefly visit Home, then reopen it. | Android 9 delivered a reminder for five minutes of use. Tapping the notification brought Home back. |
| Icons and backups | Use an appfilter test pack, change to app-colored dots, export a setup, switch themes, remove a favorite and restore. | Direct and fallback icons displayed. The document-picker round trip restored the original theme, folder and ten favorites. The JSON excluded location and widget IDs. |

Manual checks used development builds and synthetic data. The source includes the two widget providers in the test APK. Other fixture apps, virtual devices and their private data are outside the distribution. The screenshots are emulator captures.

## Coverage still needed

Physical phones, OEM-specific gesture navigation, managed enterprise policies, Bluetooth routing, provider-specific widget configuration, real KLWP or KWGT presets, and every web suggestion endpoint have not been comprehensively tested. A long-running notification batch and all third-party notification formats have not been verified. A side-by-side comparison against a specific Niagara version remains necessary to assess exact interaction parity.
