#!/usr/bin/env python3
"""Measures WAVs the same way, so a synthesized scene can be compared with real recordings (numpy only).

    ./fetch_refs.sh
    node render.js rain 150 --seed 3 --out /tmp/rain.wav
    python3 analyze.py refs/roof_*.wav /tmp/rain.wav

Columns:
  octave bands   level of each octave (63 Hz .. 16 kHz) relative to the whole, dB: the overall tone.
  grain          spread (dB) of 1 ms loudness in 2-8 kHz around its 100 ms average. Real rain, streams and surf
                 measure about 2-3 (dense, overlapping events, close to plain noise); higher means sparser, spikier
                 events that sound synthetic. A close-miked trickle can be much higher.
  peak99         99th percentile of the same, dB: how far the biggest events stick out.
  hits/s, prom   onsets per second in 1-8 kHz, and their median height above the local level (dB).
  drop20         median fall 20 ms after an onset (dB): short = clicky, long = ringing.
Skips the first 5 s and measures up to 120 s.
"""
import sys
import wave

import numpy as np

BANDS = [63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]


def load(path, start=5, dur=120):
    w = wave.open(path)
    sr = w.getframerate()
    x = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).reshape(-1, w.getnchannels()).astype(float) / 32768
    m = x.mean(1)[int(start * sr):int((start + dur) * sr)]
    return m / (np.sqrt((m ** 2).mean()) + 1e-12), sr


def octaves(m, sr, n=4096):
    seg = m[:len(m) // n * n].reshape(-1, n) * np.hanning(n)
    p = (np.abs(np.fft.rfft(seg, axis=1)) ** 2).mean(0)
    f = np.fft.rfftfreq(n, 1 / sr)
    tot = p.sum()
    return [10 * np.log10(p[(f >= c / 2 ** 0.5) & (f < c * 2 ** 0.5)].sum() / tot + 1e-12) for c in BANDS]


def bandpass(m, sr, lo, hi):
    x = np.fft.rfft(m)
    f = np.fft.rfftfreq(len(m), 1 / sr)
    x[(f < lo) | (f > hi)] = 0
    return np.fft.irfft(x, len(m))


def frames_db(b, sr, ms):
    h = int(sr * ms / 1000)
    return 10 * np.log10((b[:len(b) // h * h].reshape(-1, h) ** 2).mean(1) + 1e-12)


def grain(m, sr):
    e = frames_db(bandpass(m, sr, 2000, 8000), sr, 1)
    d = (e - np.convolve(e, np.ones(100) / 100, 'same'))[100:-100]
    return d.std(), np.percentile(d, 99)


def hits(m, sr):
    le = frames_db(bandpass(m, sr, 1000, 8000), sr, 2)
    med = np.convolve(le, np.ones(250) / 250, 'same')
    rise = np.diff(le, prepend=le[0])
    keep, last = [], -99
    for i in np.where((rise > 4) & (le > med + 6))[0]:
        if i - last > 5:
            keep.append(i)
            last = i
    keep = [i for i in keep if i + 12 < len(le)]
    prom = np.median([le[i:i + 3].max() - med[i] for i in keep]) if keep else 0
    drop = np.median([le[i:i + 3].max() - le[i + 10] for i in keep]) if keep else 0
    return len(keep) / (len(m) / sr), prom, drop


def main(paths):
    print(f"{'file':18}" + ''.join(f'{b if b < 1000 else str(b // 1000) + "k":>6}' for b in BANDS) + '   grain peak99  hits/s  prom drop20')
    for p in paths:
        m, sr = load(p)
        g, g99 = grain(m, sr)
        rate, prom, drop = hits(m, sr)
        name = p.rsplit('/', 1)[-1].rsplit('.', 1)[0]
        print(f'{name[:18]:18}' + ''.join(f'{v:6.1f}' for v in octaves(m, sr)) + f'   {g:5.2f} {g99:6.1f}  {rate:6.1f} {prom:5.1f} {drop:6.1f}')


if __name__ == '__main__':
    main(sys.argv[1:])
