#!/usr/bin/env python3
"""Synthesizes the bundled alarm sounds into app/src/main/res/raw/ (original work, released as CC0).

Standard library only for synthesis; ffmpeg encodes the WAV to OGG Vorbis (falls back to WAV if missing).
Every sound is 44.1 kHz mono and renders into a circular buffer (tails wrap around the end), so it loops
without a click.

    python3 tools/generate_sounds.py
"""
import math
import random
import shutil
import struct
import subprocess
import sys
import tempfile
import wave
from pathlib import Path

RATE = 44100
OUT = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "res" / "raw"


class Loop:
    """A circular mono buffer: anything written past the end wraps to the start."""

    def __init__(self, seconds):
        self.n = int(seconds * RATE)
        self.buf = [0.0] * self.n

    def add(self, start, samples):
        i = int(start * RATE)
        for k, v in enumerate(samples):
            self.buf[(i + k) % self.n] += v

    def to_wav(self, path, peak=0.8):
        m = max(abs(v) for v in self.buf) or 1.0
        g = peak / m
        with wave.open(str(path), "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(RATE)
            w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, v * g)) * 32767)) for v in self.buf))


def tone(freq, dur, partials, decay, attack=0.005):
    """Sum of sine partials [(ratio, amp)] with an exponential decay."""
    n = int(dur * RATE)
    out = []
    for k in range(n):
        t = k / RATE
        env = math.exp(-decay * t) * min(1.0, t / attack)
        out.append(env * sum(a * math.sin(2 * math.pi * freq * r * t) for r, a in partials))
    return out


def note(semitones_from_a4):
    return 440.0 * 2 ** (semitones_from_a4 / 12)


def soft_chime():
    """Rising bell-like arpeggio, repeated with a pause. 8 s."""
    loop = Loop(8.0)
    bell = [(1, 1.0), (2.01, 0.35), (3.0, 0.15), (4.2, 0.08)]
    for rep, base in enumerate((0.0, 4.0)):
        for i, s in enumerate((-9, -5, -2, 3, 7)):  # C5 E5 G5 C6 E6
            loop.add(base + i * 0.38, tone(note(s), 3.0, bell, decay=1.8))
    return loop


def marimba():
    """Wooden pentatonic phrase. 6 s."""
    loop = Loop(6.0)
    wood = [(1, 1.0), (3.9, 0.45), (9.2, 0.12)]
    phrase = [(0.0, -9), (0.25, -7), (0.5, -4), (0.75, -2), (1.0, 0), (1.5, -4), (1.75, 0), (2.0, 3),
              (3.0, 3), (3.25, 0), (3.5, -4), (3.75, 0), (4.0, -2), (4.5, -7), (4.75, -4), (5.0, -9)]
    for t, s in phrase:
        loop.add(t, tone(note(s), 1.2, wood, decay=7.0, attack=0.002))
    return loop


def classic_beep():
    """Four soft digital beeps, then a pause. 3 s."""
    loop = Loop(3.0)
    for i in range(4):
        n = int(0.14 * RATE)
        beep = []
        for k in range(n):
            t = k / RATE
            env = min(1.0, t / 0.01, (0.14 - t) / 0.02)
            beep.append(env * (math.sin(2 * math.pi * 1760 * t) + 0.2 * math.sin(2 * math.pi * 3520 * t)))
        loop.add(0.1 + i * 0.22, beep)
    return loop


def morning_birds():
    """Chirping bird-like phrases made of gliding sine sweeps. 8 s."""
    rng = random.Random(7)
    loop = Loop(8.0)

    def chirp(f0, f1, dur, vibrato):
        n = int(dur * RATE)
        out, phase = [], 0.0
        for k in range(n):
            t = k / RATE
            p = t / dur
            f = f0 + (f1 - f0) * p + vibrato * math.sin(2 * math.pi * 38 * t)
            phase += 2 * math.pi * f / RATE
            env = math.sin(math.pi * p) ** 1.5
            out.append(env * (math.sin(phase) + 0.25 * math.sin(2 * phase)))
        return out

    t = 0.1
    while t < 7.3:
        for _ in range(rng.randint(3, 6)):
            f0 = rng.choice((2400, 2800, 3200, 3600))
            f1 = f0 + rng.choice((-900, -500, 600, 1100))
            dur = rng.uniform(0.06, 0.13)
            loop.add(t, chirp(f0, f1, dur, rng.choice((0, 120, 250))))
            t += dur + rng.uniform(0.04, 0.09)
        t += rng.uniform(0.5, 1.0)
    return loop


SOUNDS = {
    "sound_soft_chime": soft_chime,
    "sound_marimba": marimba,
    "sound_classic_beep": classic_beep,
    "sound_morning_birds": morning_birds,
}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    ffmpeg = shutil.which("ffmpeg")
    for name, make in SOUNDS.items():
        with tempfile.TemporaryDirectory() as tmp:
            wav = Path(tmp) / f"{name}.wav"
            make().to_wav(wav)
            if ffmpeg:
                dest = OUT / f"{name}.ogg"
                subprocess.run([ffmpeg, "-y", "-loglevel", "error", "-i", str(wav), "-ac", "1", "-ar", str(RATE),
                                "-c:a", "libvorbis", "-q:a", "4", str(dest)], check=True)
            else:
                dest = OUT / f"{name}.wav"
                shutil.copy(wav, dest)
        print(f"wrote {dest} ({dest.stat().st_size // 1024} KiB)")


if __name__ == "__main__":
    sys.exit(main())
