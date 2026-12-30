# Widgets

Start with **Nathalaunch settings > Widgets > Below date**. Pick **Checklist**, tap **Done**, and use **+** on the card to write your first task. Tap a task to check it off. Hold the card to edit it again.

<p>
  <img src="screenshots/widget-picker.png" alt="The widget gallery with built-in previews and an Apps tab" width="31%">
  <img src="screenshots/widget-editor.png" alt="The live Style preview of a gold Agenda card" width="31%">
  <img src="screenshots/widget-agenda.png" alt="Upcoming appointments in a swipeable stack above the favorites" width="31%">
</p>

## Choose where widgets live

- **Above clock** puts widgets at the top of Home.
- **In place of clock** replaces the launcher clock. Moving or removing the last widget here brings the clock back.
- **Below date** puts widgets between the header and your favorites.
- **Below favorites** keeps the top of Home clear.
- **Choose an app or folder** attaches widgets to a pop-up. Swipe right on the app or tap the folder to see them.

Each area holds up to four widgets. In an empty area, the gallery opens directly. For an area with widgets, select a chip at the top of the editor or use **+** to add another. Search by name or switch between **Built-in** and **Apps**. Built-in previews use example data.

## Pick a built-in widget

| Widget | How to use it |
| --- | --- |
| Today | See the local time, date, battery, weather and next event as space allows. Tap the time for your clock action or tap the card for the agenda. |
| World clock | Search for a time zone in **Content**, or follow the device. Switch between an analog face and digital time, show seconds or add a custom title. Add another copy for a second city. |
| Forecast | Choose a city or approximate location. Tap the strip to switch between hours and days. Tap the city to change location or the arrow to refresh. Location and units apply to all forecasts. |
| Agenda | Connect a calendar, scroll your appointments, tap an event to view it or use **+** to create one in a calendar app. Choose which calendars and all-day events to show. |
| Calendar | Browse months with the arrows. Tap the month name to return to today or a date to open it. Calendar permission is optional for event dots. |
| Now playing | See album art and track details. Play, pause, skip or return to the player. Tap the progress bar to seek when the player supports it. Requires notification access and a compatible media session. |
| Device | Check battery level, charging state and free space. Tap a meter to open the corresponding Android settings. |
| Quick note | Tap to write or edit a note. Each copy keeps its own text. |
| Checklist | Add up to 100 tasks, tap to toggle, or use the pencil to edit or delete one. **Content > Clear completed tasks** keeps open tasks. |
| Countdown | Pick a date and name the occasion. The card counts days until a future date or since a past date. Tap to change the date. |
| App shelf | Choose up to 16 apps and shortcuts. Drag their handles under **Content** to reorder. Tap an icon on the shelf to launch it. |
| Focus timer | Set a session of 1-120 minutes. Start, pause, resume or reset it on the card. Changing the duration resets the session. Allow notifications for a completion alert. Android may delay or miss alerts during sleep, after a restart or if the app is stopped. |

<p>
  <img src="screenshots/widget-forecast.png" alt="Current conditions and the next six hours in Vienna" width="35%">
  <img src="screenshots/widget-calendar.png" alt="Month view on Home with event markers and today highlighted" width="35%">
</p>

## Edit a widget

Hold a widget or select it in **Widgets**. The preview shows its layout against your wallpaper. Changes are saved as you make them.

- **Content** shows settings for the selected widget. For example, choose a time zone, a date or the apps on a shelf.
- **Size** offers **Compact**, **Regular** and **Tall** presets. Drag the handle under the preview or adjust the sliders for height, width and inner padding. A narrower widget can align to the start, center or end. Compact cards omit details when space is tight.
- **Style** offers **Auto**, **Glass**, **Tint**, **Light**, **Dark** and **Clear** backgrounds. Adjust the accent or tint, opacity and corner radius. Automatic colors follow your [theme](THEMES.md).
- **Layout** applies to the whole area. Drag the handles under **Order** to rearrange the widgets. Use **Move** at the bottom of the editor to transfer a widget with its contents and settings. A full destination needs a free spot first.

**Replace** keeps the existing widget until the new selection is set up. **Remove** deletes that copy and its contents after confirmation. Keep important notes elsewhere as well. A [setup backup](PRIVACY.md#backups-and-themes) can recreate empty built-in Home cards with their size and style, but leaves out personal widget content and live Android bindings.

## Arrange an area

| Layout | Result |
| --- | --- |
| Auto | Swipe between pages. Enable **Pair on wide screens** to show two widgets per Home page on a wide display. |
| Stack | Swipe between single widgets, even on a tablet. |
| List | Show every widget vertically. |
| Grid | Use two columns to keep several cards in view. |

For a stack with several pages, swipe sideways or tap a page dot. You can hide the dots or switch pages automatically every 15 seconds, 30 seconds, 1 minute or 5 minutes. Rotation is off by default. Opening the editor pauses it.

**Widgets > Avoid duplicate details** hides repeated launcher information when the current Home page already shows it. For example, the normal weather summary returns when you swipe away from Forecast.

![A Tokyo clock and a device status widget side by side on a tablet](screenshots/widget-tablet.png)

## Use widgets from installed apps

Open **Apps** in the gallery and choose a preview. Allow Android to bind the widget if prompted, then finish the provider's setup. The sizes shown in the gallery are estimates. The provider controls which sizes, buttons, scrolling and backgrounds it supports. Use inner padding to make your own frame visible around an opaque widget.

If the app supports later changes, use **Content > Configure widget**. Otherwise, use **Replace** to restart setup. If the provider was uninstalled or Android lost the binding, tap **Replace unavailable widget** to fill that spot. You can move a working widget between areas without binding it again.

Only Home widgets from the personal profile appear. Work and Private Space widgets are excluded. If an app's widget fails, check whether it works in the system launcher. On the Android 15 test image, the bundled Calendar widget failed in both launchers with populated events. The built-in **Agenda** and **Calendar** cards worked with those events. See the [test notes](TESTING.md) for coverage.
