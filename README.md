# Nightstand

**Turn an Amazon Echo Show 5 into the bedside clock it should have been.** Big, legible time, today's
and tomorrow's forecast at a glance, beautiful backgrounds by day, and a screen that goes nearly black at night.
No Amazon account, no cloud, no Google Play Services.

![Nightstand's clock screen: 7:15 AM over a mountain lake at dusk, with today's and tomorrow's forecast in the top left and the next alarm in the top right](app/src/test/snapshots/images/com.mkasberg.nightstand.ui_ClockScreenshotTest_day12HourWithWeatherAndAlarm.png)

Built for the **Echo Show 5 (2nd gen) running LineageOS 18.1**.

## Features

- **A clock you can read from bed.** Huge bold time, date beneath it, 12- or 24-hour, and a small next-alarm
  indicator.
- **Weather at a glance.** The current temperature, plus today's and tomorrow's high, low and forecast from the
  National Weather Service. Search by city or ZIP code; no API key, no account. (US only.)
- **A true night mode.** The screen goes black with the time in dim red and the backlight at its
  minimum, so it won't light up the room. It switches on at a time you choose and off at your next alarm.
- **Gentle alarms.** Repeating or one-time alarms whose sound fades in over 90 seconds, with snooze on the volume
  buttons and an automatic stop after 5 minutes. A sunrise brightens the screen before the sound, so it is at
  full brightness when the alarm rings.
- **Silent sunrise alarms.** Instead of a sound, the screen brightens slowly from darkness over 5 to 15 minutes, reaching full brightness at the alarm time. A new install starts with one every day at 8:00 AM, which you can change or delete.
- **Beautiful backgrounds.** 15 openly licensed landscape photos included, or point it at your own folder of
  pictures and rotate them daily or hourly.
- **Bundled alarm music.** Four songs by Kevin MacLeod plus synthesized tones, or any audio file on the device.
- **Always on, always there.** Runs as the home screen, so the clock is back after every reboot and every press of
  Home. Tap the clock for a quick menu: dismiss the next alarm early, switch day/night, alarms, settings, other apps.

| Alarms | Settings |
|---|---|
| ![The Alarms screen: repeating, one-time and sunrise alarms with on/off switches](app/src/test/snapshots/images/com.mkasberg.nightstand.ui_AlarmsScreenshotTest_alarmsAmber.png) | ![The Backgrounds settings screen: a grid of bundled landscape photos with rotate and darken options](app/src/test/snapshots/images/com.mkasberg.nightstand.ui_SettingsScreenshotTest_backgrounds.png) |

## Install

Nightstand is an ordinary Android app, so the Echo Show first has to be jailbroken and running LineageOS:

1. **Unlock the bootloader** with the amonet jailbreak:
   [Unlock/Root/TWRP/Unbrick Amazon Echo Show 5 2nd gen (cronos)](https://xdaforums.com/t/unlock-root-twrp-unbrick-amazon-echo-show-5-2nd-gen-2021-cronos.4772596/)
   (XDA Forums).
2. **Install LineageOS 18.1:**
   [LineageOS 18.1 for the Amazon Echo Show 5 (2021)](https://xdaforums.com/t/rom-unofficial-11-cronos-lineageos-18-1-for-the-amazon-echo-show-5-2021.4772598/)
   (XDA Forums).
3. **Sideload Nightstand** (below).

Derek Seaman's [Hacking your Echo Show 5 and 8](https://www.derekseaman.com/2025/11/home-assistant-hacking-your-echo-show-5-and-8.html)
walks through steps 1 and 2 in detail.

Then install the app:

1. Download `nightstand-vX.Y.Z.apk` from the latest
   [release](https://github.com/mkasberg/nightstand/releases/latest).
2. Sideload it. With **USB debugging** turned on in the Echo Show's Developer options and the device connected
   over USB, run:

       adb install -r nightstand-vX.Y.Z.apk

   To update later, download the new release and run the same command. Alarms and settings are kept.

3. **Make it the home app.** Press Home, then choose **Nightstand** and **Always**. (Or Settings > Apps >
   Default apps > Home app > Nightstand.)
4. **Exclude it from battery optimisation** (the app asks on first launch, or Settings > Apps > Nightstand > Battery).
5. **Set the screen lock to None**, so alarms can turn the screen on over the lock screen.

The Quick menu's **Other apps** opens the regular LineageOS launcher whenever you need it.

## Customization

Want do customize this to do something differently and make it your own? Want to
port the app to another device? Point your agent at this repo and ask it to make
the changes for you, and to build and deploy to your own device with adb.

## Development

Kotlin + Jetpack Compose. See [SPEC.md](SPEC.md) for the full design and `prototypes/index.html` for the screen
prototypes.

### Target device

| | |
|---|---|
| Device | Echo Show 5, 2nd gen (`cronos`) |
| OS | LineageOS 18.1 (Android 11, API 30), 32-bit ARM |
| Screen | 960 x 480 px landscape, 195 dpi |
| Google Play Services | Not installed; the app uses no Google libraries that need it |

### Build

Requires JDK 17+ and the Android SDK (`ANDROID_HOME`). Gradle downloads missing SDK pieces.

    ./gradlew assembleDebug

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. Install it with
`adb install -r app/build/outputs/apk/debug/app-debug.apk`.

Every build, local or CI, debug or release, is signed with the committed `app/sideload.keystore`, so any of
them installs over any other without uninstalling first. The key is not a secret and isn't meant to be.

### Release

Tag a commit and push the tag:

    git tag v1.0.0
    git push origin v1.0.0

The [Release workflow](.github/workflows/release.yml) runs the tests, builds a release APK (version name from the
tag, version code from the commit count), and publishes it as `nightstand-v1.0.0.apk` on the
[Releases](https://github.com/mkasberg/nightstand/releases) page with generated release notes.

### Test

    ./gradlew :app:verifyPaparazziDebug   # JUnit tests + screenshot checks (the whole unit-test suite)
    ./gradlew :app:testDebugUnitTest      # unit tests only, no screenshot verification
    ./gradlew :app:lintDebug
    ANDROID_SERIAL=<emulator serial> ./gradlew :app:connectedDebugAndroidTest   # AlarmManager scheduling, receivers, MainActivity

Screenshot tests use [Paparazzi](https://github.com/cashapp/paparazzi) at the device's exact screen
(960 x 480 px, 195 dpi) through the shared `EchoShow5` config in
`app/src/test/java/com/mkasberg/nightstand/testing/EchoShow5.kt`. Goldens live in `app/src/test/snapshots`
(the screenshot at the top of this README is one of them). After an intended UI change, re-record and commit them:

    ./gradlew :app:recordPaparazziDebug

### Backgrounds and fonts

Bundled backgrounds (960 x 480 JPEG) are in `app/src/main/assets/backgrounds/`.
They are openly licensed Flickr photos; `backgrounds/CREDITS.md` lists each one's photographer, source and
license, and the app shows the same credits on its Credits screen (from the bottom of the Backgrounds or Sounds
settings). To add a picture, put it in that folder and add its credit to `CREDITS.md` and to
`BUNDLED_BACKGROUND_CREDITS` in `background/BackgroundCredits.kt` (the bundled list comes from there).
The clock typeface is Outfit Bold, licensed under the SIL OFL (`app/src/main/assets/licenses/OFL-Outfit.txt`).

The holiday paintings (Settings, Backgrounds, "Holiday Images") are in `app/src/main/assets/holidays/`, made from the
full paintings by `tools/make_holiday_images.py`; `backgrounds/CREDITS.md` links to each original. The name of the
holiday is set in Cormorant Garamond, also under the SIL OFL (`app/src/main/assets/licenses/OFL-CormorantGaramond.txt`).

### Alarm sounds

The bundled songs (`app/src/main/res/raw/sound_*.mp3`: "Blippy Trance" (the default), "Bit Quest", "How it Begins"
and "Kawai Kitsune") are by Kevin MacLeod (incompetech.com), licensed under Creative Commons: By Attribution 4.0
(http://creativecommons.org/licenses/by/4.0/); attribution is in `app/src/main/assets/licenses/CC-BY-4.0-Kevin-MacLeod.txt`.

The short bundled tones (`app/src/main/res/raw/sound_*.ogg`) are synthesized by `tools/generate_sounds.py`
(Python standard library plus `ffmpeg` for the OGG encoding), so they are original work released as CC0. Each
one is 44.1 kHz mono and loops without a click. Regenerate them with:

    python3 tools/generate_sounds.py

### Notes on the system integration

- Alarms use `AlarmManager.setAlarmClock` (one entry, the overall next alarm). `AlarmReceiver` starts the
  foreground `AlarmService`, which shows a full-screen-intent notification (turns the screen on over the
  lock screen) and lets `AlarmRinger` play the sound, enforce the 5-minute timeout and handle snooze/dismiss.
- A sunrise alarm, and the sunrise before a sound alarm, is scheduled its ramp length before the alarm time
  (`UpcomingAlarm.fireAt`) so it ends at the alarm time. A sound alarm's ring is then pending in
  `RuntimeState.snoozedUntil` like a snooze (`AlarmFiring`).
- An occurrence stays upcoming while its alarm time is ahead, even if its sunrise should already have started
  (an alarm saved inside that window): the system alarm is then set in the past and fires at once. The fire
  intent carries the alarm time (`EXTRA_OCCURRENCE`), so the ramp starts partway through and the ring stays on
  time. Each scheduled fire records its occurrence in `RuntimeState.skippedOccurrences` (also used by "Dismiss
  next"), so it is not scheduled again.
- The sunrise ramp start is persisted in `RuntimeState`, so a restart in the middle of a ramp resumes it.
- Ambient light switches night mode: night after 10 s at 3 lux or less, day at once at 12 lux or more,
  no change in between (`LightSwitch`, `NightModePolicy`; thresholds from the event log, see SPEC.md). Day
  mode leaves the backlight to the system's auto-brightness, which follows the sensor.
- Event log: night/day changes (with their cause: light, alarm, "Day mode now" and so on), alarm events,
  and a light-sensor summary every 10 minutes while the clock is on screen are appended to a text file on the
  device, rotated at about 1 MB (one older file is kept as `.log.1`). Pull it with:

      adb pull /sdcard/Android/data/com.mkasberg.nightstand/files/nightstand-events.log

- `ManualSeedTool` (androidTest) adds an alarm a few minutes out for manual emulator checks; see its comment.
