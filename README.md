# Nightstand

An always-on bedside alarm clock for an Amazon Echo Show 5 (2nd gen, LineageOS 18.1, Android 11,
960 x 480 landscape, no Google Play Services). Kotlin + Jetpack Compose. See [SPEC.md](SPEC.md) for the
full design and `prototypes/index.html` for the screen prototypes.

## Build

Requires JDK 17+ and the Android SDK (`ANDROID_HOME`). Gradle downloads missing SDK pieces.

    ./gradlew assembleDebug

The APK is at `app/build/outputs/apk/debug/app-debug.apk` (debug-signed, fine for sideloading).

## Test

    ./gradlew :app:verifyPaparazziDebug   # JUnit tests + screenshot checks (the whole unit-test suite)
    ./gradlew :app:testDebugUnitTest      # unit tests only, no screenshot verification
    ./gradlew :app:lintDebug
    ANDROID_SERIAL=<emulator serial> ./gradlew :app:connectedDebugAndroidTest   # AlarmManager scheduling, receivers, MainActivity

Screenshot tests use [Paparazzi](https://github.com/cashapp/paparazzi) at the device's exact screen
(960 x 480 px, 195 dpi) through the shared `EchoShow5` config in
`app/src/test/java/com/mkasberg/nightstand/testing/EchoShow5.kt`. Goldens live in `app/src/test/snapshots`.
After an intended UI change, re-record and commit them:

    ./gradlew :app:recordPaparazziDebug

## Install

    adb install -r app/build/outputs/apk/debug/app-debug.apk

## Set as the default home app

Press Home, then choose **Nightstand** and **Always** when Android asks which home app to use. Or open
Settings > Apps > Default apps > Home app and pick Nightstand. After that the clock shows after every boot
and every press of Home. Also exclude it from battery optimisation (Settings > Apps > Nightstand > Battery).

## Backgrounds and fonts

Bundled backgrounds (960 x 480 JPEG) are in `app/src/main/assets/backgrounds/` (copies of `backgrounds/`).
They are openly licensed Flickr photos; `backgrounds/CREDITS.md` lists each one's photographer, source and
license, and the app shows the same credits on its Credits screen (from the bottom of the Backgrounds or Sounds
settings). To add a picture, put it in both folders and add its credit to `CREDITS.md` and to
`BUNDLED_BACKGROUND_CREDITS` in `background/BackgroundCredits.kt` (the bundled list comes from there).
The clock typeface is Outfit Bold, licensed under the SIL OFL (`app/src/main/assets/licenses/OFL-Outfit.txt`).

## Alarm sounds

The bundled songs (`app/src/main/res/raw/sound_*.mp3`: "Blippy Trance" (the default), "Bit Quest", "How it Begins"
and "Kawai Kitsune") are by Kevin MacLeod (incompetech.com), licensed under Creative Commons: By Attribution 4.0
(http://creativecommons.org/licenses/by/4.0/); attribution is in `app/src/main/assets/licenses/CC-BY-4.0-Kevin-MacLeod.txt`.

The short bundled tones (`app/src/main/res/raw/sound_*.ogg`) are synthesized by `tools/generate_sounds.py`
(Python standard library plus `ffmpeg` for the OGG encoding), so they are original work released as CC0. Each
one is 44.1 kHz mono and loops without a click. Regenerate them with:

    python3 tools/generate_sounds.py

## Notes on the system integration

- Alarms use `AlarmManager.setAlarmClock` (one entry, the overall next alarm). `AlarmReceiver` starts the
  foreground `AlarmService`, which shows a full-screen-intent notification (turns the screen on over the
  lock screen) and lets `AlarmRinger` play the sound, enforce the 5-minute timeout and handle snooze/dismiss.
  Set the device's screen lock to None.
- The sunrise ramp start is persisted in `RuntimeState`, so a restart in the middle of a ramp resumes it.
- The first launch asks to exclude the app from battery optimisation.
- Ambient light: the sensor drives night mode through `LuxNightDetector`. The screen's own glow can keep the
  reading above the night threshold; night mode dims the backlight to the minimum, which should remove most
  of it. Tune `nightLux` and `dayLux` on the device.
- `ManualSeedTool` (androidTest) adds an alarm a few minutes out for manual emulator checks; see its comment.
