#!/usr/bin/env python3
"""The Neroland block style, as one finishing step for block textures.

The same file is kept in every Neroland mod (tools/neroland_style.py). It needs Pillow only.

What it does to a block texture:
  * Every pixel keeps its own colour (hue and saturation). A block never changes what colour it is.
  * Shading gets one fixed curve: brighter middle tones and a little more contrast. The curve is the same
    for every texture, so faces, on and off states and joining tiles of one block still match.
  * On grey machine textures the fine random speckle is calmed, drawn edges stay.
  * Left exactly as they are: natural blocks (ores, stone, soil, plants, wood), see-through textures (glass,
    fluids), glow layers, screens and masks the game tints.

A finished PNG carries the text chunk "neroland:style", so the step is never applied twice.

Use from a generator:   from neroland_style import save_block;  save_block(img, path)
Use from a shell:       python3 tools/neroland_style.py            finish every unmarked block texture
                        python3 tools/neroland_style.py --check    fail if a block texture is not finished
"""
import colorsys
import glob
import math
import os
import re
import sys

from PIL import Image
from PIL.PngImagePlugin import PngInfo

MARK = "neroland:style"
VERSION = "4"

# namespace: (hue of the mod colour, saturation scale). For hand-drawn lights and trim; finish() never
# changes a colour.
MOD_COLOURS = {
    "nerolandcore": (357, 1.0), "nerotech": (28, 1.0), "neropower": (54, 1.0), "nerospace": (300, 0.9),
    "neroagriculture": (118, 0.9), "nerologistics": (176, 1.0), "nerostorage": (30, 0.55), "neroships": (212, 0.9),
    "neromaps": (236, 0.8), "nerotrophies": (262, 0.8), "neroarcade": (318, 1.0), "neroevents": (338, 0.8),
    "nerodecor": (200, 0.25), "nerosecurity": (12, 1.0), "nerofactions": (282, 0.9), "neroeconomy": (44, 1.0),
    "neroquests": (40, 0.4), "neroruins": (150, 0.45), "nerocolonies": (16, 0.6), "nerocompanion": (160, 0.6),
    "nerocreatures": (88, 0.95), "neronotes": (192, 1.0), "nerocoasters": (72, 0.95),
}

# Names that are left exactly as they are: the world's own blocks.
NATURAL = re.compile(
    r"(^|_)(ore|stone|rock|basalt|ice|regolith|sand|sandstone|dirt|soil|gravel|ash|ashstone|crust|chondrite|"
    r"anorthosite|permafrost|log|leaves|planks|grass|moss|snow|crystal|shard|cobble|slate|clay|mud|dust|turf|"
    r"bark|wood|sapling|flower|crop|stage\d*|plant|vine|coral|cloudstone|salt|terrain|frost|geyser|fungus|spore|pod|nest|egg|lichen|glowcap|penitente|"
    r"pocket|hydrogen)(_|$|\d)")
# Machines whose names contain a natural word are still machines.
BUILT = re.compile(r"(landing|reclaimer|processor|tower|controller|scanner|vitrifier|oxygen_plant|generator|machine|drill|grower|habitat|terminal|hull|panel)")
# Masks and screens: the game tints or lights these itself.
MASK = re.compile(r"(^|_)(tint|mask|overlay|shimmer|flare|blur|smear|ghost|ink|screen|fill|glow|emissive|led)"
                  r"(_|$|\d)")
MAX_WIDTH = 64  # wider sheets are not block faces


def is_finished(img):
    return MARK in getattr(img, "info", {})


def kept(name, namespace=""):
    """True when a texture of this name is left exactly as it is."""
    if NATURAL.search(name) and not BUILT.search(name):
        return True
    if MASK.search(name):
        return True
    return namespace == "nerospace" and "alien_" in name


