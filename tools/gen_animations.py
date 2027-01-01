#!/usr/bin/env python3
"""Turn the block front sprites into animated pulse strips.

Each <id>_front.png becomes a vertical frame strip whose accent pixels (the gold vault trim, the
teal market line, the amber pins, the shop lamp) breathe in brightness -- HSV value only, so the
colour never washes out. Frame 0 is the sprite as tools/gen_textures.py draws it: the base is drawn
again on every run and never read back from the finished file, which keeps the script idempotent. The
whole strip is then finished once by tools/neroland_style.py, so all its frames share one shading. A
sibling <id>_front.png.mcmeta carries the frametime so the atlas animates it with no model or Java
change.

Run after tools/gen_textures.py:  python tools/gen_animations.py
"""

from pathlib import Path
import colorsys
import json
import math

from gen_textures import draw_blocks, save_block_rows

BLOCK = Path(__file__).resolve().parents[1] / "common" / "src" / "main" / "resources" / "assets" \
    / "neroeconomy" / "textures" / "block"

# name, frames, frametime (ticks), amplitude, hue window (or None for every accent)
PULSE = [
    ("bank_terminal_front", 8, 3, 0.28, (0.06, 0.18)),
    ("trading_terminal_front", 8, 3, 0.28, (0.32, 0.58)),
    ("market_board_front", 8, 3, 0.24, (0.00, 0.18)),
    ("player_shop_front", 8, 3, 0.20, (0.02, 0.18)),
    ("auto_trader_front", 8, 3, 0.26, (0.06, 0.48)),
    ("exchange_terminal_front", 8, 3, 0.26, (0.06, 0.18)),
    ("merchant_stall_front", 8, 3, 0.20, (0.06, 0.18)),
    ("company_registry_front", 8, 3, 0.20, (0.10, 0.18)),
]


def write_mcmeta(path, frametime):
    # CRLF, like every other tracked text file in the working tree, so a regeneration changes nothing.
    with open(str(path) + ".mcmeta", "w", encoding="utf-8", newline="\r\n") as fh:
        json.dump({"animation": {"frametime": frametime}}, fh, indent=2)
        fh.write("\n")


# --------------------------------------------------------------- pulse

def accent_mask(rows, hue):
    """Saturated, brighter-than-median pixels inside the hue window."""
    values = [max(p[:3]) / 255 for row in rows for p in row if p[3]]
    median = sorted(values)[len(values) // 2] if values else 0.5
    mask = []
    for y, row in enumerate(rows):
        for x, (r, g, b, a) in enumerate(row):
            if not a:
                continue
            h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            if s > 0.32 and v > max(0.42, median * 1.05) and (hue is None or hue[0] <= h <= hue[1]):
                mask.append((x, y))
    return mask


def lit(pixel, factor):
    r, g, b, a = pixel
    h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
    v = min(1.0, v * factor)
    s = min(1.0, s * (1.0 + 0.12 * (factor - 1)))
    r, g, b = (int(c * 255) for c in colorsys.hsv_to_rgb(h, s, v))
    return (r, g, b, a)


def pulse_strip(base, frames, amplitude, hue):
    mask = accent_mask(base, hue)
    strip = []
    for i in range(frames):
        factor = 1.0 + amplitude * math.sin(2 * math.pi * i / frames)
        frame = [list(row) for row in base]
        if abs(factor - 1.0) > 1e-9:  # frame 0 stays the sprite as drawn
            for (x, y) in mask:
                frame[y][x] = lit(frame[y][x], factor)
        strip.extend(frame)
    return strip, len(mask)


def main():
    made = []
    drawn = draw_blocks()
    for name, frames, frametime, amplitude, hue in PULSE:
        path = BLOCK / f"{name}.png"
        strip, lit_pixels = pulse_strip(drawn[name], frames, amplitude, hue)
        save_block_rows(path, strip)
        write_mcmeta(path, frametime)
        made.append(f"{name} (pulse {frames}f @{frametime}, {lit_pixels} accent px)")
    print(f"animated {len(made)} textures:")
    for entry in made:
        print("  ", entry)


if __name__ == "__main__":
    main()
