# Light sensor and brightness readings

Device data gathered over adb from the Echo Show 5 (2nd gen, LineageOS 18.1, Android 11) on the nightstand,
for working out automatic brightness or day/night switching later. Read-only captures; nothing was changed.

## How to capture (read-only)

```sh
adb connect 192.168.0.150:5555
adb shell dumpsys sensorservice   # sensor list, last 50 light events, who is listening
adb shell dumpsys display         # brightness state, auto-brightness curve, ambient lux
adb shell dumpsys power           # window brightness override, brightness mode
adb shell cat /sys/class/leds/lcd-backlight/brightness   # actual backlight, 0..255
adb shell dumpsys window windows | grep -o 'sbrt=[0-9.E-]*'   # the app window's screenBrightness
adb pull /sdcard/Android/data/com.mkasberg.nightstand/files/nightstand-events.log
```

## Light sensor

- One sensor: "Light Sensor" by `amazon-oss`, `TYPE_LIGHT`, on-change, whole-lux steps.
- Reports about every 200 ms while the value is changing. Readings flicker by ±1 lux between neighboring values
  (17↔18, 7↔8, 0↔2), possibly from the screen's own light.
- Readings are low. The bedroom lit at night is around 10–25 lux, and dark is 0–2.

### Lights on vs. off (Dec 3, 2026, evening)

| Bedroom | Lux | Notes |
|---|---|---|
| Lights on, ~20:00 | 7–12 | Lux when night mode started on schedule at 20:00 was 9. |
| Lights on, 20:45–21:25 | 17–23 (dips to 2–5) | The dips are probably someone moving past or shading the sensor. |
| Lights off, 21:31 | 0–2 | Screen at minimum backlight (2/255). |

(An earlier check on Nov 24 gave about 200 lux with lights on and 10–20 lux with lights off. The cause of the
difference is unknown, maybe a different lamp, daylight, or screen brightness at the time. Prefer the newer numbers.)

### Typical lux by hour (event log, Nov 26 – Dec 3, 2026)

From the app's 10-minute `light` log lines: the average of the last reading, and the lowest min and highest
max in that hour, across all days.

| Hour | Avg | Min | Max |
|---|---|---|---|
| 00–05 | 0 | 0 | 0 |
| 06 | 2 | 0 | 21 |
| 07 | 16 | 0 | 49 |
| 08 | 40 | 0 | 132 |
| 09 | 68 | 17 | 125 |
| 10 | 63 | – | 129 |
| 11 | 78 | 25 | 152 |
| 12 | 66 | 30 | 135 |
| 13 | 69 | 20 | 157 |
| 14 | 55 | 16 | 119 |
| 15 | 35 | 9 | 76 |
| 16 | 18 | 6 | 51 |
| 17 | 18 | 7 | 92 |
| 18 | 19 | 6 | 35 |
| 19 | 21 | 5 | 39 |
| 20 | 20 | 0 | 37 |
| 21 | 16 | 0 | 40 |
| 22 | 3 | 0 | 38 |
| 23 | 0 | 0 | 0 |

Takeaways: a dark bedroom reads a flat 0. A lit bedroom in the evening reads about 5–40, and daylight
reads about 20–160. "Lights off" is easy to detect (≤ 2 lux), but evening room light and late-afternoon
daylight overlap.

### Choosing the day/night thresholds (event log, Nov 26 – Dec 9, 2026)

The app switches to night at ≤ 3 lux held 10 s and to day at ≥ 12 lux (see SPEC.md). From the 10-minute samples:

- Dark: from 23:00 to 06:00, none of 468 samples went above 1 lux, counting the min/max within each window.
  Lights-off drops from 15–35 to 0 within one sample.
- Away (Dec 8–9; lights off, curtains open): daylight alone peaked at 7–8 lux around midday and was ≤ 6 otherwise.
- Lamp-lit evenings often sit at 8–10 lux for hours (Dec 3, 5, 7), the same level as daylight alone. That is
  why 8 is inside the dead band.
- Mornings with a window or curtain opened and no lamp spend 20–40 minutes at 10–20 lux. First reading ≥ 12
  vs. ≥ 20: Dec 2 06:54 vs. 07:24, Dec 3 06:34 vs. 07:14, so 20 would delay day mode by up to 40 minutes.
- Lit 10-minute windows sometimes dipped to 0–2 lux for a moment (Dec 3 at 20:44, 21:34 and 21:50; Dec 7 at
  21:40), hence the 10 s hold before switching to night.

## Backlight

- Backlight node: `/sys/class/leds/lcd-backlight/brightness` (0..255, `max_brightness=255`).
- System brightness range: `mScreenBrightnessRangeMinimum=0.003937008` (1/254, which is 2/255 raw) to 1.0.
  Android 11 maps setting `n` (1..255) to the float `(n - 1) / 254`.
- **A window `screenBrightness` below the range minimum is ignored.** The display controller treats it as
  invalid (`mAppliedScreenBrightnessOverride=false`, `mBrightnessReason=manual`) and falls back to the
  `screen_brightness` setting. 1/255 (0.003921569) is just below the minimum and was ignored. That was the
  night-mode bug fixed by setting `MIN_BACKLIGHT` to 1/254.
- **While a window sets a brightness, system auto-brightness stops listening to the sensor.** The
  `AutomaticBrightnessController` unregisters (seen at exactly 20:00:00, when night mode started), so
  `screen_brightness` keeps its last automatic value. With auto-brightness on, Android 11 writes its current
  value into that setting.
- `screen_brightness_mode=1` (automatic). `mResetAmbientLuxAfterWarmUpConfig=true`, ambient light horizon 10 s.

### System auto-brightness curve (lux → backlight 0..1)

From `dumpsys display` (`mSpline`). The bottom end is what matters for a bedroom:

| Lux | ≤ 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12 | 13 | 14 | 15 | 16 | 17 | 18 | 19 | 20 | 25 | 30 | 40 | 50 | 100 | 350+ |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Backlight | 0 | 0.004 | 0.008 | 0.016 | 0.024 | 0.035 | 0.043 | 0.059 | 0.075 | 0.091 | 0.114 | 0.134 | 0.161 | 0.185 | 0.213 | 0.244 | 0.362 | 0.457 | 0.606 | 0.720 | 0.799 | 0.913 | 0.98–1.0 |

So at the 17–23 lux of a lit bedroom, auto-brightness picks 0.19–0.4. At 11 lux it picks 0.059 (16/255),
which is what the screen was stuck at on Dec 3 when night mode started.
