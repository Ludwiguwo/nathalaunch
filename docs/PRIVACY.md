# Privacy and permissions

Nathalaunch has no account, ads, analytics, crash-reporting service, or hosted launcher backend. The launcher can start, list apps, and open them offline. You can try it without making it the default Home app.

## What stays on the device

- The launcher reads Android's launchable activities. It records counts and the last launch time for public apps and shortcuts opened through Nathalaunch. **Productivity > Clear launch history** clears those records. The app does not save a history of typed queries.
- Favorites, folders, aliases, hidden items, preferences, imported pictures and fonts are stored in the app's private storage. The app requests no general file or photo-library access. An Android document picker grants access to the files you select.
- Hiding an app only filters the alphabet. A hidden app can still be a favorite or appear in a folder. Search includes hidden items by default, configurable under **Search > Include hidden apps**. Use Android's Private Space for an actual profile lock.
- Private Space apps stay in a separate section. The launcher omits them from search, favorites, shortcuts, launch history, suggestions and pop-up editors, including while unlocked. Hiding the entry in the app list is independent of locking the profile. Search for `private space` to reach its controls.
- [Built-in widgets](WIDGETS.md) store notes, checklists, titles, countdown dates, time zone choices, app shelves and timer state in the launcher's private storage. Anyone who can see your unlocked Home screen can read visible widgets. Removing or replacing a card deletes that copy of its contents.
- Android widgets use AppWidgetHost. Android may ask you to authorize individual bindings. The provider receives widget dimensions and controls its drawing, actions, data and network access. The picker only lists Home widgets from the personal profile.

## Optional access

| Feature | What Android grants and how it is used |
| --- | --- |
| Default Home | Android's Home role enables features such as shortcut hosting and access to profiles that Android makes available. Private Space needs Android 15+ and a compatible device. |
| Notifications and media | Notification listener access allows reading and acting on notifications and seeing active media sessions. The launcher keeps personal-profile notification text in memory and filters secret notifications and group headers. Replies and actions are passed to the issuing app. Its Android notification controls still apply. |
| Calendar | Read access to upcoming instances and event markers for the month shown in the Calendar widget. Local filters exclude selected calendars or all-day events. Viewing and creating events opens a calendar app. |
| Contacts | Read access for local matching when you type at least two characters. Tapping a result opens the Android contact card. |
| Current area | Approximate location, requested only when you choose it. The launcher rounds latitude and longitude to one decimal place and saves that position as the weather location. You can choose a city instead. |
| Home gestures | The optional accessibility service requests no accessibility event stream or window contents. It can open the system notification shade or lock the screen on your gesture. Swipe down can also open the local list without the service. |
| Focus timer | Optional notification permission enables completion alerts. Timer state stays on the device. Android can delay the background alarm. No usage access is required for this timer. |
| Break reminders | Usage access checks which app was in front during a timed session. Android notification permission is needed to display the reminders. Only selected apps started through this launcher arm a timer. No continuous background monitor runs. |
| Kustom | Opt-in broadcasts are addressed to the KLWP and KWGT packages. They contain screen state, colors and two flags for calendar and media visibility. They contain no app, event or media titles. |
| Uninstall and vibration | App options can open Android's uninstall confirmation. Vibration supplies optional ticks while browsing the alphabet. |

Use **Android Settings > Apps > Nathalaunch > Permissions** to remove runtime permissions. Android manages notification access, usage access and accessibility under their respective settings pages. Turning a launcher display option off does not itself revoke Android's underlying grant.

## When information leaves the device

- Weather uses HTTPS. A city lookup sends your typed place and language to [Open-Meteo geocoding](https://open-meteo.com/en/docs/geocoding-api). A forecast sends the selected coordinates to [Open-Meteo](https://open-meteo.com/en/docs). The launcher caches the most recent response and normally reuses it for 30 minutes. Offline results show the observation time. Turn off weather by tapping the selected place.
- A submitted web search opens the chosen search engine in a browser. **Web suggestions** are off by default. When enabled for DuckDuckGo, Google, or Bing, they send typed search terms to that provider after a short delay, including text that could be an app or contact name. Switching providers turns suggestions off. Select **Off** to remove web search.
- Opening a link, tapping another app's widget or notification, or saving to a cloud-backed document provider sends the request to that app or service. Those destinations have their own policies.

## Backups and themes

**Backup and restore** writes plain JSON through the Android document picker. A setup backup can identify installed apps, hidden apps, shortcut IDs, assigned actions, folder membership, aliases, saved theme names and settings, and reminder choices. Keep it private. To share the look alone, use **Export current theme**.

A setup backup includes the arrangement of widget areas and templates for built-in Home cards. Templates contain the card type, size, styling and display preferences such as analog mode or session length. They omit custom titles, time zones, notes, tasks, countdown dates, shelf selections, running timers and Android widget IDs. On restore, only empty Home areas receive new cards. Existing widgets keep their local content. Add Android widgets and pop-up cards again when moving to another device.

**My themes** keeps a local reference to the imported photo or font you used when saving. Replacing the current photo or font leaves saved versions intact. The launcher removes unreferenced private copies on a subsequent start. Your original files remain in place.

Neither format includes local media references, location coordinates, launch counts, notification text, contact or event content, calendar IDs, widget bindings, or the bytes of imported images and fonts. A theme can name a third-party icon pack. Reinstall that pack and reselect any local pictures or fonts when moving to another device. Android controls shortcut and widget availability. Existing local widget grants remain local.

A file cannot grant permissions or opt you into Kustom, contacts, calendar access or web suggestions. A restore replaces the selected layout and preferences. Save a separate copy first if you need to undo it. Android automatic backup and device-transfer of the launcher's files and preferences are disabled in its manifest and data extraction rules.
