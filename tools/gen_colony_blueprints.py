#!/usr/bin/env python3
"""Generate NeroEconomy's colony building for NeroColonies: the Trading Post (a mod building).

Run from the repository root:

    python3 tools/gen_colony_blueprints.py           # write the JSON, then check it
    python3 tools/gen_colony_blueprints.py --check   # check the shipped JSON only (fails on drift)

NeroColonies (1.0.0+) builds blueprints another mod ships under ``data/<modid>/nerocolonies/blueprints/``.
NeroEconomy ships one chain there, the Trading Post, levels I to III, and an export sales file
(``data/neroeconomy/nerocolonies/export_sales/trading_post.json``, NeroColonies 1.0.0+) that makes a colony with a
finished Trading Post sell its export buffer on its own, through the colony beacon's own sale. Both are data only:
NeroEconomy never depends on NeroColonies, and nothing here gates a NeroEconomy block, recipe or item.

What it is: a market hall. Along its back wall stand NeroEconomy's terminals, all of them stateless windows onto
the economy of whoever uses them (they open that player's own Economy Hub and store nothing about anyone): a
Trading Terminal and a Market Board from level I, a Merchant Stall and a Bank Terminal from level II, a second
Merchant Stall and an Exchange Terminal at level III. A Merchant Stall stores only which Merchant House it shows.
The owned blocks (Player Shop, Auto-Trader) are never placed: a colony builder is not an owner.

The rules checked (``check``): the mod-building purity rule NeroColonies applies (only ``neroeconomy:``,
``nerolandcore:`` and ``nerocolonies:`` blocks plus air, only those namespaces as materials, at least one
material, never ``"stage": "founding"``, ``upgrade_to`` only inside ``neroeconomy``); every NeroEconomy block a
registered block with an item and one of the stateless terminals; NeroColonies' default size limits; a full floor;
a south entrance; a walkable way to every fitting; block light of at least 1 on every roofed cell a mob could stand
on (reachable or not); no floating block; upgrades never shrink; the fittings of a level standing on the same plot
cell, in the same state, in every higher level (an upgrade never replaces a block entity); more fittings per level;
a bill that rises per level; stage settled or growing; display names in ``en_us``; and the export sales file, one
entry per level with a rising ``items_per_sale``. ``--check`` also fails on drift.

Coordinates: x runs west -> east, z runs north -> south, y up. The FRONT is the +Z (south) side, where the
entrance is. Layer 0 is the floor. The plot of a chain is its top level's footprint; a lower level stands
centred on X and flush with the plot's south edge, as NeroColonies places an upgrade. Standard library only.
"""
import json
import math
import os
import sys
from collections import deque

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "common", "src", "main", "resources")
DATA = os.path.join(RES, "data", "neroeconomy", "nerocolonies")
OUT_DIR = os.path.join(DATA, "blueprints")
SALES_FILE = os.path.join(DATA, "export_sales", "trading_post.json")
LANG = os.path.join(RES, "assets", "neroeconomy", "lang", "en_us.json")
BLOCKSTATES = os.path.join(RES, "assets", "neroeconomy", "blockstates")
ITEMS = os.path.join(RES, "assets", "neroeconomy", "items")

OWN = "neroeconomy"
AIR = "minecraft:air"
MAX_W, MAX_H = 32, 40          # NeroColonies' default maxBlueprintFootprint / maxBlueprintHeight
CLEAR_UP_TO = 3                # unset cells up to this layer are air (clears the level below on upgrade)
LEVELS = (1, 2, 3)


def ne(s):
    return "neroeconomy:" + s


def core(s):
    return "nerolandcore:" + s


def rng(a, b):
    return range(min(a, b), max(a, b) + 1)


def block_id(state):
    return state.split("[")[0]


# --------------------------------------------------------------------------- blocks

