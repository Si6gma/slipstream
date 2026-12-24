#!/usr/bin/env python3
"""Generate Slipstream's particle sprites.

Run from the repository root:

    python3 tools/generate_particles.py

Writes into src/main/resources/assets/slipstream/textures/particle/. Deterministic, so rerunning
it produces byte identical files and leaves the working tree unchanged. Standard library only.

The sprites follow the rules vanilla's own particles do, so they sit in the game rather than on it:

- A pixel is there or it is not. No soft edges and no partial alpha.
- Two or three flat, nearly neutral shades, lit from above.
- Particles disappear by losing pixels from frame to frame, never by turning transparent.

Trails and gusts run along the x axis, because AirflowParticle turns that axis along the direction
of travel.
"""

import math
import os
import struct
import zlib

OUT = os.path.join(
    "src", "main", "resources", "assets", "slipstream", "textures", "particle"
)

LIGHT = (255, 255, 255)
MID = (217, 221, 230)
DARK = (174, 180, 196)


def write_png(path, canvas):
    raw = bytearray()
    for row in canvas:
        raw.append(0)  # filter type 0, none
        for shade in row:
            raw += bytes((*shade, 255)) if shade else bytes(4)

    def chunk(tag, data):
        out = struct.pack(">I", len(data)) + tag + data
        return out + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    size = len(canvas)
    header = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)  # 8 bit RGBA
    with open(path, "wb") as handle:
        handle.write(
            b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", header)
            + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
            + chunk(b"IEND", b"")
        )
    print("wrote", path)


def blank(size):
    return [[None] * size for _ in range(size)]


def scatter(x, y, seed):
    """Repeatable pseudo random value in 0..1 for a pixel."""
    n = (x * 374761393 + y * 668265263 + seed * 974711) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def trail(frame, frames):
    """A thread of disturbed air. Lengths are laid end to end, so it runs right across."""
    size = 32
    t = frame / (frames - 1)
    canvas = blank(size)
    for x in range(size):
        # Runs of a few pixels vanish together, so it breaks into dashes rather than into dust.
        # A few are missing from the start: an unbroken line reads as a solid beam up close.
        if scatter(x // 3, 0, 5) < 0.18 + 0.80 * t:
            continue
        # Pinned to the middle at both ends, or neighbouring lengths would not meet.
        sway = math.sin(math.pi * x / (size - 1)) * math.sin(2 * math.pi * x / size)
        y = size // 2 + round((0.8 + 2.0 * t) * sway)
        canvas[y][x] = LIGHT if scatter(x // 4, 2, 7) > 0.3 + 0.5 * t else MID
        if scatter(x // 4, 1, 6) > 0.72 + t:
            canvas[y + 1][x] = DARK
    return canvas


def gust_line(frame, frames):
    """A thin dash of wind."""
    size = 32
    canvas = blank(size)
    start, end = ((18, 28), (8, 29), (3, 27), (3, 15))[frame]
    for x in range(start, end):
        canvas[16][x] = LIGHT if x > start + 5 else MID
    return canvas


def gust_ring(frame, frames):
    """Air curling around a wake: three crescents that chase each other and wear thin."""
    size = 32
    t = frame / (frames - 1)
    canvas = blank(size)
    centre = (size - 1) / 2.0
    radius = 8.5 + 6.0 * t
    reach = 0.62 - 0.35 * t
    for y in range(size):
        for x in range(size):
            r = math.hypot(x - centre, y - centre)
            turn = (math.atan2(y - centre, x - centre) - 1.1 * t) % (2 * math.pi / 3)
            along = turn / (2 * math.pi / 3)
            if along > reach:
                continue
            thick = (1.7 - 1.0 * t) * math.sin(math.pi * along / reach) + 0.3
            if abs(r - radius) <= thick / 2 + 0.2:
                canvas[y][x] = MID if r >= radius - 0.2 else DARK
    return canvas


def foam_ring(frame, frames):
    """A ripple of foam. Whole at first, then flecks."""
    size = 32
    t = frame / (frames - 1)
    canvas = blank(size)
    centre = (size - 1) / 2.0
    radius = 6.0 + 8.5 * t
    for y in range(size):
        for x in range(size):
            r = math.hypot(x - centre, y - centre)
            if abs(r - radius) > 0.55:
                continue
            if scatter(x // 2, y // 2, 21) < 1.05 * t - 0.1:
                continue
            canvas[y][x] = LIGHT if scatter(x // 3, y // 3, 22) > 0.35 else MID
    return canvas


def droplet(variant, _):
    """A few pixels of water, like vanilla's splash."""
    canvas = blank(8)
    shapes = (
        ((3, 3, LIGHT), (3, 4, MID), (4, 4, DARK)),
        ((3, 3, MID), (4, 3, LIGHT), (3, 4, DARK), (4, 4, MID)),
        ((4, 2, LIGHT), (4, 3, MID), (3, 5, DARK)),
        ((3, 4, LIGHT), (5, 3, MID)),
    )
    for x, y, shade in shapes[variant]:
        canvas[y][x] = shade
    return canvas


def puff(frame, frames):
    """A small lumpy cloud: swells, then drops away pixel by pixel. Lit from above."""
    size = 16
    t = frame / (frames - 1)
    canvas = blank(size)
    grow = min(1.0, 0.45 + 1.4 * t)
    lumps = ((7.5, 7.5, 3.6), (4.9, 8.6, 2.5), (10.4, 8.4, 2.7), (8.8, 5.6, 2.4))
    for y in range(size):
        for x in range(size):
            inside = any(
                math.hypot(x - 7.5 - (cx - 7.5) * grow, y - 7.5 - (cy - 7.5) * grow) <= r * grow
                for cx, cy, r in lumps
            )
            if not inside or scatter(x, y, 33) < 1.7 * t - 0.75:
                continue
            level = y - 7.5 + (scatter(x, y, 34) - 0.5) * 1.6
            canvas[y][x] = LIGHT if level < 0.0 else MID if level < 2.0 * grow else DARK
    return canvas


SPRITES = (
    ("trail", trail, 8),
    ("gust_line", gust_line, 4),
    ("gust_ring", gust_ring, 7),
    ("foam_ring", foam_ring, 8),
    ("droplet", droplet, 4),
    ("puff", puff, 8),
)


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, maker, frames in SPRITES:
        for frame in range(frames):
            write_png(os.path.join(OUT, "%s_%d.png" % (name, frame)), maker(frame, frames))


if __name__ == "__main__":
    main()
