<img src="assets/icon.svg" width="88" height="88" alt="Nathalaunch sparrow">

# Nathalaunch

**[Download the Android APK](https://github.com/Ludwiguwo/nathalaunch/releases/download/v0.3.0-preview/Nathalaunch-0.3.0-preview.apk)** &nbsp; [Release notes and checksums](https://github.com/Ludwiguwo/nathalaunch/releases/tag/v0.3.0-preview) &nbsp; [Widgets](docs/WIDGETS.md) &nbsp; [All ten themes](docs/THEMES.md)

A free, open-source Android Home app for one-handed use. Put favorites within thumb reach, slide along either edge to find an app, and swipe a row to see its shortcuts, notifications, and widgets.

Built in Kotlin and Jetpack Compose for Android 9 and newer. No account, ads, analytics, purchase screens, or Google Play services are required. The core launcher works offline.

<p>
  <img src="docs/screenshots/sparrow.png" alt="Favorites and the next event beside a sparrow perched on a branch" width="30%">
  <img src="docs/screenshots/alphabet.png" alt="Sliding along the alphabet to reach Gallery" width="30%">
  <img src="docs/screenshots/themes.png" alt="Gallery with previews of Still water, Sparrow, Afterglow and Sandstone" width="30%">
</p>

Nathalaunch is an independent implementation inspired by Niagara Launcher. See the [feature comparison and limits](docs/FEATURES.md) for what works, where the behavior differs, and what depends on Android or other apps.

## Try it

1. Install the [0.3.0 preview APK](https://github.com/Ludwiguwo/nathalaunch/releases/download/v0.3.0-preview/Nathalaunch-0.3.0-preview.apk) on an Android 9+ phone or tablet. Open **Nathalaunch** from the app list.
2. Select your favorites in the order you want them. Drag their handles to reorder, then tap **Done**. You can also skip this step.
3. Choose **Try it first** to explore. Choose **Choose Home** to use it as your default launcher. Android controls the final selection.
4. To change back, go to **Android Settings > Apps > Default apps > Home app** and select your previous launcher. Some devices put this under **Choose default apps**.

The preview uses a local development signing key and the application ID `org.nathalaunch.launcher.preview`. It can coexist with the production package. To update a preview in place, use the same signing key. A build from another machine can have a different key. Export your layout before replacing a build or removing the app.

## Widgets

Swipe up on the round button, then open **Widgets > Below date**. Choose **Checklist**, tap **Done**, and add a task right on Home. Hold the card to resize it, change its colors or move it into an app's pop-up. Use the **+** in the editor to add a second widget and swipe between them.

<p>
  <img src="docs/screenshots/widget-picker.png" alt="Widget gallery with search and previews for built-in cards and installed apps" width="30%">
  <img src="docs/screenshots/widget-editor.png" alt="Styling the agenda with a gold background and a live preview" width="30%">
  <img src="docs/screenshots/widget-forecast.png" alt="Hourly forecast in a four-page stack above favorites" width="30%">
</p>

Mix [twelve built-in widgets](docs/WIDGETS.md) with Android widgets from your apps. Each of the four Home areas and each app or folder pop-up fits up to four widgets. Choose a swipeable stack, a list, a grid or a layout that pairs widgets on wide screens.

## Themes

Swipe up on the round button, open **Themes**, and tap a preview. Each of the [ten built-in themes](docs/THEMES.md) combines a wallpaper, clock style, font, accent color and icons. Your favorites and widgets stay in place. All ten work offline.

To make your own, adjust **Appearance**, then open **Themes > My themes > Save current theme**. The gallery previews your favorites using the same artwork and icon renderer as Home.

## Everyday controls

| Gesture | Default action |
| --- | --- |
| Slide along either edge | Browse app groups. The star returns to favorites and the dot reaches the end of the app list. |
| Swipe up or press Home again from favorites | Search apps, shortcuts, or contacts. Type `2(4+3)^2` and tap the result to copy it. |
| Swipe down | Open local notifications, or the system shade with the optional Home gestures service. |
| Swipe an app right | Open its pop-up for shortcuts, related apps, notifications, and widgets. |
| Swipe an app left | Dismiss its clearable notifications. |
| Hold an app | Edit favorites, rename, change its icon, set up a pop-up, or open app info. |
| Tap the round button | Search. Swipe it up for launcher settings or hold it to assign either action. |
| Tap the time or date | Open alarms or the agenda. Hold the time or date for clock and widget settings. |
| Hold a widget | Edit its content, size, style or layout. Swipe sideways or tap a dot to switch pages. |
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