# Building blocks: plain full cubes with no block entity, nothing that moves, spreads or ticks.
FLOOR = core("starsteel_block")
WALL = core("nero_alloy_block")
TRIM = core("starsteel_block")
WINDOW = core("plasma_glass_block")     # a steady block light of 4
SKYLIGHT = core("plasma_glass_block")   # the market hall's glass roof ridge
ROOF = core("nero_alloy_block")
LIGHT = core("void_crystal_block")      # a steady block light of 6

# The fittings: NeroEconomy's stateless terminals, each facing into the hall.
TRADING = ne("trading_terminal[facing=south]")
BOARD = ne("market_board[facing=south]")
STALL = ne("merchant_stall[facing=south]")
BANK = ne("bank_terminal[facing=south]")
EXCHANGE = ne("exchange_terminal[facing=south]")

# Safe to place unowned: each opens the user's own Economy Hub and stores nothing about any player (a Merchant
# Stall stores only which House it shows). Never the Player Shop or the Auto-Trader: those have an owner.
SAFE_FITTINGS = {ne("trading_terminal"), ne("market_board"), ne("merchant_stall"), ne("bank_terminal"),
                 ne("exchange_terminal")}
FIXTURES = SAFE_FITTINGS       # priced one for one, never move between levels, and reachable on foot

# --------------------------------------------------------------------------- the chain

H = 5                          # floor, three layers of room, roof
PLOT = (13, 11)
# Each level's footprint in plot cells: (x0, z0, x1, z1). Centred on X, flush with the south edge (z = 10).
FOOTPRINTS = {1: (2, 4, 10, 10), 2: (1, 2, 11, 10), 3: (0, 0, 12, 10)}
DOOR = (5, 7)                  # plot x range of the south doorway, every level
ROW = 5                        # plot z of the fitted row, against level I's north wall

# (level first placed, plot x, layer, plot z, state). The terminals line the back of the hall along z = ROW.
FITTINGS = [
    (1, 5, 1, ROW, TRADING), (1, 7, 1, ROW, BOARD),
    (2, 3, 1, ROW, STALL), (2, 9, 1, ROW, BANK),
    (3, 1, 1, ROW, EXCHANGE), (3, 11, 1, ROW, STALL),
]

NAMES = {1: "Trading Post I", 2: "Trading Post II", 3: "Trading Post III"}
STAGE = {1: "settled", 2: "growing", 3: "growing"}
# How many export items one automatic sale takes while this level is the colony's best selling building.
ITEMS_PER_SALE = {1: 32, 2: 64, 3: 128}


def bid_of(level):
    return "trading_post_%d" % level


class B:
    """A voxel grid of a fixed footprint. Unset cells at or below CLEAR_UP_TO are air, above are holes."""

    def __init__(self, w, d):
        self.w = w
        self.d = d
        self.c = {}

    def inside(self, x, z):
        return 0 <= x < self.w and 0 <= z < self.d

    def set(self, x, y, z, s):
        if not self.inside(x, z) or y < 0 or y >= H:
            raise SystemExit("cell (%d,%d,%d) outside %dx%dx%d" % (x, y, z, self.w, H, self.d))
        self.c[(x, y, z)] = s

    def get(self, x, y, z):
        return self.c.get((x, y, z))

    def fill(self, x0, y0, z0, x1, y1, z1, s):
        for x in rng(x0, x1):
            for y in rng(y0, y1):
                for z in rng(z0, z1):
                    self.set(x, y, z, s)


def y_window(x, z, w, d):
    """A window every other wall cell, never beside a corner and never in the south wall (the doorway's)."""
    if z == d - 1:
        return False
    if z == 0:
        return 2 <= x <= w - 3 and x % 2 == 0
    return 2 <= z <= d - 3 and z % 2 == 0


