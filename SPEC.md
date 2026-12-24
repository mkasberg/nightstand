# Nightstand — Spec (draft)

An always-on bedside alarm clock app for an Amazon Echo Show 5 running LineageOS.

- App name: **Nightstand**
- Package: `com.mkasberg.nightstand`

## Target device

| | |
|---|---|
| Device | Echo Show 5, 2nd gen (codename `cronos`) |
| OS | LineageOS 18.1 unofficial (Android 11, API 30), 32-bit ARM (`armeabi-v7a`) |
| Screen | 960 × 480 px, landscape only |
| Density | 195 dpi, so 1 dp = 1.22 px and the screen is about **788 × 394 dp** |
| Google Play Services | **Not installed.** Use no Google libraries that need it (no Fused Location, no Firebase). |
| Ambient light sensor | **Works.** "amazon-oss" light sensor (`TYPE_LIGHT`), on-change. In the dark bedroom it reads **0–2 lux**; with the evening room lights on, about **10–25 lux**; daylight about 20–160. Whole-lux steps. System auto-brightness already follows it. Details: [docs/light-and-brightness-readings.md](docs/light-and-brightness-readings.md). |
| Volume keys | **Work.** Standard `KEYCODE_VOLUME_UP` / `KEYCODE_VOLUME_DOWN`, so the ringing screen can snooze on them. |
| Mute button (top) | Sends **`KEY_POWER`** plus a privacy-mute switch (`SW_MUTE_DEVICE`). LineageOS treats it as the power button. **Ignored by the app**; we don't try to remap it. Pressing it turns the screen off, so alarms must turn it back on: use a full-screen alarm intent with `setTurnScreenOn(true)` and `setShowWhenLocked(true)`, and set the device's screen lock to None. |
| Backlight control | Raw 0–255 at `/sys/class/leds/lcd-backlight/brightness`. The app sets it through its window's `screenBrightness`, which needs no permission. The lowest value the system accepts is **1/254** (raw 2); anything lower is ignored and the system brightness setting applies instead. While a window sets a brightness, system auto-brightness stops reading the sensor. |
| Default launcher | `com.android.launcher3` (Quickstep). The Quick menu's **Other apps** opens it. |

## Tech

- Kotlin + Jetpack Compose, `minSdk 30`, `targetSdk 30`.
- Distributed as a sideloaded APK (built by GitHub Actions).
- Screens checked with Paparazzi screenshot tests at the device's exact size and density.
- Design-stage prototypes are HTML at 960 × 480 in `prototypes/`.

## Running 24/7

- The app registers as a **home screen** (`CATEGORY_HOME` + `CATEGORY_DEFAULT`). The user sets it as the default home app once, so the clock shows after every boot and every press of Home.
- Full-screen immersive mode, `FLAG_KEEP_SCREEN_ON`, landscape locked.
- Excluded from battery optimisation.
- **Image retention.** The LCD can ghost a high-contrast image that never moves. On every minute tick the clock's text drifts by 1 px per axis along a fixed path: up to ±12 × ±7 px at night (the time) and ±6 × ±5 px by day (weather, time, date, alarm indicator; the picture and scrims stay put). Daily background rotation is on by default.
- The Quick menu's **Other apps** opens the LineageOS launcher (Trebuchet) explicitly. Pressing Home returns to the clock.
- Alarms are scheduled with `AlarmManager.setAlarmClock()` and rescheduled on boot, time change and time zone change.

## Clock

- Large bold time, front and center. 12- or 24-hour (setting). 12-hour shows AM/PM. No seconds.
- Date shown, smaller than the time.
- Small "next alarm" indicator (setting).
- Typeface: **Outfit Bold** (OFL, bundled).
- Layout: **A — centered**. The time sits centered and low, with the date below it, so it clears the weather in the top left.

## Day mode

- Background image from device storage (a chosen folder, e.g. `/sdcard/Pictures/Nightstand`).
- Center-cropped to 2:1, with an adjustable darken overlay for readability.
- Rotate through the pictures: **Daily** (default), **Hourly** (on the hour) or **Never** (one chosen picture). Picking a bundled picture sets Never; while the bundled set rotates, no picture is shown as selected.
- **Holiday Images** (setting, **off** by default): on the 17 Catholic solemnities a painting, mostly Baroque, replaces the usual background all day, whatever its source or rotation. Swiping does nothing on those days.
  - Dates follow the calendar of the United States: Epiphany, the Ascension and Corpus Christi on Sundays, and the usual moves when a day falls on a Sunday of Lent or Advent, in Holy Week or the Easter octave, or on another solemnity (`HolidayCalendar`).
  - One layout for all of them: the painting at the right fades into a dark left side with a single column: weather (without the descriptions), a smaller clock, the date, the name of the day and the next alarm. The fade is part of the 960 × 480 pictures in `app/src/main/assets/holidays/`. Night mode is unchanged.
