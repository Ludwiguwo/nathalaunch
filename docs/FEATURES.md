# Feature comparison

The target is the one-handed workflow described in [Niagara's gesture guide](https://help.niagaralauncher.app/article/34-tips-and-tricks) and [feature overview](https://help.niagaralauncher.app/article/40-niagara-pro-features). Nathalaunch uses independent Kotlin code, original scenery and its own file formats. All implemented features ship in one free build.

## Finding and launching apps

| Area | Nathalaunch behavior | Limits |
| --- | --- | --- |
| Favorites | Choose any number of apps, folders and Android shortcuts. Filter by name and drag the handles to reorder. | Android decides which shortcuts a launcher can discover and pin. |
| [Alphabet](https://help.niagaralauncher.app/article/171-x) | Slide along either edge. The selected letter follows your finger inward and moves clear of your thumb at the opposite edge. Move the visible letters left, right, or off. Tap the star for Home and the dot for list actions. | Groups reflect installed apps and device locale. Android 10+ supplies transliteration. Exact sorting and animation timing can differ. |
| Suggestions | The launcher uses local launch counts and recency to rank entries within letters and suggest up to three more below favorites. You can opt out per app or disable suggestions. | The score uses launches from Nathalaunch. It has no access to another launcher's learned history. |
| Headphones | Pick extra favorites for recognized wired, USB, and Bluetooth audio outputs. | Recognition depends on Android's audio routing. |
| Search | Search titles, aliases, initials, partial matches, package names, shortcuts, folders, optional local contacts, and optional web suggestions. A local calculator accepts arithmetic, functions, comparisons, and parentheses. | Contacts open Android's contact card. There is no Sesame or other external content index. Live suggestions are available for DuckDuckGo, Google, and Bing. |
| [Keyboard](https://help.niagaralauncher.app/article/140-mouse-and-keyboard-support) | Letters start search. Digits 1-9 open items by position. Tab, Esc, Ctrl or Meta with A and S navigate. | System shortcuts can take priority. |
| Profiles | Android work apps get profile badges. Work mode and Private Space controls are at the end of the app list. Searching for `private space` opens its controls even if the entry is hidden. | Private Space requires the Home role and Android 15+. Work notifications, work calendar data, and cross-profile widgets are excluded. Android and device policy control availability and unlocking. |

## Glanceable information and gestures

| Area | Nathalaunch behavior | Limits |
| --- | --- | --- |
| Pop-ups | Swipe right on an app or tap a folder. Combine member apps, shortcuts, notifications, and up to four widgets. Folders can live on Home or in the alphabetical list. | No recursive folders. Private apps stay in their own section. |
| [Widgets](https://help.niagaralauncher.app/article/41-adding-multiple-widgets) | Mix [12 built-in cards and Android widgets](WIDGETS.md) on Home and in app or folder pop-ups. Drag previews onto Home or between favorite rows. Hold a card to move and resize it. Optional controls cover style, stacks, rotation, lists, grids and adaptive layouts. | Up to four widgets per area. Android widgets come from the personal profile. Each provider controls its own drawing and configuration. IDs and grants are device-specific. |
| Personal widgets | Write notes, check off tasks, pick a countdown date, run a focus timer, or pin up to 16 apps and shortcuts to a shelf. | Content stays local and is excluded from backup. Android can delay timer notifications. |
| [Notifications](https://help.niagaralauncher.app/article/35-notification-section) | Read a preview beside an app, swipe right to expand, open, reply, act, dismiss, or snooze for an hour. Swipe left to dismiss clearable alerts. Disable previews or mute individual packages on Home. | Needs notification access. Actions, replies and dismissal depend on the issuing app and Android. |
| [Summaries](https://help.niagaralauncher.app/article/122-notification-summary) | Choose apps or group silent notifications. A single Home entry shows the group immediately or in roughly six-hour batches. View it earlier under **Notifications**. | Grouping changes Nathalaunch. Android's notification shade and alert sounds follow system settings. Items dismissed elsewhere stop appearing. |
| Clock and [agenda](https://help.niagaralauncher.app/article/76-calendar-faq) | Choose a clock style and 12/24-hour format, date, battery, clock and date actions. Filter visible calendars and all-day events. See the next event and a week of upcoming entries. | Events come from the Android calendar provider. External task services and providers that keep their own data are outside this feed. |
| Weather | Choose a place or use approximate location. See current conditions, 48 hourly slots, an expandable eight-day forecast, Celsius or Fahrenheit, refresh and offline fallback. | Uses [Open-Meteo](https://open-meteo.com/en/docs) and GeoNames. The selected location is fixed until changed. |
| Playback | Active media sessions supply artwork, title, artist, previous, play/pause and next. | Requires notification access and a compatible session. |
| Quick button and gestures | Assign tap and upward swipe independently to apps, folders, shortcuts and launcher actions. Optional edge double-tap locks the phone. Swipe down to open notifications. | Android controls system transitions, Recents, the taskbar, the lock screen and accessibility access. |
| [Break reminders](https://help.niagaralauncher.app/article/181-usage-breaker) | Select apps, set a first interval, and get progressively spaced reminders. Short interruptions up to 90 seconds can resume a session. Tap a reminder to return Home. | Usage access and notifications are needed. Timing begins on launch through Nathalaunch. Android can delay alarms. Apps opened solely through other routes do not start a timer. |

## Personalization

- **[Themes](THEMES.md)** - Ten original presets combine wallpaper, color, type and icons in a single tap. Preview your favorites, customize a look, save multiple versions, rename them or export an individual theme. The collection follows the [ready-made theme workflow](https://help.niagaralauncher.app/article/188-theming) with its own artwork. There is no hosted community catalog.
- **Wallpaper** - Choose built-in scenery, a local picture, or Android's current static or live wallpaper. Adjust the contrast overlay. On Android 12+, blur is available for built-in artwork and imported pictures.
- **Icons** - Original app icons, Android monochrome icons with symbol fallbacks, category symbols, initials, solid dots, app-colored dots or hidden icons. [Icon pack support](https://help.niagaralauncher.app/article/130-icon-assistant) reads compatible appfilter resources, suggests matches and retains per-pack overrides. Choose individual images or built-in symbols. Local category rules and Material icons give different results from Niagara's Anycons artwork and classifier.
- **Layout** - Change typeface, import a TTF or OTF font, adjust text and icon sizes, row spacing, top margin, text color, accent, favorite labels and status bar. Wide windows use two columns. The interface is currently in English.
- **Backup** - Transfer preferences and layouts using JSON. Read [what the file includes](PRIVACY.md#backups-and-themes) before sharing. Niagara backup and theme files use other formats.

<p>
  <img src="screenshots/afterglow.png" alt="The peach and violet Afterglow theme with category icons" width="31%">
  <img src="screenshots/agenda.png" alt="Weather and an upcoming walk in the agenda" width="31%">
  <img src="screenshots/widget.png" alt="A real Android analog clock inside the camera pop-up" width="31%">
</p>

![Two columns on an Android 16 tablet](screenshots/tablet.png)

## Kustom integration

Turn on **Productivity > Kustom integration** to use the [Kustom broadcast API](https://docs.kustom.rocks/docs/developers/send_variables_broadcast/). This follows the [screen-state and color concepts](https://help.niagaralauncher.app/article/59-klwp-integration) with Nathalaunch's own namespace. Choose **Appearance > Wallpaper > System wallpaper** to display a live wallpaper.

- `$br(nathalaunch, screen)$` returns 0 for favorites, 1 for the app list, 2 for other panels, and -1 when the activity pauses.
- `calendar-event` and `media-player` are true or false depending on the Home rows.
- `wallpaper-color`, `on-wallpaper-color`, `text-color`, `accent-color`, `surface-color`, and `on-surface-color` supply ARGB colors.
- An Android view intent for `nathalaunch://agenda` opens the agenda after onboarding.

This is a preview. The [test notes](TESTING.md) distinguish emulator coverage from features that still need real-device or provider testing. There is no claim of pixel, timing or behavior equivalence on every device.