def hall(level):
    """One level of the Trading Post, in its own coordinates."""
    x0, z0, x1, z1 = FOOTPRINTS[level]
    w, d = x1 - x0 + 1, z1 - z0 + 1
    b = B(w, d)
    b.fill(0, 0, 0, w - 1, 0, d - 1, FLOOR)
    b.fill(0, 1, 0, w - 1, 3, d - 1, AIR)
    for x in range(w):
        for z in range(d):
            if x in (0, w - 1) or z in (0, d - 1):
                corner = x in (0, w - 1) and z in (0, d - 1)
                for y in (1, 2, 3):
                    b.set(x, y, z, TRIM if corner else WALL)
                if not corner and y_window(x, z, w, d):
                    b.set(x, 2, z, WINDOW)
            b.set(x, 4, z, ROOF)
    # A glass ridge down the middle of the roof, east to west, inside the trim.
    ridge = d // 2
    for x in range(1, w - 1):
        b.set(x, 4, ridge, SKYLIGHT)
    for x in range(w):
        b.set(x, 4, 0, TRIM)
        b.set(x, 4, d - 1, TRIM)
    for z in range(d):
        b.set(0, 4, z, TRIM)
        b.set(w - 1, 4, z, TRIM)
    for px in rng(*DOOR):
        for y in (1, 2):
            b.set(px - x0, y, d - 1, AIR)
    for tier, px, y, pz, state in FITTINGS:
        if tier <= level:
            if not (x0 < px < x1 and z0 < pz < z1):
                raise SystemExit("level %d: fitting %s at plot %d,%d is not inside the room" % (level, state, px, pz))
            b.set(px - x0, y, pz - z0, state)
    return b


# --------------------------------------------------------------------------- materials

def materials_for(states, lower_states):
    """The bill. Fittings are priced for what this level adds over the level below, one for one: the standing
    ones are kept, never re-laid. Lights and glass one for one; bulk building blocks at 45 % (rounded up), as
    NeroColonies prices its own. Largest first."""
    counts = {}
    for s in states:
        bid = block_id(s)
        if bid != AIR:
            counts[bid] = counts.get(bid, 0) + 1
    before = {}
    for s in lower_states:
        bid = block_id(s)
        if bid in FIXTURES:
            before[bid] = before.get(bid, 0) + 1
    out = []
    for bid, n in counts.items():
        if bid in FIXTURES:
            cnt = n - before.get(bid, 0)
        elif bid in (LIGHT, WINDOW):
            cnt = n
        else:
            cnt = max(1, int(math.ceil(n * 0.45)))
        if cnt > 0:
            out.append((bid, cnt))
    out.sort(key=lambda t: (-t[1], t[0]))
    return [{"item": bid, "count": cnt} for (bid, cnt) in out]


# --------------------------------------------------------------------------- emit

POOL = "#ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789$%&+=-~<>/|!?:;@,'`()[]{}"


def cells(b):
    grid = dict(b.c)
    for x in range(b.w):
        for z in range(b.d):
            for y in range(1, CLEAR_UP_TO + 1):
                grid.setdefault((x, y, z), AIR)
    return grid


def to_doc(level, b, lower_states):
    W, D = b.w, b.d
    grid = cells(b)
    states = sorted(set(grid.values()), key=lambda s: (s != AIR, s))
    palette = {}
    pool = [ch for ch in POOL if ch != "."]
    for s in states:
        palette[s] = "_" if s == AIR else pool.pop(0)
    layers = []
    for y in range(H):
        rows = []
        for z in range(D):
            rows.append("".join(palette[grid[(x, y, z)]] if (x, y, z) in grid else "." for x in range(W)))
        layers.append(rows)
    doc = {"name": "blueprint.neroeconomy.%s" % bid_of(level), "category": "civic", "stage": STAGE[level],
           "priority": 50 + level, "max": 1, "level": level}
    if level < 3:
        doc["upgrade_to"] = "neroeconomy:%s" % bid_of(level + 1)
    doc["capacity"] = {"housing": 0, "storage": 0, "jobs": 0}
    doc["palette"] = {ch: s for s, ch in sorted(palette.items(), key=lambda kv: kv[1])}
    doc["layers"] = layers
    doc["materials"] = materials_for(grid.values(), lower_states)
    doc["rotate"] = True
    return doc