- **Bundled backgrounds:** 14 openly licensed photos from Flickr ship with the app, in `app/src/main/assets/backgrounds/` (960 × 480 JPEG, cropped by hand to frame each scene). The user can pick from these or from their own folder on the device.
  - `alpine-ridge-sunset`, `aurora-valley`, `belt-of-venus-storm`, `kearsarge-pinnacles-stars`, `lake-mcdonald-alpenglow`, `magic-island-clouds`, `magic-island-sunset`, `magic-island-waves`, `maldives-beach`, `molokai-ocean-sunset`, `moraine-lake-sunrise`, `rock-shelf-glow`, `starry-dusk`, `storm-cloud-sunset`
  - Licenses and photographer credits are in `backgrounds/CREDITS.md`. Most are CC BY 2.0, so the app shows them on a **Credits** screen, opened from a small "Photo credits" link at the bottom of the Backgrounds settings (and "Music credits" at the bottom of Sounds). It lists every photo (title, photographer, license, Flickr page), the alarm sounds and the clock font. Two are CC BY-SA 2.0 (`maldives-beach`, `moraine-lake-sunrise`); their crops stay under CC BY-SA.
  - Only add backgrounds whose license allows redistribution (CC0, public domain, CC BY, CC BY-SA), and record each one in `CREDITS.md`.
