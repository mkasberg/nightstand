# Nature sounds

Procedural sleep sounds for Nightstand: light rain on a tin roof, a thunderstorm, a brook and ocean waves. They
are synthesized live, not looped from recordings, so they never repeat and every part of them can be adjusted.

This is a prototype. The sound design lives in `prototypes/nature-sounds/` and runs in a browser for fast
listening and tuning. Once it sounds right it gets ported to Kotlin (below).

| File | What it is |
|---|---|
| `prototypes/nature-sounds/dsp.js` | The engine: every scene, filter and voice. Plain JavaScript, no Web Audio nodes in the sound path. |
| `prototypes/nature-sounds/index.html` | The listening lab: scene picker, sliders, live spectrogram, random-drift meters, notes. |
| `prototypes/nature-sounds/render.js` | Node CLI: renders a scene to WAV and prints levels, events and render speed. |
| `prototypes/nature-sounds/references.json`, `fetch_refs.sh` | Real field recordings of each scene (Radio Aporee on archive.org), downloaded to the git-ignored `refs/` for measuring. |
| `prototypes/nature-sounds/analyze.py` | Measures WAVs the same way (tone per octave, graininess, how single events stand out), to compare a scene with the recordings. |

## Using the lab

Open `prototypes/nature-sounds/index.html`. Served over HTTP (`python3 -m http.server` in that folder), the audio
renders in an AudioWorklet. From `file://` the browser refuses the worklet, so it renders on the main thread
instead. It sounds the same, but can glitch if the tab is busy.

- **Sliders** are 0–100 knobs for each scene. Anything changed from the default shows in orange.
- **Randomness, live** shows the slow drifts that are shaping the sound right now, plus buttons that force an
  event (thunder now, a big wave).
- **Seed**: the same seed and settings always play the same sound, sample for sample. With a seed and a time
  ("storm, seed 41, 3:20") we can both hear the same moment. **Restart** replays the seed from 0:00.
- **Notes**: type a few words and press **Mark this moment**. The scene, seed, time and every changed slider are
  saved with the note. **Copy notes** puts them all on the clipboard, ready to paste back as feedback.

Offline:

```sh
./prototypes/nature-sounds/fetch_refs.sh                              # real recordings, into refs/ (needs ffmpeg)
python3 prototypes/nature-sounds/analyze.py prototypes/nature-sounds/refs/roof_*.wav rain.wav
node prototypes/nature-sounds/render.js all 120                       # loudness and speed of every scene
node prototypes/nature-sounds/render.js storm 300 --seed 9 --set thunder=0.8 --out storm.wav
```

## How the randomness works

A loop, however long, gets learned: you start to wait for "that" drop or "that" wave. Here, randomness works at
three time scales, so the sound stays recognisably one place but never repeats:

1. **Every event is new.** Each raindrop, bubble, splat, wave and thunderclap is synthesized from freshly drawn
   numbers: size, pitch, loudness, ring time, stereo position. Loudness is skewed, so there are many small drops
   and a few fat ones, as in real rain.
2. **Events arrive irregularly.** Drops, splats and bubbles follow a Poisson process (random gaps at a given average
   rate), so there is no hidden rhythm. Waves are the exception: real waves are nearly periodic, so they get a
   jittered period instead.
3. **The weather drifts.** Slow random curves (`Drift`: a smooth glide to a new random value every few seconds to
   few minutes) move the rates and levels around: rain eases off and comes back, gusts pass, the storm moves nearer
   and farther, waves come in sets, the brook's riffles take turns. The **Variation** slider scales all of it.

Some events also follow from others, as in nature: rain gushes after a near thunderclap, a gutter drip speeds up and
pauses as the gutter's flow changes, and a wave sometimes breaks twice.

Fixed character, random detail: some things are drawn once per seed and kept, so a scene stays one place. The tin
roof has its own set of 16 panel resonances that every drop picks from, and each brook riffle has its own bubble
sizes and stereo position. A new seed is a new roof or a new stretch of stream.

## Matching real recordings

The first round sounded artificial: the tin roof like a xylophone, the brook like being underwater, the brook's
gurgle and the ocean like wind. We measured 17 field recordings (5 tin or metal roofs, 4 storms, 4 streams, 4
beaches; see `references.json`) against our renders with `analyze.py`, and the numbers explained each complaint:

- **Real hits on a roof are not tones.** A sheet of metal has thousands of close resonances, so a drop sounds like
  a click followed by a short smear of noise in a broad band (around 3–6 kHz on the lightest recording), never like
  a few clean pitches. Our drops rang three pure modes each, which on a spectrogram are parallel lines: a xylophone.
  And it is one sheet: every drop rings the same roof.
- **Real water is dense.** Rain, streams and surf are countless overlapping events, so at a distance they measure
  close to plain noise: "grain" 2–3 dB in `analyze.py`, with single events 7–10 dB above the background. Ours
  were sparser and spikier (rain 7, storm 4), which reads as synthetic.
- **Streams are bright.** The recorded creeks have plenty of energy up to 8–16 kHz (spray, and tiny bubbles ringing
  at 4–9 kHz). Ours had almost nothing above 2 kHz, which is how water sounds from underneath.
- **Wind is a moving filter.** A resonant band-pass or a low-pass sweeping over noise is the classic wind sound, and
  that is what the brook's gurgle and the ocean's swell were. In the recordings the tone of water stays broadly
  the same; mostly the loudness moves.

After the changes every scene sits within the range of its recordings in each octave band, with matching grain.
Checking by ear against the recordings is still the real test: the lab links them for each scene.

## The scenes