def dumps(doc):
    lines = ["{"]
    keys = list(doc.keys())
    for i, k in enumerate(keys):
        v = doc[k]
        comma = "," if i < len(keys) - 1 else ""
        if k == "palette":
            lines.append('  "palette": {')
            items = list(v.items())
            for j, (ch, s) in enumerate(items):
                lines.append("    %s: %s%s" % (json.dumps(ch), json.dumps(s), "," if j < len(items) - 1 else ""))
            lines.append("  }" + comma)
        elif k == "layers":
            lines.append('  "layers": [')
            for j, layer in enumerate(v):
                lines.append("    [")
                for r, row in enumerate(layer):
                    lines.append("      %s%s" % (json.dumps(row), "," if r < len(layer) - 1 else ""))
                lines.append("    ]" + ("," if j < len(v) - 1 else ""))
            lines.append("  ]" + comma)
        elif k == "materials":
            lines.append('  %s: [' % json.dumps(k))
            for j, m in enumerate(v):
                lines.append("    %s%s" % (json.dumps(m), "," if j < len(v) - 1 else ""))
            lines.append("  ]" + comma)
        else:
            lines.append("  %s: %s%s" % (json.dumps(k), json.dumps(v), comma))
    lines.append("}")
    return "\n".join(lines) + "\n"


def sales_doc():
    """The export sales file: one entry per level, its items_per_sale rising with the level."""
    return {"buildings": [{"building": "neroeconomy:%s" % bid_of(level), "items_per_sale": ITEMS_PER_SALE[level]}
                          for level in LEVELS]}


def sales_dumps(doc):
    lines = ["{", '  "buildings": [']
    posts = doc["buildings"]
    for i, post in enumerate(posts):
        lines.append("    %s%s" % (json.dumps(post), "," if i < len(posts) - 1 else ""))
    lines.append("  ]")
    lines.append("}")
    return "\n".join(lines) + "\n"


# --------------------------------------------------------------------------- checks

ALLOWED_NS = (OWN, "nerolandcore", "nerocolonies")
MOD_AIR = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air"}
CORE_BLOCKS = {"nero_alloy_block", "starsteel_block", "plasma_glass_block", "void_crystal_block"}
LIGHTS = {core("void_crystal_block"): 6, core("plasma_glass_block"): 4}
STAGES = ("settled", "growing")
MAX_ITEMS_PER_SALE = 54 * 64   # NeroColonies' ExportSaleRules.MAX_ITEMS_PER_SALE


def grid_of(doc):
    pal = doc["palette"]
    g = {}
    for y, layer in enumerate(doc["layers"]):
        for z, row in enumerate(layer):
            for x, ch in enumerate(row):
                if ch in pal:
                    g[(x, y, z)] = pal[ch]
    return g


def dims(doc):
    L = doc["layers"]
    return len(L[0][0]), len(L[0]), len(L)


def passable(s):
    return s is None or block_id(s) in MOD_AIR


def stand_fn(g, W, D):
    def stand(x, y, z):
        if not (0 <= x < W and 0 <= z < D) or y < 1:
            return False
        if not passable(g.get((x, y, z))) or not passable(g.get((x, y + 1, z))):
            return False
        below = g.get((x, y - 1, z))
        return below is not None and block_id(below) not in MOD_AIR
    return stand


def walk(doc):
    """Cells a walker reaches from the south edge: standing cells with ground below and two clear cells, stepping
    up or down one block."""
    g = grid_of(doc)
    W, D, Hh = dims(doc)
    stand = stand_fn(g, W, D)
    seen = set()
    q = deque()
    for x in range(W):
        if stand(x, 1, D - 1):
            seen.add((x, 1, D - 1))
            q.append((x, 1, D - 1))
    while q:
        x, y, z = q.popleft()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                n = (x + dx, y + dy, z + dz)
                if n in seen:
                    continue
                if dy == 1 and not passable(g.get((x, y + 2, z))):
                    continue
                if stand(*n):
                    seen.add(n)
                    q.append(n)
    return seen, g