- Weather in the top left (see Weather).
- Backlight follows the ambient light sensor (it works on this device), with a fixed brightness in settings as a fallback.
  - To follow the sensor, leave the window's `screenBrightness` at `BRIGHTNESS_OVERRIDE_NONE` (-1) so the system's auto-brightness applies. Night mode and the sunrise set an explicit value. The sunrise (silent, or the one before a sound alarm) overrides auto-brightness (which keeps a dark room's screen dim) and ramps to full backlight. A silent sunrise, after its hold, fades over 1 minute to the level auto-brightness would pick, then hands back without a visible jump; a sound alarm's sunrise hands back as soon as the alarm is dismissed or times out.

## Night mode

- All-black background; the time drawn in solid **dark red** (filled digits; a thin outline was tried first but was too hard to read).
- The time, with AM/PM in 12-hour mode, and the next-alarm indicator (when shown); no date or weather. The indicator uses the day's icon (bell, or sunrise for a silent alarm), font and position, in the night red at full strength with no shadow, and drifts with the time.
- Screen backlight set to its minimum (the screen is an LCD, so black pixels alone don't make it dark).
- Clock color is dark red: default `#5a1010`. Adjustable in three levels (`#7a1a1a`, `#5a1010` and `#3d0a0a`). At the minimum backlight the earlier values (`#270000` and darker) were nearly invisible on the device, and the Settings swatches, seen at normal backlight, look much brighter than the clock does at night.
- Triggered by the light sensor, with a dead band between two thresholds: **night** once the reading has stayed at **3 lux or less for 10 seconds** (the hold rides out someone walking past the sensor, which can dip a lit room to 2–5 lux), **day** as soon as a reading is **12 lux or more**. Readings of 4–11 keep the current mode, so an evening lamp (about 8 lux) stays in day mode until lights-off, and early dawn (about 10 lux) stays in night mode until a little brighter. The thresholds come from the event log, Nov 26 – Dec 9, 2026 (see [docs/light-and-brightness-readings.md](docs/light-and-brightness-readings.md)). The last switch is saved, so a restart in the dead band keeps the mode. Before any reading (no light sensor) it is day mode. There is no time schedule. (An earlier detector, night below about 30 lux and day above about 80, each held 30 s, switched at the wrong times; a "Night starts" time schedule replaced it until Dec 2026.)
- A fresh install starts with one alarm, a silent sunrise at 8:00 AM every day; it is an ordinary alarm that can be edited or deleted, and only an install with no saved alarms gets it.
- Event log: a text file in the app's external files folder (`/sdcard/Android/data/com.mkasberg.nightstand/files/nightstand-events.log`, readable with `adb pull`) records every change of the shown mode (day, night, sunrise) with its cause (light, an override, the sunrise) and the latest lux reading, alarm fire/snooze/dismiss/timeout, and every 10 minutes while the clock is on screen the light readings (last, min, max, count), the mode and the window brightness.
- Quick menu has "Night mode now" (and "Day mode now" while in night mode). "Night mode now" lasts until the next alarm, whatever the light.
- "Night mode now" during a sunrise cancels the sunrise and goes back to night mode. That night lasts until the next alarm after the cancelled one.
- "Day mode now", a sound alarm (ringing, snoozed, dismissed or timed out) and "End Sunrise" force day mode until the light says day (12 lux or more). From then on the light decides again, so the next lights-off switches to night. In a room that is already lit, that is at once.
- "Dismiss next" only skips the alarm; it does not change the mode.

## Alarms

- Multiple alarms. Each has a time, a label, an on/off switch, and either:
  - **Repeat** on chosen weekdays (checkboxes S M T W T F S), or
  - **One time** on a date; it switches itself off after ringing.
- Wake with:
  - **Sound** — bundled sounds or any audio file on the device. Volume fades in from very quiet (about 40 dB below) to the alarm volume setting, evenly in loudness, over 90 s by default (configurable). Snooze length configurable (default 9 min).
    - A sunrise runs before it: the same ramp as a silent sunrise (90% black overlay fading out, backlight from its minimum to full, overriding auto-brightness), over a per-alarm length (5–15 minutes, default 10, the editor's "Sunrise" slider), so the screen is at **full brightness when the alarm rings**. The ringing screen stays at full backlight, whatever the room's light, and so does the clock while the alarm is snoozed, until the alarm is dismissed or times out; then the screen goes back to normal day brightness (auto-brightness). Like a silent sunrise, full backlight lasts at most 1 hour after the alarm time (then a 1-minute fade to auto-brightness), so endless snoozing doesn't keep it at full. Its scheduled system alarm is the sunrise's start; the ring at the alarm time is then pending like a snooze, so it still rings if a one-time alarm switched itself off, and "Dismiss next", switching the alarm off or deleting it cancels the ring and ends the sunrise. "End Sunrise" ends only the sunrise; the alarm still rings. During a "Night mode now" override the sunrise is skipped but the alarm still rings (a "Night mode now" lasts until the next alarm's sunrise starts).
  - **Sunrise (silent)** — no special screen. The ramp length (5–15 minutes, set per alarm) before the alarm time, switch to the normal day screen darkened to 10% light (a 90% black overlay), then brighten linearly so it reaches 100% at the alarm time. The backlight rises along with it to full (1.0), whatever auto-brightness would pick. Full backlight holds after the alarm time until the light says day (12 lux or more; if that happened during the ramp, there is no hold), for at most 1 hour, then fades over 1 minute back to auto-brightness, and the light decides day or night again (a room still dark after the hour goes to night mode). The sensor doesn't see the screen's own light (it read 0 lux at full backlight in the dark). From the start of the ramp to the end of the fade, a small "End Sunrise" button (sunrise icon) sits at the bottom center of the clock; it ends the sunrise at once, goes straight back to auto-brightness and holds day mode like "Day mode now". The clock and alarm list still show the alarm time. A sunrise clears any "Day mode now" override when it starts, so only the light decides after it.
- An alarm saved or switched on less than its sunrise length before its alarm time (say at 1:57 for 2:00 with a 10-minute sunrise) still goes off: its sunrise starts at once, already as far along as it would be had it started on time, so it still reaches full brightness, and a sound still rings, at the alarm time. Once a sunrise has started, that occurrence is not scheduled again, even though its alarm time is still ahead.
- Ringing screen: the current time and large **Snooze** and **Dismiss** buttons. The hardware volume buttons also snooze (if the device delivers those key events to the app).
  - Like the day clock, it does not darken the background picture (so the screen doesn't look dimmer the moment the alarm rings after its sunrise): the text reads by a soft glow and a soft dark area behind the time, and the Snooze button has a dark translucent fill.
  - While the alarm is snoozed, the ringing screen stays up so it can still be dismissed: the Snooze button becomes a card saying when it rings again ("Snoozed · Rings at 6:39 AM"), and **Dismiss** cancels the snooze and goes back to the clock. The volume buttons work as normal volume keys while snoozed. (The ring pending after a sound alarm's sunrise is not a snooze: the clock shows during the sunrise.)
- An alarm that rings for **5 minutes** unanswered stops and counts as dismissed.
- One alarm volume for all alarms (setting).
- Sunrise alarms are silent only; no backup sound.
- Dismissing an alarm switches to day mode and keeps it there.
- **Bundled sounds:** four songs by Kevin MacLeod (CC BY 4.0; default "Blippy Trance") plus a few synthesized CC0 tones ship with the app. Users can also pick any audio file on the device.

## Weather

- Source: **National Weather Service** API (`api.weather.gov`). US only, no API key; requires a descriptive User-Agent.
- Location chosen by searching a city or ZIP code. NWS has no place search, so search uses **Open-Meteo's geocoder** (`geocoding-api.open-meteo.com/v1/search?name=…&countryCode=US`, free, no key) to get coordinates. It handles city names (returning state and ZIP codes for each match) but not bare ZIP codes, so a 5-digit ZIP is looked up with **Zippopotam.us** instead (`api.zippopotam.us/us/{zip}`, free, no key; 404 for an unknown ZIP). Send only the city or the ZIP: a "City, ST" string returns nothing, so strip the state. The app then calls NWS `/points/{lat},{lon}` with those coordinates. (The US Census geocoder was tested and rejected: it returns no matches without a street address.)
- Shown in day mode, top left:
  - **Today** (larger): icon, current temperature (large), then high/low as "52°/31°" (smaller), 1–2 line description (from NWS `shortForecast` / trimmed `detailedForecast`).
  - **Tomorrow** (smaller, below): icon, high/low as "41°/24°", one-line description.
- Which day is "today": the calendar day at the forecast location, so it changes at midnight. From midnight until the day's daytime period ends (about 6 PM), today shows that day's high and the night after it as the low (an early-morning "Overnight" period belongs to the night that is ending and is skipped). In the evening no daytime is left, so the high shows "—" and the low is tonight's. Tomorrow is the next calendar day. Periods that have already ended are ignored (NWS rebuilds its list on a schedule and the API is cached for up to an hour, so a response often still leads with the period that just ended), and the last fetch is re-mapped every minute so the change at midnight doesn't wait for a refresh.
- Current temperature: the latest observation from the nearest station (the first in the point's `observationStations` list, `/stations/{id}/observations/latest`). If it has no temperature or is more than 90 minutes old, use the hourly forecast (`forecastHourly`) period containing now. If both fail, show "—°"; the rest of the forecast still shows.
- Units °F (default) or °C.
- Refreshed every 30 minutes. When a fetch fails (e.g. a brief outage), the last forecast stays on screen while it is less than 2 hours old; after that the weather is **hidden** rather than shown stale.
- Icons are our own, mapped from NWS forecast text.

## Navigation

- A tap anywhere on the clock opens the **Quick menu**. It closes itself after 10 seconds. Buttons:
  - **Dismiss next** (shows the next alarm's day and time): cancels that one occurrence, for waking up before the alarm.
  - **Night mode now** / **Day mode now**
  - **Alarms**, **Settings**, **Other apps**
- In night mode the Quick menu is drawn on black so a tap doesn't light up the room: white text, icons and outlines (dim red was too hard to see at the minimum backlight), and no tile fills. Alarms and Settings open the normal settings screens.
- Settings sections: Alarms, Clock & night, Weather, Backgrounds, Sounds.
- Menu and settings colors: the original dark UI (warm charcoal surfaces). A **Menu accent** setting (Clock & night) picks the accent:
  - **Amber** `#f2a65a` (default)
  - **Blue** `#7aa2f7` (from Tokyo Night)
  - **Purple** `#bb9af7` (from Tokyo Night)

  The accent applies to the settings screens only. The clock, sunrise and ringing screens keep their own colors.

## Later (not in v1, but plan for it)

- Backgrounds for other days: Halloween, other holidays, birthdays. "Which background is active" is behind a single resolver (`BackgroundResolver`), which already has the date rule for the holiday images above.

## Device checks

Done (Nov 24, 2026): screen size and density, Google Play Services, light sensor (lights off vs. on), volume keys, mute button, backlight dimming and ramp, launcher, Census geocoder (rejected in favor of Open-Meteo), NWS `/points`.

Still open: whether brightness 1/254 (the lowest the system accepts) is dark enough in a dark bedroom. Judge it on the first build.
