#!/usr/bin/env python3
"""The Neroland block style, as one finishing step for block textures.

The same file is kept in every Neroland mod (tools/neroland_style.py). It needs Pillow only.

What it does to a block texture:
  * Every pixel keeps its own colour (hue and saturation). A block never changes what colour it is.
    The one exception is small: the neon-cyan indicator lights of a machine take the colour of their mod
    (see LIGHTS below). The machine around them is not touched.
  * Shading gets one fixed curve: brighter middle tones and a little more contrast. The curve is the same
    for every texture, so faces, on and off states and joining tiles of one block still match.
  * On grey machine textures the fine random speckle is calmed, drawn edges stay.
  * Left exactly as they are: natural blocks (ores, stone, soil, plants, wood), see-through textures (glass,
    fluids), glow layers, screens and masks the game tints.

A finished PNG carries the text chunk "neroland:style", so the step is never applied twice.
The chunk reads "5" on a texture whose lights were recoloured and "4" on every other one.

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
VERSION = "4"         # the shading curve
LIGHTS_VERSION = "5"  # written instead on a texture whose lights took the mod colour

# namespace: (hue of the mod colour, saturation scale). Machine lights take this colour; nothing else does.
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

# LIGHTS. A machine's small neon-cyan lights take the mod colour. A light is every pixel of the cyan family on
# the face: the bright part, its dim teal halo and unlit teal cells, and the pale core that touches them. Only
# the hue changes; brightness, alpha and relative saturation stay. A texture is left alone when it is not a
# mostly grey machine face, when cyan covers more than LIGHT_MAX_SHARE of it (then cyan is the block's own
# colour), or when its name says what colour or material it is. Only the mods in LIGHT_MODS take part: each was
# looked at texture by texture. In the others cyan is the mod's own colour, the lights are windows or lenses,
# or the mod colour is too pale or too close to cyan to read as a light.
LIGHT_HUES = (163.0, 203.0)      # the neon-cyan family
LIGHT_MAX_SHARE = 0.15
LIGHT_MIN_GREY = 0.60
LIGHT_MODS = ("nerotech", "neropower", "neroagriculture", "nerocreatures", "neroevents")
LIGHT_COLOUR_WORD = re.compile(
    r"(^|_)(cyan|teal|aqua|turquoise|azure|blue|green|white|red|orange|yellow|purple|violet|magenta|pink|lime|"
    r"black|gray|grey|brown|gold|silver|amber)(_|$|\d)")
LIGHT_OWN_CYAN = re.compile(
    r"(glass|ice|water|fluid|flow|still|holo|screen|crystal|lamp|light|lantern|glow|neon|chroma|xertz|glacite|"
    r"gas|coolant|oxygen|plasma|void|alien|superconduct|cryo|brick|tile|plank|panel|plating|pillar|wall|floor|"
    r"slab|stairs|block_of|_block$|storage_block|ctm|connected)")
LIGHT_EXCLUDED = {  # namespace: names that never change, so every face and state of a block agrees
    "neroagriculture": (
        "kitchen_parts pantry_back pantry_front pantry_side "
    ),
    "nerocreatures": (
        "conservatory_heart_bottom "
    ),
    "neroevents": (
        "distress_beacon_collar distress_beacon_collar_cracked distress_beacon_side "
        "distress_beacon_side_active distress_beacon_side_active_1 distress_beacon_side_active_2 "
        "distress_beacon_side_active_3 event_console_back event_console_top "
    ),
    "neropower": (
        "phased_array_emitter_side turbine_spindle_collar turbine_stator "
    ),
    "nerotech": (
        "analytics_terminal analytics_terminal_top assembly_station assembly_station_front "
        "assembly_station_top auto_crafter_top battery_bank_top bio_generator bio_generator_top "
        "blast_foundry_front centrifuge centrifuge_back centrifuge_front centrifuge_top centrifuge_west "
        "chemical_processor chemical_processor_top collider_core_top control_console control_console_deck "
        "electrolyzer electrolyzer_top fuel_injector fuel_injector_top geothermal_generator "
        "geothermal_generator_top grid_controller grid_controller_top induction_charger "
        "induction_charger_front laser_etcher_front laser_etcher_inner nero_generator_front "
        "nero_generator_top plate_press_front plate_press_ram process_tank_top remediator remediator_boom "
        "remediator_top solar_array_front wind_turbine wind_turbine_front wind_turbine_top wireless_node "
        "wireless_node_top "
    ),
}


def is_finished(img):
    return MARK in getattr(img, "info", {})


def kept(name, namespace=""):
    """True when a texture of this name is left exactly as it is."""
    if NATURAL.search(name) and not BUILT.search(name):
        return True
    if MASK.search(name):
        return True
    return namespace == "nerospace" and "alien_" in name


def _light_pixels(src, w, h, name, namespace):
    """Returns (indexes of the pixels that are machine lights, the reason when there are none)."""
    colour = MOD_COLOURS.get(namespace)
    if colour is None or namespace not in LIGHT_MODS:
        return [], "lights keep their colour in this mod"
    if LIGHT_COLOUR_WORD.search(name) or LIGHT_OWN_CYAN.search(name):
        return [], "named as a colour, a light source or a building block"
    if name in LIGHT_EXCLUDED.get(namespace, "").split():
        return [], "excluded by name"
    n = w * h
    lo, hi = LIGHT_HUES
    opaque = 0
    grey = 0
    seeds = False
    strong = [False] * n  # saturated cyan family: lights, halos, unlit cells
    pale = [False] * n    # cyan-white: a light's core when it touches one
    fam = [False] * n     # any cyan family pixel with some colour
    for i, (r, g, b, a) in enumerate(src):
        if a <= 8:
            continue
        opaque += 1
        hh, ss, vv = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
        hh *= 360.0
        c = ss * vv
        family = lo <= hh <= hi
        fam[i] = family and ss >= 0.05 and vv >= 0.17
        if family and ss >= 0.38 and vv >= 0.17:
            strong[i] = True
            seeds = True
        elif family and vv >= 0.75 and ss >= 0.05:
            pale[i] = True
        elif c < 0.10 or vv < 0.16 or (c < 0.25 and 165.0 <= hh <= 265.0):
            grey += 1
    count = sum(strong)
    if not seeds or opaque < 8:
        return [], "no lights"
    if grey < LIGHT_MIN_GREY * opaque:
        return [], "not a mostly grey machine face"
    if count > LIGHT_MAX_SHARE * opaque:
        return [], "cyan is the block's own colour"
    lit = [i for i in range(n) if strong[i]]
    seen = set(lit)
    todo = list(lit)
    while todo:  # pale cores that touch a light, and each other
        i = todo.pop()
        x, y = i % w, i // w
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            xx, yy = x + dx, y + dy
            if 0 <= xx < w and 0 <= yy < h:
                j = yy * w + xx
                if pale[j] and j not in seen:
                    seen.add(j)
                    lit.append(j)
                    todo.append(j)
    if h > w and h % w == 0:  # animation strip: a light is the same pixels in every frame
        frame = w * w
        spots = set(i % frame for i in lit)
        for k in range(h // w):
            for p in spots:
                j = k * frame + p
                if fam[j] and j not in seen:
                    seen.add(j)
                    lit.append(j)
    if len(lit) > LIGHT_MAX_SHARE * opaque:
        return [], "cyan is the block's own colour"
    return lit, ""


def _relight(src, lit, namespace):
    """`src` with the light pixels in the mod colour. Brightness and alpha stay as they are."""
    hue, scale = MOD_COLOURS[namespace]
    out = list(src)
    for i in lit:
        r, g, b, a = src[i]
        _hh, ss, vv = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
        hh = hue
        if 40.0 <= hue <= 66.0:  # a dim yellow reads as olive: dim yellows lean to amber instead
            hh = hue - 26.0 * (1.0 - vv)
        r2, g2, b2 = colorsys.hsv_to_rgb((hh % 360.0) / 360.0, min(1.0, ss * scale), vv)
        out[i] = (int(r2 * 255 + 0.5), int(g2 * 255 + 0.5), int(b2 * 255 + 0.5), a)
    return out


def finish(img, name, namespace):
    """Returns the finished RGBA image. `name` is the file name without folder or extension."""
    return _finish(img, name, namespace)[0]


def _finish(img, name, namespace):
    """Returns (finished RGBA image, True when lights were recoloured)."""
    img = img.convert("RGBA")
    w, h = img.size
    if w > MAX_WIDTH or kept(name, namespace):
        return img, False

    raw = img.tobytes()
    src = [tuple(raw[i:i + 4]) for i in range(0, len(raw), 4)]
    n = w * h
    op = [p[3] > 8 for p in src]
    if not any(op):
        return img, False
    if sum(1 for p in src if 8 < p[3] < 248) > 0.04 * sum(op):
        return img, False  # see-through: glass, fluids, glows
    lit = _light_pixels(src, w, h, name, namespace)[0]
    if lit:
        relit = _relight(src, lit, namespace)
        lit = relit != src
        src = relit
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
    return res, bool(lit)


def _namespace_of(path):
    m = re.search(r"assets[/\\]([a-z0-9_]+)[/\\]textures", path.replace("\\", "/"))
    return m.group(1) if m else ""


def save_block(img, path, namespace=None):
    """Finishes a block texture and writes it, marked as finished."""
    name = os.path.splitext(os.path.basename(path))[0]
    ns = namespace or _namespace_of(path)
    if is_finished(img):
        done, version = img, img.info[MARK]
    else:
        done, lit = _finish(img, name, ns)
        version = LIGHTS_VERSION if lit else VERSION
    info = PngInfo()
    info.add_text(MARK, version)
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