def light_at(lights, x, y, z):
    """Block light at a cell: the brightest light less its Manhattan distance (occlusion ignored; the hall is
    open)."""
    best = 0
    for (lx, ly, lz), lv in lights:
        best = max(best, lv - abs(lx - x) - abs(ly - y) - abs(lz - z))
    return best


def dark_cells(doc, g):
    """Every roofed cell a mob could stand on, reachable or not, whose feet get no block light (hostile mobs
    spawn only at block light 0)."""
    W, D, Hh = dims(doc)
    stand = stand_fn(g, W, D)
    lights = [(p, LIGHTS[block_id(s)]) for p, s in g.items() if block_id(s) in LIGHTS]
    out = []
    for x in range(W):
        for z in range(D):
            for y in range(1, Hh - 1):
                if not stand(x, y, z):
                    continue
                roofed = any(g.get((x, yy, z)) is not None and block_id(g[(x, yy, z)]) not in MOD_AIR
                             for yy in range(y + 2, Hh))
                if roofed and light_at(lights, x, y, z) < 1:
                    out.append((x, y, z))
    return out


def light_up(level, b, lower_states):
    """Sets lights into the floor until no roofed standing cell is dark, each time under the open cell nearest the
    darkest one."""
    for _ in range(200):
        doc = to_doc(level, b, lower_states)
        g = grid_of(doc)
        dark = dark_cells(doc, g)
        if not dark:
            return doc
        lights = [(p, LIGHTS[block_id(s)]) for p, s in g.items() if block_id(s) in LIGHTS]
        x, y, z = min(dark, key=lambda c: (light_at(lights, *c), c))
        # Into the floor under the nearest open cell (never under a fitting).
        spots = [(abs(fx - x) + abs(fz - z), fx, fz) for fx in range(1, b.w - 1) for fz in range(1, b.d - 1)
                 if b.get(fx, 1, fz) == AIR and b.get(fx, 0, fz) == FLOOR]
        if not spots:
            break
        _, fx, fz = min(spots)
        b.set(fx, 0, fz, LIGHT)
    raise SystemExit("%s: could not light every roofed cell" % bid_of(level))


