<img src="assets/icon.svg" width="88" height="88" alt="Nathalaunch sparrow">

# Nathalaunch

**[Download the Android APK](https://github.com/Ludwiguwo/nathalaunch/releases/download/v0.4.0-preview/Nathalaunch-0.4.0-preview.apk)** &nbsp; [Release notes and checksums](https://github.com/Ludwiguwo/nathalaunch/releases/tag/v0.4.0-preview) &nbsp; [Widgets](docs/WIDGETS.md) &nbsp; [All ten themes](docs/THEMES.md)

A free, open-source Android Home app for one-handed use. Put favorites within thumb reach, slide along either edge to find an app, and swipe a row to see its shortcuts, notifications, and widgets.

Built in Kotlin and Jetpack Compose for Android 9 and newer. No account, ads, analytics, purchase screens, or Google Play services are required. The core launcher works offline.

<p>
  <img src="docs/screenshots/sparrow.png" alt="Favorites and the next event beside a sparrow perched on a branch" width="30%">
  <img src="docs/screenshots/alphabet-drag.png" alt="The selected M stays to the left of the thumb during an inward swipe" width="30%">
  <img src="docs/screenshots/themes.png" alt="Gallery with previews of Still water, Sparrow, Afterglow and Sandstone" width="30%">
</p>

Nathalaunch is an independent implementation inspired by Niagara Launcher. See the [feature comparison and limits](docs/FEATURES.md) for what works, where the behavior differs, and what depends on Android or other apps.

## Try it

1. Install the [0.4.0 preview APK](https://github.com/Ludwiguwo/nathalaunch/releases/download/v0.4.0-preview/Nathalaunch-0.4.0-preview.apk) on an Android 9+ phone or tablet. Open **Nathalaunch** from the app list.
2. Select your favorites in the order you want them. Drag their handles to reorder, then tap **Done**. You can also skip this step.
3. Choose **Try it first** to explore. Choose **Choose Home** to use it as your default launcher. Android controls the final selection.
4. To change back, go to **Android Settings > Apps > Default apps > Home app** and select your previous launcher. Some devices put this under **Choose default apps**.

If you have the GitHub 0.3.0 preview, install 0.4.0 over it to keep your favorites, widgets and settings. The preview uses a local development signing key and the application ID `org.nathalaunch.launcher.preview`. It can coexist with the production package. To update a preview in place, use the same signing key. A build from another machine can have a different key. Export your layout before replacing a build or removing the app.

## Widgets

Hold empty space on Home or open **Settings > Widgets**. Tap a preset to add it, or hold the preview and drag it to the spot you want. Hold a widget on Home to move it. Pull a side, the bottom or a corner to resize it. Tap **Done** or tap outside the outline.

Tap the sliders on a selected widget to edit its content. **More options** opens detailed size, style and layout controls.

<p>
  <img src="docs/screenshots/widget-gallery.png" alt="Searchable widget gallery with built-in presets and installed apps" width="30%">
  <img src="docs/screenshots/widget-drag.png" alt="Placing a card between favorite apps on Home" width="30%">
  <img src="docs/screenshots/widget-resize.png" alt="A selected widget with resize handles and a Done button" width="30%">
</p>

Mix [twelve built-in widgets](docs/WIDGETS.md) with Android widgets from your apps. Place a card above the clock, in its place, below the date, between favorites or at the bottom of the list. Drop a card on another to make a swipeable stack. Each spot or app pop-up holds up to four widgets.

## Themes

Swipe up on the round button, open **Themes**, and tap a preview. Each of the [ten built-in themes](docs/THEMES.md) combines a wallpaper, clock style, font, accent color and icons. Your favorites and widgets stay in place. All ten work offline.

To make your own, adjust **Appearance**, then open **Themes > My themes > Save current theme**. The gallery previews your favorites using the same artwork and icon renderer as Home.

## Everyday controls

| Gesture | Default action |
| --- | --- |
| Slide along either edge | Browse app groups. Pull inward and the selected letter follows beside your thumb. The star returns to favorites and the dot reaches the end of the app list. |
| Swipe up or press Home again from favorites | Search apps, shortcuts, or contacts. Type `2(4+3)^2` and tap the result to copy it. |
| Swipe down | Open local notifications, or the system shade with the optional Home gestures service. |
| Swipe an app right | Open its pop-up for shortcuts, related apps, notifications, and widgets. |
| Swipe an app left | Dismiss its clearable notifications. |
| Hold an app | Edit favorites, rename, change its icon, set up a pop-up, or open app info. |
| Tap the round button | Search. Swipe it up for launcher settings or hold it to assign either action. |
| Tap the time or date | Open alarms or the agenda. Hold the time or date for clock and widget settings. |
| Hold empty space on Home | Open the widget gallery. Tap a preset or drag its preview onto Home. |
| Hold a widget | Drag to move it or pull a handle to resize it. Tap the sliders for widget settings. |
| Double-tap an edge | Lock the screen after enabling the gesture and its Android accessibility service. |

**Keyboard** - Type letters to search, use 1-9 to launch by position, Tab for all apps, Esc to go back, Ctrl+S for settings, and Ctrl+A for the agenda. The command key also works when Android passes it through.

**Settings** - The end of the app list always offers **Nathalaunch settings**, even with the button and alphabet hidden. To make a folder, open **Favorites > New folder**. To back up, use **Backup and restore > Save backup**.

## Build from source

Use JDK 17, Android SDK Platform 36 and Build Tools 36.0.0. Open the project in Android Studio or set `ANDROID_HOME` to the SDK directory and point `JAVA_HOME` at JDK 17. A local `local.properties` containing `sdk.dir=/absolute/path/to/Android/Sdk` also works. The first build downloads the Gradle wrapper and dependencies.

```sh
./gradlew assemblePreview
adb install -r app/build/outputs/apk/preview/app-preview.apk
adb shell am start -n org.nathalaunch.launcher.preview/org.nathalaunch.launcher.MainActivity
```

With multiple devices attached, set `ANDROID_SERIAL` to the intended device before using ADB. On Windows use `gradlew.bat`.

| Task | Result |
| --- | --- |
| `./gradlew assemblePreview` | Optimized, locally signed APK in `app/build/outputs/apk/preview/` |
| `./gradlew assembleDebug` | Debuggable APK in `app/build/outputs/apk/debug/` |
| `./gradlew assembleRelease` | Optimized, unsigned release APK in `app/build/outputs/apk/release/` |
| `./gradlew check` | Local tests and Android lint |
| `./gradlew connectedDebugAndroidTest` | Interaction tests on connected development devices |

Run device tests on a disposable emulator. They temporarily change the debug launcher's preferences and open activities. See [testing notes](docs/TESTING.md) for a single-device command and the manual checks.

## Privacy and optional features

The launcher starts without requesting runtime permissions. Features that read personal data are optional. [Privacy and permissions](docs/PRIVACY.md) covers the data used on the device, network requests, and what a backup contains.

## License

Nathalaunch is free software under the [GNU General Public License, version 3 or any later version](LICENSE). You can inspect, modify, and redistribute it under those terms. The [third-party notices](licenses/NOTICES.txt) and [Apache License 2.0](licenses/Apache-2.0.txt) are also available offline in **Help and privacy**. See the [sparrow design notes](assets/README.md) for the original study and Android vector artwork.

Created in [T3 Code](https://t3.codes).
