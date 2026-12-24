#!/usr/bin/env python3
"""Generate Slipstream's particle sprites.

Run from the repository root:

    python3 tools/generate_particles.py

Writes into src/main/resources/assets/slipstream/textures/particle/. Deterministic, so rerunning
it produces byte identical files and leaves the working tree unchanged. Standard library only.

Two rules every sprite follows:

- White RGB, with the shape carried entirely in alpha. Tinting multiplies, so this is what lets one
  sprite serve every colour.
- No fading over the frames. AirflowParticle owns opacity. Minecraft's particle shader discards
  anything under 10% alpha, so fading in both places made effects vanish at about half their life.

Ribbons and streaks run along the x axis, because AirflowParticle turns that axis to face along the
direction of travel.
"""

import math
import os
import struct
import zlib

OUT = os.path.join(
    "src", "main", "resources", "assets", "slipstream", "textures", "particle"
)


def write_png(path, pixels):
    """pixels is a square list of rows of alpha values in 0..1."""
    size = len(pixels)
    raw = bytearray()
    for row in pixels:
        raw.append(0)  # filter type 0, none
        for alpha in row:
            raw += bytes((255, 255, 255, max(0, min(255, int(round(alpha * 255))))))

    def chunk(tag, data):
        out = struct.pack(">I", len(data)) + tag + data
        return out + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)  # 8 bit RGBA
    with open(path, "wb") as handle:
        handle.write(
            b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", header)
            + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
            + chunk(b"IEND", b"")
        )
    print("wrote", path)


def render(size, shade):
    """Samples shade(u, v) at every pixel centre, u and v in -1..1."""
    step = 2.0 / size
    coords = [(i + 0.5) * step - 1.0 for i in range(size)]
    return [[shade(u, v) for u in coords] for v in coords]


def smoothstep(low, high, value):
    t = max(0.0, min(1.0, (value - low) / (high - low)))
    return t * t * (3.0 - 2.0 * t)


def lattice(ix, iy, seed):
    """Repeatable pseudo random value in 0..1 for a lattice point."""
    n = (ix * 374761393 + iy * 668265263 + seed * 974711) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def noise(x, y, seed):
    ix, iy = math.floor(x), math.floor(y)
    fx, fy = smoothstep(0, 1, x - ix), smoothstep(0, 1, y - iy)
    top = lattice(ix, iy, seed) * (1 - fx) + lattice(ix + 1, iy, seed) * fx
    low = lattice(ix, iy + 1, seed) * (1 - fx) + lattice(ix + 1, iy + 1, seed) * fx
    return top * (1 - fy) + low * fy


def fbm(x, y, seed):
    return (
        0.55 * noise(x, y, seed)
        + 0.30 * noise(x * 2, y * 2, seed + 1)
        + 0.15 * noise(x * 4, y * 4, seed + 2)
    )


def ring_noise(angle, frequency, seed):
    """Noise that joins up with itself after a full turn."""
    return fbm(math.cos(angle) * frequency + 8, math.sin(angle) * frequency + 8, seed)


def ribbon(frame, frames):
    """One length of vapour trail. It overlaps its neighbours, so both ends fade out softly.

    Starts as a crisp thread, then widens and frays as the air it marks slows down.
    """
    t = frame / (frames - 1)
    width = 0.024 + 0.080 * t

    def shade(u, v):
        ends = math.cos(u * math.pi / 2) ** 1.4
        wander = 0.06 * t * math.sin(u * 5.0 + 1.0)
        core = math.exp(-(((v - wander) / width) ** 2))
        fray = 1.0 - 0.75 * t * smoothstep(0.35, 0.65, fbm(u * 5 + 9, v * 9 + 9, 11))
        return ends * core * fray

    return render(128, shade)