def check(bid, doc, lang, all_docs):
    problems = []
    pal = doc["palette"]
    W, D, Hh = dims(doc)
    if doc.get("stage") not in STAGES:
        problems.append("stage %r (settled or growing; never founding)" % doc.get("stage"))
    if not doc.get("materials"):
        problems.append("no materials")
    if W > MAX_W or D > MAX_W or Hh > MAX_H:
        problems.append("size %dx%dx%d over %dx%dx%d" % (W, D, Hh, MAX_W, MAX_W, MAX_H))
    for k, s in pal.items():
        if len(k) != 1:
            problems.append("palette key %r" % k)
        b = block_id(s)
        if b in MOD_AIR:
            continue
        nsp, name = b.split(":", 1)
        if nsp not in ALLOWED_NS:
            problems.append("impure block %s" % b)
        elif nsp == OWN and not (os.path.exists(os.path.join(BLOCKSTATES, name + ".json"))
                                 and os.path.exists(os.path.join(ITEMS, name + ".json"))):
            problems.append("unknown NeroEconomy block or block without an item: %s" % b)
        elif nsp == OWN and b not in SAFE_FITTINGS:
            problems.append("NeroEconomy block %s is not one of the stateless terminals" % b)
        elif nsp == "nerolandcore" and name not in CORE_BLOCKS:
            problems.append("unchecked Neroland Core block %s" % b)
        elif nsp == "nerocolonies":
            problems.append("unexpected NeroColonies block %s" % b)
    for m in doc.get("materials", []):
        if m["item"].split(":", 1)[0] not in ALLOWED_NS:
            problems.append("impure material %s" % m["item"])
        if m.get("count", 0) <= 0:
            problems.append("material %s with no count" % m["item"])
    up = doc.get("upgrade_to")
    if up:
        if not up.startswith(OWN + ":"):
            problems.append("upgrade_to %s leaves the namespace" % up)
        target = all_docs.get(up.split(":", 1)[1])
        if target is None:
            problems.append("upgrade_to %s missing" % up)
        else:
            tw, td, _ = dims(target)
            if tw < W or td < D:
                problems.append("upgrade_to %s shrinks" % up)
    g = grid_of(doc)
    for x in range(W):
        for z in range(D):
            s = g.get((x, 0, z))
            if s is None or block_id(s) in MOD_AIR:
                problems.append("floor hole at %d,%d" % (x, z))
    for (x, y, z), s in g.items():
        if y == 0 or block_id(s) in MOD_AIR:
            continue
        if not any((g.get(p) is not None and block_id(g[p]) not in MOD_AIR) for p in (
                (x + a, y + b2, z + c2) for a in (-1, 0, 1) for b2 in (-1, 0, 1) for c2 in (-1, 0, 1)
                if (a, b2, c2) != (0, 0, 0))):
            problems.append("%s at %d,%d,%d floats" % (block_id(s), x, y, z))
    if not any(block_id(s) in LIGHTS for s in pal.values()):
        problems.append("no light")
    dark = dark_cells(doc, g)
    if dark:
        problems.append("%d roofed standing cells at block light 0, e.g. %d,%d,%d" % ((len(dark),) + dark[0]))
    seen, g = walk(doc)
    if not seen:
        problems.append("no south (+Z) entrance")
    for (x, y, z), s in g.items():
        if block_id(s) not in FIXTURES:
            continue
        near = any((x + dx, y + dy, z + dz) in seen for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))
                   for dy in (-1, 0, 1))
        if not near:
            problems.append("%s at %d,%d,%d cannot be reached on foot" % (block_id(s), x, y, z))
    if doc["name"] not in lang:
        problems.append("display name %s missing from en_us" % doc["name"])
    return problems


def fitted_cells(doc, plot_w, plot_d):
    """Every fitted cell as (state, plot x, y, plot z): the level centred on X, flush with the south edge."""
    W, D, _ = dims(doc)
    x0, z0 = (plot_w - W) // 2, plot_d - D
    return {(s, x + x0, y, z + z0) for (x, y, z), s in grid_of(doc).items() if block_id(s) in FIXTURES}


def count(doc, blocks):
    return sum(1 for s in grid_of(doc).values() if block_id(s) in blocks)


def check_chain(docs):
    """A lower level's fittings stand, in the same state, in every higher level; each level adds fittings; the
    bill rises."""
    problems = []
    top = docs[bid_of(3)]
    pw, pd, _ = dims(top)
    if (pw, pd) != PLOT:
        problems.append("the plot is %dx%d, not %dx%d" % (pw, pd, PLOT[0], PLOT[1]))
    for lower in LEVELS:
        for upper in LEVELS:
            if upper <= lower:
                continue
            a = fitted_cells(docs[bid_of(lower)], pw, pd)
            b = fitted_cells(docs[bid_of(upper)], pw, pd)
            if not a <= b:
                problems.append("%s: fittings move in %s: %s" % (bid_of(lower), bid_of(upper), sorted(a - b)))
    for level in LEVELS[1:]:
        doc, below = docs[bid_of(level)], docs[bid_of(level - 1)]
        if count(doc, FIXTURES) <= count(below, FIXTURES):
            problems.append("%s: no more fittings than the level below" % bid_of(level))
        if sum(m["count"] for m in doc["materials"]) <= sum(m["count"] for m in below["materials"]):
            problems.append("%s: the bill does not rise" % bid_of(level))
    return problems


