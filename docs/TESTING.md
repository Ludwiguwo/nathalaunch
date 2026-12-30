# Testing Nathalaunch

## Automated checks

Use a disposable emulator with an unlocked personal profile, a keyboard, and at least one launchable app. The UI suite temporarily switches the debug app's setup to a small test list, then restores it after each test. A terminated test process can interrupt that restoration.

```sh
./gradlew check assembleDebug assembleDebugAndroidTest assemblePreview assembleRelease
```

With only the intended test emulators connected, run `./gradlew connectedDebugAndroidTest`. To pick one device explicitly, set `ANDROID_SERIAL` to an entry from `adb devices`, then run these commands from the project root.

```sh
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w org.nathalaunch.launcher.test/androidx.test.runner.AndroidJUnitRunner
```

Check the instrumentation summary for `OK (15 tests)`. The process exit code alone is insufficient. Debug and release share a package name. Avoid installing the debug APK on a device with a production setup.

Verify the optimized preview before installing it.

```sh
apk=app/build/outputs/apk/preview/app-preview.apk
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose "$apk"
"$ANDROID_HOME/build-tools/36.0.0/zipalign" -c -P 16 4 "$apk"
adb install -r "$apk"
adb shell am start -n org.nathalaunch.launcher.preview/org.nathalaunch.launcher.MainActivity
adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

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

Manual checks used development builds and synthetic data. The test apps, virtual devices and their private data are outside the source distribution. The screenshots are emulator captures.

## Coverage still needed

Physical phones, OEM-specific gesture navigation, managed enterprise policies, Bluetooth routing, provider-specific widget configuration, real KLWP or KWGT presets, and every web suggestion endpoint have not been comprehensively tested. A long-running notification batch and all third-party notification formats have not been verified. A side-by-side comparison against a specific Niagara version remains necessary to assess exact interaction parity.