def streak(frame, frames):
    """A speed line: bright head, long tapering tail. Each frame is thinner than the last."""
    t = frame / (frames - 1)
    width = 0.050 - 0.020 * t

    def shade(u, v):
        along = smoothstep(-1.0, 0.55, u) * (1.0 - smoothstep(0.70, 0.98, u))
        taper = width * (0.35 + 0.65 * smoothstep(-1.0, 0.6, u))
        return along * math.exp(-((v / taper) ** 2))

    return render(64, shade)


def swirl_ring(frame, frames):
    """A vortex seen end on: a bright hoop with arms curling in behind it."""
    t = frame / (frames - 1)

    def shade(u, v):
        r = math.hypot(u, v)
        angle = math.atan2(v, u)
        width = 0.085 - 0.035 * t
        hoop = math.exp(-(((r - 0.80) / width) ** 2))
        hoop *= 0.55 + 0.45 * math.cos(3 * angle + 0.8)
        arms = math.cos(3 * angle - 9.0 * r + 1.6 * t)
        arms = smoothstep(0.55, 1.0, arms) * smoothstep(0.30, 0.75, r)
        arms *= 1.0 - smoothstep(0.78, 0.92, r)
        return min(1.0, hoop + (0.65 - 0.35 * t) * arms)

    return render(64, shade)


def foam_ring(frame, frames):
    """Foam spreading over the water. Solid at first, then it breaks into flecks."""
    t = frame / (frames - 1)

    def shade(u, v):
        r = math.hypot(u, v)
        angle = math.atan2(v, u)
        edge = 0.76 + 0.12 * (ring_noise(angle, 2.0, 31) - 0.5)
        outer = math.exp(-(((r - edge) / (0.13 - 0.07 * t)) ** 2))
        flecks = 0.8 * smoothstep(0.55, 0.68, fbm(u * 6 + 9, v * 6 + 9, 51))
        flecks *= (1.0 - smoothstep(edge - 0.15, edge, r)) * (1.0 - 0.6 * t)
        gaps = smoothstep(0.30 + 0.22 * t, 0.42 + 0.22 * t, fbm(u * 4 + 9, v * 4 + 9, 41))
        return min(1.0, outer * gaps + flecks)

    return render(32, shade)


def droplet(variant, _):
    """A small bead of water, longer than it is tall so it stretches along its flight."""
    long, tall = ((0.80, 0.34), (0.62, 0.42), (0.95, 0.24), (0.48, 0.44))[variant]

    def shade(u, v):
        # Fatter at the leading end, like a falling drop.
        r = math.hypot(u / long, v / (tall * (1.0 + 0.45 * u)))
        body = 1.0 - smoothstep(0.80, 1.05, r)
        rim = 0.60 + 0.40 * smoothstep(0.35, 0.85, r)
        glint = math.exp(-(((u - 0.25 * long) / 0.18) ** 2 + ((v + 0.3 * tall) / 0.14) ** 2))
        return body * min(1.0, rim + glint)

    return render(16, shade)


def puff(variant, _):
    """A torn scrap of mist or dust. Lumpy, because an even blob reads as a smudge."""
    seed = 60 + variant * 7

    def shade(u, v):
        r = math.hypot(u, v)
        angle = math.atan2(v, u)
        edge = 0.62 + 0.50 * (ring_noise(angle, 1.6, seed) - 0.5)
        body = 1.0 - smoothstep(edge * 0.35, edge + 0.22, r)
        return body * (0.45 + 0.75 * fbm(u * 2.6 + 9, v * 2.6 + 9, seed + 3))

    return render(32, shade)


SPRITES = (
    ("ribbon", ribbon, 8),
    ("streak", streak, 4),
    ("swirl_ring", swirl_ring, 6),
    ("foam_ring", foam_ring, 6),
    ("droplet", droplet, 4),
    ("puff", puff, 4),
)


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, maker, frames in SPRITES:
        for frame in range(frames):
            write_png(os.path.join(OUT, "%s_%d.png" % (name, frame)), maker(frame, frames))


if __name__ == "__main__":
    main()