def check_sales(doc, docs):
    """The export sales file: every level named once, in its own namespace, with a rising items_per_sale."""
    problems = []
    posts = doc.get("buildings", [])
    named = [p.get("building") for p in posts]
    if sorted(named) != sorted("neroeconomy:%s" % bid for bid in docs):
        problems.append("export sales names %s, not every Trading Post level" % named)
    last = 0
    for post in posts:
        items = post.get("items_per_sale")
        if not isinstance(items, int) or isinstance(items, bool) or items < 1 or items > MAX_ITEMS_PER_SALE:
            problems.append("export sales %s: items_per_sale must be 1 to %d" % (post.get("building"),
                                                                               MAX_ITEMS_PER_SALE))
        elif items <= last:
            problems.append("export sales %s: items_per_sale does not rise" % post.get("building"))
        else:
            last = items
    return problems


def load_lang():
    with open(LANG, encoding="utf-8") as f:
        return json.load(f)


def summary(docs):
    print("%-16s %-8s %-8s %-7s %5s %s" % ("id", "category", "stage", "WxDxH", "bill", "fittings"))
    for bid in sorted(docs):
        d = docs[bid]
        W, D, Hh = dims(d)
        parts = []
        for label, blocks in (("trading terminals", {ne("trading_terminal")}), ("market boards", {ne("market_board")}),
                              ("merchant stalls", {ne("merchant_stall")}), ("bank terminals", {ne("bank_terminal")}),
                              ("exchange terminals", {ne("exchange_terminal")})):
            parts.append("%d %s" % (count(d, blocks), label))
        print("%-16s %-8s %-8s %-7s %5d %s" % (bid, d["category"], d["stage"], "%dx%dx%d" % (W, D, Hh),
                                               sum(x["count"] for x in d["materials"]), ", ".join(parts)))


def build():
    docs = {}
    lower_states = []
    for level in LEVELS:
        doc = light_up(level, hall(level), lower_states)
        docs[bid_of(level)] = doc
        lower_states = list(grid_of(doc).values())
    return docs


def main(argv):
    check_only = "--check" in argv
    docs = build()
    texts = {os.path.join(OUT_DIR, bid + ".json"): dumps(doc) for bid, doc in docs.items()}
    sales_text = sales_dumps(sales_doc())
    drift = 0
    if check_only:
        for path, text in sorted(list(texts.items()) + [(SALES_FILE, sales_text)]):
            if not os.path.exists(path) or open(path, encoding="utf-8").read() != text:
                print("DRIFT %s" % os.path.relpath(path, ROOT))
                drift += 1
        if os.path.isdir(OUT_DIR):
            for f in sorted(os.listdir(OUT_DIR)):
                if f.endswith(".json") and os.path.join(OUT_DIR, f) not in texts:
                    print("DRIFT %s (no longer generated)" % os.path.relpath(os.path.join(OUT_DIR, f), ROOT))
                    drift += 1
    else:
        os.makedirs(OUT_DIR, exist_ok=True)
        for f in os.listdir(OUT_DIR):
            if f.endswith(".json") and os.path.join(OUT_DIR, f) not in texts:
                os.remove(os.path.join(OUT_DIR, f))
        for path, text in texts.items():
            with open(path, "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        os.makedirs(os.path.dirname(SALES_FILE), exist_ok=True)
        with open(SALES_FILE, "w", encoding="utf-8", newline="\n") as f:
            f.write(sales_text)
        print("wrote %d blueprints and the export sales file" % len(docs))
    for path in list(texts) + [SALES_FILE]:
        if os.path.exists(path):
            with open(path, encoding="utf-8") as f:
                json.load(f)
    lang = load_lang()
    names = {"blueprint.neroeconomy.%s" % bid_of(level): NAMES[level] for level in LEVELS}
    missing = 0
    for k, v in sorted(names.items()):
        if lang.get(k) != v:
            print("LANG en_us needs %s: %s" % (json.dumps(k), json.dumps(v)))
            missing += 1
    summary(docs)
    failed = drift + missing
    for bid in sorted(docs):
        for p in check(bid, docs[bid], lang, docs):
            print("ERROR %s: %s" % (bid, p))
            failed += 1
    for p in check_chain(docs) + check_sales(sales_doc(), docs):
        print("ERROR %s" % p)
        failed += 1
    print("%d blueprints, %d problems" % (len(docs), failed))
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
