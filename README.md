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
The clock typeface is Outfit Bold, licensed under the SIL OFL (`app/src/main/assets/licenses/OFL-Outfit.txt`).

## Alarm sounds

The bundled alarm sounds (`app/src/main/res/raw/sound_*.ogg`) are synthesized by `tools/generate_sounds.py`
(Python standard library plus `ffmpeg` for the OGG encoding), so they are original work released as CC0. Each
one is 44.1 kHz mono and loops without a click. Regenerate them with:

    python3 tools/generate_sounds.py