def finish(img, name, namespace):
    """Returns the finished RGBA image. `name` is the file name without folder or extension."""
    img = img.convert("RGBA")
    w, h = img.size
    if w > MAX_WIDTH or kept(name, namespace):
        return img

    raw = img.tobytes()
    src = [tuple(raw[i:i + 4]) for i in range(0, len(raw), 4)]
    n = w * h
    op = [p[3] > 8 for p in src]
    if not any(op):
        return img
    if sum(1 for p in src if 8 < p[3] < 248) > 0.04 * sum(op):
        return img  # see-through: glass, fluids, glows
    H = [0.0] * n
    S = [0.0] * n
    V = [0.0] * n
    L = [0.0] * n
    for i, (r, g, b, _a) in enumerate(src):
        hh, ss, vv = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
        H[i], S[i], V[i] = hh * 360.0, ss, vv
        L[i] = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
    count = sum(op)
    grey = [S[i] < 0.10 or V[i] < 0.12 for i in range(n)]
    machine = sum(1 for i in range(n) if op[i] and grey[i]) / count >= 0.6

    if machine:  # calm the fine random speckle, keep drawn edges
        calm = list(L)
        for y in range(h):
            for x in range(w):
                i = y * w + x
                if not grey[i]:
                    continue
                nb = sorted((L[y * w + max(x - 1, 0)], L[y * w + min(x + 1, w - 1)],
                             L[max(y - 1, 0) * w + x], L[min(y + 1, h - 1) * w + x], L[i]))
                med = nb[2]
                if abs(L[i] - med) < 0.07:
                    calm[i] = med * 0.75 + L[i] * 0.25
        L2 = calm
    else:
        L2 = L

    # One fixed tone curve for every texture: the same shade always becomes the same shade, so the faces of a
    # block, its on and off states and tiles that join up still match each other afterwards.
    gamma = 0.82
    NL = [0.0] * n
    for i in range(n):
        t = min(1.0, max(0.0, L2[i])) ** gamma
        t = t * t * (3 - 2 * t) * 0.35 + t * 0.65  # gentle S curve
        NL[i] = t

    out = []
    for i in range(n):
        if not op[i]:
            out.append((0, 0, 0, 0))
            continue
        v2 = min(1.0, max(0.0, V[i] * (NL[i] / max(L2[i], 0.01) if L2[i] > 0.01 else 1.0)))
        r, g, b = colorsys.hsv_to_rgb((H[i] % 360) / 360.0, S[i], v2)
        a = src[i][3]
        out.append((int(min(1.0, max(0.0, r)) * 255 + 0.5), int(min(1.0, max(0.0, g)) * 255 + 0.5),
                    int(min(1.0, max(0.0, b)) * 255 + 0.5), a))
    res = Image.new("RGBA", (w, h))
    res.putdata(out)
    return res


def _namespace_of(path):
    m = re.search(r"assets[/\\]([a-z0-9_]+)[/\\]textures", path.replace("\\", "/"))
    return m.group(1) if m else ""


def save_block(img, path, namespace=None):
    """Finishes a block texture and writes it, marked as finished."""
    name = os.path.splitext(os.path.basename(path))[0]
    ns = namespace or _namespace_of(path)
    done = img if is_finished(img) else finish(img, name, ns)
    info = PngInfo()
    info.add_text(MARK, VERSION)
    done.save(path, pnginfo=info)


def block_textures(root):
    pattern = os.path.join(root, "common", "src", "main", "resources", "assets", "*", "textures", "block", "**", "*.png")
    return sorted(glob.glob(pattern, recursive=True))


def main(argv):
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    check = "--check" in argv
    todo = []
    for path in block_textures(root):
        with Image.open(path) as im:
            if not is_finished(im):
                todo.append(path)
    if check:
        for path in todo:
            print("not finished:", os.path.relpath(path, root))
        print("%d block texture(s) not finished" % len(todo))
        return 1 if todo else 0
    for path in todo:
        with Image.open(path) as im:
            im.load()
            save_block(im, path)
    print("finished %d block texture(s)" % len(todo))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
