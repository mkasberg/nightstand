#!/usr/bin/env python3
"""Builds the holiday backgrounds in app/src/main/assets/holidays from full paintings.

Each painting is placed against the right edge at full height and its left edge fades into a dark tone taken
from the painting itself, which leaves the left of the screen clear for the clock (see HolidayClock in
ClockScreen.kt). Put the originals, listed in backgrounds/CREDITS.md, in backgrounds/originals/holidays/<name>.jpg
(not in git). Needs Pillow and numpy.

Usage: tools/make_holiday_images.py [name ...]
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "backgrounds/originals/holidays"
OUT = ROOT / "app/src/main/assets/holidays"
W, H = 960, 480

# name: (width on screen, vertical focus 0 top..1 bottom, trim (left, top, right, bottom), fade px, cut from right px)
PAINTINGS = {
    "mary-mother-of-god": (480, 0.10, (0.01, 0.01, 0.01, 0.01), 140, 0),
    "epiphany": (480, 0.42, (0.01, 0.01, 0.01, 0.01), 140, 0),
    "joseph": (500, 0.30, (0.01, 0.01, 0.01, 0.01), 130, 0),
    "annunciation": (470, 0.93, (0.01, 0.01, 0.01, 0.01), 120, 0),
    "easter": (520, 0.0, (0.01, 0.01, 0.01, 0.02), 150, 0),
    "ascension": (500, 0.27, (0.02, 0.0, 0.02, 0.0), 170, 0),
    "pentecost": (816, 0.5, (0, 0, 0, 0), 400, 75),
    "trinity": (777, 0.5, (0, 0, 0, 0), 260, 100),
    "corpus-christi": (730, 0.5, (0, 0, 0, 0), 400, 90),
    "sacred-heart": (460, 0.55, (0.01, 0.01, 0.01, 0.03), 130, 0),
    "john-the-baptist": (681, 0.5, (0, 0, 0, 0), 300, 0),
    "peter-and-paul": (480, 0.0, (0.01, 0.01, 0.01, 0.01), 130, 0),
    "assumption": (520, 0.0, (0.01, 0.01, 0.01, 0.01), 150, 0),
    "all-saints": (500, 0.12, (0.01, 0.01, 0.01, 0.01), 140, 0),
    "christ-the-king": (520, 0.0, (0.03, 0.01, 0.03, 0.02), 140, 0),
    "immaculate-conception": (440, 0.04, (0.01, 0.01, 0.01, 0.01), 150, 0),
    "christmas": (562, 0.5, (0, 0, 0, 0), 150, 0),
}


def darken_arch_corners(im):
    """Rembrandt's panel is arched: replace the white corners outside the arch with near-black."""
    marker = (255, 0, 255)
    flooded = im.copy()
    for x in (0, im.width - 1):
        ImageDraw.floodfill(flooded, (x, 0), marker, thresh=90)
    mask = Image.fromarray(((np.asarray(flooded) == marker).all(2) * 255).astype("uint8"))
    im.paste((30, 26, 24), (0, 0), mask.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(2)))


def build(name):
    width, focus, trim, fade, cut = PAINTINGS[name]
    im = Image.open(SRC / f"{name}.jpg").convert("RGB")
    if name == "ascension":
        darken_arch_corners(im)
    w, h = im.size
    im = im.crop((int(trim[0] * w), int(trim[1] * h), int(w - trim[2] * w), int(h - trim[3] * h)))
    scale = max(width / im.width, H / im.height)
    im = im.resize((round(im.width * scale), max(H, round(im.height * scale))), Image.LANCZOS)
    top = round((im.height - H) * focus)
    art = np.asarray(im.crop((0, top, im.width - cut, top + H))).astype(float)

    edge = np.median(art[:, : int(art.shape[1] * 0.12)].reshape(-1, 3), axis=0)
    tone = edge * min(1, 30 / max(edge.mean(), 1))  # equally dark for every painting
    ramp = np.clip(np.arange(art.shape[1]) / fade, 0, 1)
    ramp = (ramp * ramp * (3 - 2 * ramp))[None, :, None]
    canvas = np.ones((H, W, 3)) * tone
    canvas[:, W - art.shape[1]:] = art * ramp + tone * (1 - ramp)
    OUT.mkdir(parents=True, exist_ok=True)
    Image.fromarray(canvas.clip(0, 255).astype("uint8")).save(OUT / f"{name}.jpg", quality=90, optimize=True)


if __name__ == "__main__":
    for n in sys.argv[1:] or PAINTINGS:
        build(n)