**Light rain on a tin roof.** Each drop is two short noise bursts: a click (the impact; low-passed, softer for
drops farther away) and a dull "thup" of the panel flexing. Thousands of tiny drops a second add a patter that
you hear as texture. All of it goes through the roof: two broad resonant regions drawn per seed, then a small
*plate* (six short delay lines in a feedback network, the same idea as a plate reverb, which is literally a sheet
of steel). "Roof ring" is how long that one shared sheet rings. Two gutter drips land at their own drifting rhythm.

**Thunderstorm.** Heavy rain is a filtered pink-noise bed with a low roar, thousands of tiny drops a second
through one dull filter, and a few hundred larger splats: low-passed noise bursts, never resonant, so they sound
like drops on ground and puddles rather than on leaves or paper. Each thunderclap draws a distance:

- near (< 0.4): a crack first (tearing, bright, sparse noise spikes), then a rumble that starts hard;
- farther: no crack, a darker low-pass, slower onsets, a longer roll and lower volume.

The rumble is low-passed brown and pink noise shaped by 3–8 overlapping swells at random times (the "roll"), with
a fast flutter on top. How often it thunders and how near the storm is both drift over minutes.

**Brook.** Babbling is mostly air bubbles: up to a few thousand a second. Each starts with a click (the bubble
pinching off), then rings at a pitch set by its radius (Minnaert: pitch ≈ 3 / radius, so 3 mm rings at 1 kHz,
0.35 mm near 9 kHz), decays quickly, and rises in pitch as it surfaces (van den Doel's model). Most bubbles are
tiny and high; a few are big and low. Five riffles each emit bubbles in bursts, with their own place in the stereo
field, and slowly swell and fade. Under them is a steady, broadband splash with a fixed tone (no moving filter)
and a little low body. "Move the riffles" re-rolls them.

**Ocean.** Each wave is an event with three phases: a swell building, a break, and a long wash with foam hiss. The
tone is broad throughout and opens up only modestly at the break; loudness carries the shape. The foam is a dense,
fine hiss that lingers after the roar fades. Wave size follows a slow "set" drift, with an occasional bigger wave,
and a broadband surf underneath keeps the gaps between waves from going dead.

## Engine structure (what gets ported)

- `Rng`: mulberry32, 32-bit integer math. The only source of randomness. `fork()` gives each layer its own
  stream, so adding a layer doesn't change the others.
- `Drift`, `Poisson`: slow random curves and random event timing.
- `Pink`, `Brown`, `OnePole`, `Svf` (Simper's state-variable filter, stable under modulation).
- Voices from fixed pools: `DropVoice` (click and thud noise bursts), `BubbleVoice` (a chirping phasor, no
  `sin()` per sample), `GrainVoice` (filtered noise bursts), `Thunder`, `Wave`. `Plate` is the shared ringing roof.
- `Scene` subclasses, at two rates: `tick()` every sample, `control()` every 32 samples for envelopes, drifts and
  filter coefficients.
- `Engine`: the host API. `message({type: 'scene' | 'set' | 'volume' | 'action', ...})`, `render(L, R, n)`,
  `report()` (time, meters, levels, events). It crossfades scene changes over 1.5 s, fades in over 2 s, and ends in
  a soft limiter (transparent below -3 dBFS).

Each scene has a `gain` trim so all four sit near -27 dBFS RMS at the default volume, with thunder peaks well
above its rain.

Rules that keep it portable: numbers and typed arrays only; no allocation while rendering; no Web Audio nodes; no
`Date` or `Math.random`.

## Porting to Android

1. **DSP, line for line**, into `com.mkasberg.nightstand.sound.nature`: the same classes with `Double` math and
   `DoubleArray`/`FloatArray`. For `Rng`, Kotlin `Int` arithmetic wraps like `Math.imul`, `>>>` is `ushr`, and the
   unsigned result is `toUInt().toDouble()` (or `toLong() and 0xffffffffL`).
2. **Parity test**: `render.js <scene> 5 --seed 1 --golden <scene>.json` writes every 64th sample; a JVM unit
   test renders the same in Kotlin and compares within about 1e-6. `exp`, `sin` and `tan` may differ in the last
   bit between V8 and the JVM, so compare with a tolerance rather than exactly. Use at least a few seconds: the first
   2 s are the fade-in.
3. **Host**: an `AudioTrack` in streaming mode with `ENCODING_PCM_FLOAT` at the device's native rate
   (`AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE`), fed from its own thread (`THREAD_PRIORITY_AUDIO`) in blocks of
   about 1024 frames with `WRITE_BLOCKING`. Use `USAGE_MEDIA`, not the alarm stream. Add a sleep timer with a long
   fade-out (fade over a few minutes).
4. **Mono**: the Echo Show 5 has one speaker. Render stereo and sum to mono, or add a mono flag that skips the
   right channel's noise and filters.

**CPU budget**: on a desktop CPU, Node renders the slowest scene (brook) at about 40× real time and the others at
55–95×. The Echo Show 5's quad Cortex-A53 is roughly 6–10× slower per core, which would put the brook at
roughly 15–25% of one core. Measure on the device before tuning further.

## Open questions for listening

- Which recording is "the" sound? The roof recordings differ a lot (heard from inside a shed, the roof drums low;
  from outside it is all bright ticks). Point at the one closest to what you want and the scene can be fitted to it.
- Small speaker: the Echo Show 5 reproduces little below ~150 Hz. Thunder and surf live at 100–400 Hz, so they may
  need a "small speaker" voicing (less sub-bass, more low-mid) that we check on the device.
- Thunder for sleep: how loud and how sudden may a near strike be? The loudness and closeness sliders cover it, but
  the defaults matter.
- Which sliders end up in the app's settings? Probably one or two per scene (amount, variation), with the rest fixed
  at values we choose here.
