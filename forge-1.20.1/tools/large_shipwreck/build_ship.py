"""Build the Java 1.20.1 Large Shipwreck template. Python 3, standard library only.

In the building functions x is signed distance from the keel, z runs bow to stern.
The palette, layout file and exported template use normal Minecraft (x, y, z).
"""
import argparse
import gzip
import json
import math
from collections import Counter, deque
from itertools import pairwise
from pathlib import Path
from struct import pack


HERE = Path(__file__).resolve().parent
TARGET = HERE.parents[1] / "src/main/resources/data/aquatic_expansion/structures/large_shipwreck.nbt"
SIZE = (23, 26, 59)
CENTER = 9
LAYOUT = json.loads((HERE / "layout.json").read_text(encoding="utf-8"))
DIRECTIONS = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}
WET = ("_slab", "_stairs", "_fence", "_trapdoor", "_pane")
WET_BLOCKS = {"chest", "sea_pickle", "lantern"}


def state(name, **properties):
    if name.endswith(WET) or name in WET_BLOCKS:
        properties["waterlogged"] = "true"
    return name, tuple(sorted(properties.items()))


WATER = state("water", level="0")
OAK = state("dark_oak_planks")
PINE = state("spruce_planks")


def timber(wood, axis="y"):
    return state(wood + "_log", axis=axis)


def slab(wood="spruce", half="bottom"):
    return state(wood + "_slab", type=half)


def stair(facing, wood="dark_oak", half="bottom"):
    return state(wood + "_stairs", facing=facing, half=half, shape="straight")


def hatch(facing, opened="false", half="top", wood="spruce"):
    return state(wood + "_trapdoor", facing=facing, open=opened, half=half, powered="false")


# z, maximum half-beam, keel rise. The last frame is a broad, raked transom.
FRAMES = [(5, 0, 9), (7, 0.9, 6), (10, 2.7, 3), (14, 4.6, 1),
          (19, 6.4, 0), (25, 7.5, 0), (31, 8, 0), (37, 8, 0),
          (43, 7.5, 0), (49, 6.8, 0), (53, 5.8, 1), (56, 4.4, 3)]


def section(z):
    for (a, width, keel), (b, next_width, next_keel) in pairwise(FRAMES):
        if a <= z <= b:
            t = (z - a) / (b - a)
            return width + (next_width - width) * t, round(keel + (next_keel - keel) * t)
    raise ValueError(z)


def width_at(z, y):
    width, keel = section(z)
    if y < keel:
        return -1
    flare = min(1, (y - keel) / max(1, 8 - keel))
    return math.floor(width * math.sin(flare ** 0.83 * math.pi / 2) + 0.5)


def main_deck(z):
    return 9 + int(z <= 11 or z >= 53) + int(z <= 8 or z >= 55)


def sheer(z):
    return 9 + int(z <= 18 or z >= 40) + int(z <= 12 or z >= 48) + int(z <= 8 or z >= 54)


def in_hatch(x, z, floor):
    companionway = -2 <= x <= 0 and 20 <= z <= 23
    cargo_hatch = -2 <= x <= 1 and 32 <= z <= 35
    return (floor == 9 and companionway) or (floor in (5, 9) and cargo_hatch)


class Ship:
    def __init__(self):
        self.blocks = {}
        self.flood = set()

    def put(self, x, y, z, block):
        pos = (CENTER + x, y, z)
        assert all(0 <= v < bound for v, bound in zip(pos, SIZE)), pos
        self.blocks[pos] = block

    def remove(self, x, y, z):
        self.blocks.pop((CENTER + x, y, z), None)

    def fill(self, xs, ys, zs, block):
        for x in xs:
            for y in ys:
                for z in zs:
                    self.put(x, y, z, block)

    def hull(self):
        frames = {11, 15, 20, 24, 30, 36, 41, 47, 52, 55}
        for z in range(5, 57):
            _, keel = section(z)
            top = sheer(z)
            for y in range(keel, top + 1):
                radius = width_at(z, y)
                lower = width_at(z, y - 1)
                # Closing the ends longitudinally as well as across each frame
                # leaves solid scarf joints where the forefoot sweeps upward.
                fore = width_at(z - 1, y) if z > 5 else -1
                aft = width_at(z + 1, y) if z < 56 else -1
                for x in range(-radius, radius + 1):
                    shell = abs(x) >= min(radius, lower, fore, aft)
                    if shell:
                        material = OAK if y <= keel + 1 or y in (top - 2, top - 6) else PINE
                        if z in frames and y < top - 2:
                            material = timber("stripped_dark_oak")
                        self.put(x, y, z, material)
                    elif y <= main_deck(z):
                        self.flood.add((CENTER + x, y, z))
                    if y in (2, 5, main_deck(z)) and not in_hatch(x, z, y) and not shell:
                        surface = timber("stripped_spruce", "x") if z in frames else PINE
                        self.put(x, y, z, surface)
            self.put(0, keel, z, timber("dark_oak", "z"))
            for sign, outward in [(-1, "west"), (1, "east")]:
                radius = width_at(z, top)
                if radius >= 2:
                    # Two rubbing strakes follow the sheer, curving up at either end.
                    self.put(sign * (radius + 1), top - 2, z, slab("dark_oak", "top"))
                    if 11 <= z <= 53:
                        self.put(sign * (width_at(z, top - 5) + 1), top - 5, z, slab("spruce", "top"))
                    if 14 <= z <= 49 and z % 5 == 0:
                        self.put(sign * (radius + 1), top - 1, z, hatch(outward, "true", wood="dark_oak"))
                if 15 <= z <= 50 and z % 5 == 2:
                    porthole = 7
                    edge = sign * width_at(z, porthole)
                    self.put(edge, porthole, z, WATER)
                    self.put(edge, porthole + 1, z, hatch(outward, wood="dark_oak"))
                if 15 <= z <= 42 and z not in (18, 19, 36):
                    self.put(sign * radius, top + 1, z, state("dark_oak_fence"))

    def forecastle(self):
        for z in range(7, 17):
            r = width_at(z, 12)
            for x in range(-r, r + 1):
                self.put(x, 12, z, OAK if abs(x) == r else PINE)
            for x in {-r, r}:
                if z not in (11, 12) or x < 0:
                    self.put(x, 13, z, state("spruce_fence"))
        for z, y in [(17, 11), (18, 10)]:
            for x in (-3, -2, 2, 3):
                self.put(x, y - 1, z, timber("stripped_spruce", "z"))
                self.put(x, y, z, stair("north", "spruce"))
        # Bowsprit, gammoning and two scrolls below the beak.
        for z, y in [(9, 12), (8, 12), (7, 13), (6, 13), (5, 14), (4, 14),
                     (3, 15), (2, 15), (1, 15)]:
            self.put(0, y, z, timber("stripped_spruce", "z"))
        self.put(0, 15, 0, state("spruce_fence"))
        for z, y in [(3, 14), (5, 13), (7, 12)]:
            self.put(0, y, z, slab("spruce", "top"))
        for side in (-1, 1):
            self.put(side, 12, 7, stair("north", "oak", "top"))
            self.put(side, 11, 8, stair("south", "dark_oak"))
            self.put(side, 13, 6, hatch("north", "true", wood="dark_oak"))
        for x in range(-2, 3):
            self.put(x, 14, 11, timber("dark_oak" if x == 0 else "stripped_spruce", "x"))
        for x in (-2, 2):
            self.put(x, 13, 11, state("dark_oak_fence"))
        for x, z in [(1, 13), (2, 13), (2, 14)]:
            self.put(x, 12, z, timber("stripped_dark_oak", "z"))

    def stern(self):
        # The aft house tapers with the ship. Alternating jambs and window
        # lights are interrupted on the starboard quarter and across the transom.
        for z in range(44, 56):
            r = 5 if z <= 53 else 4
            for x in range(-r, r + 1):
                for y in range(10, 14):
                    self.flood.add((CENTER + x, y, z))
                self.put(x, 14, z, OAK if abs(x) == r else PINE)
            for x in (-r, r):
                for y in (10, 11, 12, 13):
                    block = timber("stripped_spruce") if z in (44, 48, 52, 55) else OAK
                    if y in (11, 12) and z not in (44, 48, 52, 55):
                        block = state("gray_stained_glass_pane")
                        if x > 0 and z in (50, 51, 53):
                            block = WATER
                    self.put(x, y, z, block)
                self.put(x + (1 if x > 0 else -1), 13, z, slab("spruce", "top"))
                if z not in (45, 46) or x < 0:
                    self.put(x, 15, z, state("dark_oak_fence"))
        for x in range(-5, 6):
            for y in range(10, 14):
                if abs(x) <= 1 and y <= 12:
                    continue
                self.put(x, y, 44, timber("stripped_spruce") if abs(x) in (2, 5) else OAK)
            if abs(x) >= 2:
                self.put(x, 15, 44, state("spruce_fence"))
        for z in (55, 56):
            for x in range(-4, 5):
                self.put(x, 10, z, timber("stripped_spruce", "x"))
                self.put(x, 13, z, timber("stripped_spruce", "x"))
                self.put(x, 14, z, slab("dark_oak"))
                for y in (11, 12):
                    if x in (-4, -1, 2, 4):
                        self.put(x, y, z, timber("stripped_oak"))
                    elif z == 56:
                        self.put(x, y, z, WATER if (x, y) in [(1, 11), (3, 12)] else state("gray_stained_glass_pane"))
                    else:
                        self.put(x, y, z, WATER)
        # A cantilevered gallery, quarter badges and a tiller over the rudder.
        for x in range(-5, 6):
            self.put(x, 10, 57, slab("dark_oak", "top"))
            if x <= 1 or x == 5:
                self.put(x, 11, 57, state("spruce_fence"))
            if x in (-4, -2, 2, 4):
                self.put(x, 9, 57, stair("north", "oak", "top"))
        for x in (-5, 5):
            self.put(x, 14, 55, stair("south", "oak", "top"))
            self.put(x, 13, 56, stair("south", "oak"))
        for y in range(3, 10):
            self.put(0, y, 57, timber("dark_oak"))
            if y <= 6:
                self.put(0, y, 58, timber("stripped_spruce", "z"))
        for side in (-1, 1):
            for step in range(5):
                for x in (side * 3, side * 4):
                    self.put(x, 9 + step, 39 + step, timber("stripped_dark_oak", "z"))
                    self.put(x, 10 + step, 39 + step, stair("south", "spruce"))
        for x in range(-2, 3):
            self.put(x, 15, 53, timber("stripped_dark_oak", "x") if x != 2 else slab("dark_oak"))
        self.put(0, 15, 54, timber("dark_oak"))

    def breach(self):
        # Hand-drawn impact from the starboard rail down into the hold.
        # End grain of two frames remains visible inside the torn planking.
        outline = [(21, 7, 8), (22, 6, 9), (23, 5, 10), (24, 4, 10), (25, 4, 10),
                   (26, 3, 10), (27, 3, 11), (28, 3, 11), (29, 3, 11), (30, 3, 10),
                   (31, 4, 10), (32, 4, 10), (33, 5, 9), (34, 6, 9), (35, 7, 8)]
        for z, low, high in outline:
            for y in range(low, high + 1):
                edge = width_at(z, min(y, sheer(z)))
                inset = 3 if 25 <= z <= 31 and y >= 5 else 1
                for x in range(max(2, edge - inset), width_at(z, sheer(z)) + 2):
                    self.remove(x, y, z)
            if z in (24, 30, 33):
                last = width_at(z, low - 1)
                for y in range(low - 1, low + (3 if z == 30 else 2)):
                    end = width_at(z, y) - 1
                    for x in range(min(end, last), max(end, last) + 1):
                        self.put(x, y, z, timber("stripped_spruce"))
                    last = end
            if z in (24, 31):
                self.put(4, 9, z, timber("stripped_spruce", "x"))
        # A section of the detached wale and two planks have settled at the foot of the breach.
        for x, z in [(10, 23), (10, 24), (10, 25), (11, 25), (11, 26), (11, 27)]:
            self.put(x, 0, z, timber("stripped_dark_oak", "z"))
        for x, z in [(13, 29), (13, 30), (12, 31), (9, 32), (10, 32)]:
            self.put(x, 0, z, slab("spruce"))
        for x, z in [(3, 25), (3, 26), (4, 32)]:
            self.remove(x, 9, z)

    def cabins(self):
        for z in (28, 46):
            for x in range(-width_at(z, 6) + 1, width_at(z, 6)):
                for y in (6, 7, 8):
                    opening = (-2 <= x <= 0 if z == 28 else -1 <= x <= 1)
                    if not opening and not (z == 28 and x > 2):
                        self.put(x, y, z, timber("stripped_spruce") if x in (-3, 1, 2) else PINE)
        for z in (15, 20, 25):
            for side in (-1, 1):
                if side > 0 and z >= 20:
                    continue
                x = side * (width_at(z, 6) - 2)
                for y in (6, 8):
                    self.put(x, y, z, slab("dark_oak"))
                    self.put(x, y, z + 1, slab("spruce"))
                self.put(x, 6, z - 1, timber("stripped_dark_oak"))
                self.put(x, 7, z - 1, state("spruce_fence"))
        # Shelves, lashed cargo, ballast and an off-centre opening into the aft locker.
        for x, y, z, face in [(-3, 3, 27, "east"), (-3, 4, 27, "south"), (-2, 3, 28, "up"),
                               (3, 3, 39, "west"), (3, 4, 39, "west"), (2, 3, 40, "south"),
                               (-4, 6, 39, "east"), (-4, 7, 39, "east"), (4, 6, 45, "north"),
                               (-3, 10, 46, "east"), (3, 10, 53, "west")]:
            self.put(x, y, z, state("barrel", facing=face, open="false"))
        for x, z in [(-2, 36), (-3, 36), (-3, 37), (2, 34)]:
            self.put(x, 3, z, state("andesite") if z == 36 else slab("cobblestone"))
        for x in (-3, -2):
            self.put(x, 7, 43, slab("dark_oak", "top"))
        self.put(-3, 6, 43, state("spruce_fence"))
        for y in (6, 7, 8):
            for x in (1, 2, 3, 4):
                self.put(x, y, 48, PINE if x != 1 else timber("stripped_spruce"))
        # Chart desk, cabinet, chair and a lamp standing on the chart cabinet.
        self.put(-3, 10, 53, state("cartography_table"))
        self.put(-2, 10, 53, stair("west", "spruce"))
        self.put(2, 10, 51, state("bookshelf"))
        self.put(3, 10, 51, state("bookshelf"))
        self.put(3, 11, 51, slab("dark_oak"))
        self.put(2, 11, 51, state("lantern", hanging="false"))
        # Raised coamings border two open companionways; ripped covers hang at their sides.
        for z0, z1, left, right in [(20, 23, -3, 1), (32, 35, -3, 2)]:
            for z in range(z0, z1 + 1):
                self.put(left, 10, z, slab("dark_oak"))
                if z != z1:
                    self.put(right, 10, z, hatch("west", "true"))
            for x in range(left, right + 1):
                self.put(x, 10, z0 - 1, slab("dark_oak"))
        # A capstan and its last spokes occupy the port side of the after waist.
        self.put(-3, 10, 38, timber("stripped_dark_oak"))
        self.put(-3, 11, 38, timber("dark_oak"))
        for x, z in [(-4, 38), (-2, 38), (-3, 39)]:
            self.put(x, 11, z, state("spruce_fence"))
        self.put(-5, 10, 40, state("barrel", facing="north", open="false"))
        # Sea life occurs in small attached colonies at the damage line.
        for x, y, z, count in [(4, 5, 24, "2"), (3, 9, 28, "1"), (-4, 9, 36, "2"), (2, 5, 33, "3")]:
            below = self.blocks.get((CENTER + x, y, z))
            if below and below[0].endswith(("_planks", "_log")):
                self.put(x, y + 1, z, state("sea_pickle", pickles=count))

    def rigging(self):
        for z, top in [(17, 20), (29, 25), (46, 18)]:
            for y in range(6 if z == 29 else 9, top + 1):
                block = timber("stripped_spruce" if y >= 15 else "dark_oak")
                if z != 46 and y >= top - (1 if z == 29 else 0):
                    block = state("spruce_fence")
                self.put(0, y, z, block)
            deck = 14 if z == 46 else 9
            for x, dz, face in [(-1, 0, "east"), (1, 0, "west"), (0, 1, "north"), (0, -1, "south")]:
                self.put(x, deck + 1, z + dz, stair(face, "spruce"))
        # Main fighting top and its incomplete rim.
        for x in range(-1, 2):
            for z in (28, 29, 30):
                if (x, z) != (0, 29):
                    self.put(x, 19, z, slab("dark_oak", "top"))
        for x, z in [(-1, 28), (-1, 29), (-1, 30), (0, 30), (1, 28)]:
            self.put(x, 20, z, state("spruce_fence"))
        # Hand-shaped yards and fragments of dirty canvas, with a missing panel in the main sail.
        for z, y, xmin, xmax in [(17, 18, -5, 3), (29, 22, -8, 6), (46, 17, -2, 1)]:
            for x in range(xmin, xmax + 1):
                self.put(x, y, z, timber("stripped_dark_oak", "x") if xmin < x < xmax else state("dark_oak_fence"))
        for x, length in [(-7, 1), (-6, 2), (-5, 4), (-4, 3), (-3, 3), (-2, 1),
                          (1, 1), (2, 1), (3, 3), (4, 2), (5, 1)]:
            for drop in range(1, length + 1):
                if (x, drop) != (-4, 2):
                    self.put(x, 22 - drop, 29, state("light_gray_wool" if drop < 3 else "gray_wool"))
        for x, length in [(-4, 1), (-3, 2), (-2, 1)]:
            for drop in range(1, length + 1):
                self.put(x, 18 - drop, 17, state("gray_wool"))
        # A fallen length of the mizzen hangs over its starboard quarter stair.
        fallen = [(1, 17, 46), (1, 16, 45), (1, 16, 44), (2, 16, 44), (2, 15, 43),
                         (2, 15, 42), (3, 15, 42), (3, 14, 41), (3, 14, 40), (4, 14, 40),
                         (4, 13, 39), (4, 13, 38), (5, 13, 38), (5, 12, 37), (5, 11, 36),
                         (5, 11, 35), (6, 10, 35)]
        for x, y, z in fallen:
            self.put(x, y, z, timber("stripped_spruce", "z"))
        for (x, y, z), (_, next_y, _) in pairwise(fallen):
            if next_y < y:
                self.put(x, next_y, z, slab("spruce", "top"))
        for x in (3, 4, 6, 7):
            self.put(x, 12, 37, timber("stripped_dark_oak", "x"))
        self.put(7, 11, 37, state("gray_wool"))
        self.put(1, 18, 46, state("spruce_fence"))

    def finish(self):
        for chest in LAYOUT["chests"]:
            x, y, z = chest["pos"]
            self.put(x - CENTER, y, z, state("chest", facing=chest["facing"], type="single"))
        for pos in self.flood:
            self.blocks.setdefault(pos, WATER)
        # Store the visible connections in the template, including when a tool
        # loads it with neighbour updates suppressed.
        for (x, y, z), block in list(self.blocks.items()):
            name, props = block
            if not name.endswith(("_fence", "_pane")):
                continue
            connections = dict(props)
            for face, (dx, _, dz) in DIRECTIONS.items():
                neighbour = self.blocks.get((x + dx, y, z + dz), WATER)[0]
                joins = (neighbour.endswith(("_planks", "_log", "_wool")) or name == neighbour
                         or (name.endswith("_fence") and neighbour.endswith("_fence")))
                connections[face] = str(joins).lower()
            self.blocks[x, y, z] = state(name, **connections)


# The small set of NBT tags used by StructureTemplate. Lists retain their element
# type when empty (notably Items and entities). Omitting an entry preserves the world.
def utf(value):
    data = value.encode("ascii")
    return pack(">H", len(data)) + data


def tag_list(element, payloads):
    values = list(payloads)
    return bytes([element]) + pack(">i", len(values)) + b"".join(values)


def compound(*tags):
    return b"".join(bytes([kind]) + utf(name) + value for kind, name, value in tags) + b"\0"


def ints(coords):
    return tag_list(3, (pack(">i", v) for v in coords))


def template(blocks, size, loot_tables=None, block_entities=None):
    palette = sorted(set(blocks.values()))
    ids = {block: i for i, block in enumerate(palette)}
    states = []
    for name, properties in palette:
        fields = [(8, "Name", utf("minecraft:" + name))]
        if properties:
            fields.append((10, "Properties", compound(*[(8, k, utf(v)) for k, v in properties])))
        states.append(compound(*fields))
    entries = []
    for pos, block in sorted(blocks.items(), key=lambda p: (p[0][1], p[0][2], p[0][0])):
        fields = [(9, "pos", ints(pos)), (3, "state", pack(">i", ids[block]))]
        if block_entities and pos in block_entities:
            fields.append((10, "nbt", compound(*block_entities[pos])))
        elif block[0] in ("chest", "barrel"):
            contents = ((8, "LootTable", utf(loot_tables[pos])) if loot_tables and pos in loot_tables
                        else (9, "Items", tag_list(10, [])))
            fields.append((10, "nbt", compound((8, "id", utf("minecraft:" + block[0])), contents)))
        entries.append(compound(*fields))
    root = compound((3, "DataVersion", pack(">i", 3465)), (9, "size", ints(size)),
                    (9, "palette", tag_list(10, states)), (9, "blocks", tag_list(10, entries)),
                    (9, "entities", tag_list(10, [])))
    return gzip.compress(b"\x0a\x00\x00" + root, mtime=0)


def connected(start, can_enter):
    assert can_enter(start), start
    visited = {start}
    queue = deque(visited)
    neighbours = [*DIRECTIONS.values(), (0, 1, 0), (0, -1, 0)]
    while queue:
        x, y, z = queue.popleft()
        for dx, dy, dz in neighbours:
            p = x + dx, y + dy, z + dz
            if p not in visited and can_enter(p):
                visited.add(p)
                queue.append(p)
    return visited


def validate(blocks):
    assert len([b for b in blocks.values() if b[0] == "chest"]) == len(LAYOUT["chests"])
    assert blocks[tuple(LAYOUT["keel_anchor"])] == timber("dark_oak", "z")
    assert {b[0] for b in blocks.values()}.isdisjoint({"air", "cave_air", "structure_block", "spawner", "chain"})
    solids = {p for p, b in blocks.items() if b != WATER}
    hull = connected(tuple(LAYOUT["keel_anchor"]), solids.__contains__)
    # Only the scattered pieces on the seabed may be detached from the hull.
    assert all(y == 0 for x, y, z in solids - hull), solids - hull
    # Conservative two-block-tall swimmer, with the search confined to the ship:
    # cabins cannot pass using a shortcut through the outside of the hull.
    def clear(p):
        return blocks.get(p, WATER) == WATER

    def corridor(p):
        x, y, z = p
        if not (9 <= z <= 54 and 3 <= y <= 15):
            return False
        width = max(0, width_at(z, y) - 1)
        if y > 9 and z >= 44:
            width = min(4, width)
        return abs(x - CENTER) <= width and clear(p) and clear((x, y + 1, z))

    visited = connected((CENTER - 1, 10, 21), corridor)
    for site in LAYOUT["crew_spaces"]:
        x, y, z = site["pos"]
        assert (x, y, z) in visited and not clear((x, y - 1, z)), site
    for chest in LAYOUT["chests"]:
        x, y, z = chest["pos"]
        assert clear((x, y + 1, z)) and not clear((x, y - 1, z)), chest
        dx, _, dz = DIRECTIONS[chest["facing"]]
        assert (x + dx, y, z + dz) in visited, chest
    return len(visited)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=TARGET)
    parser.add_argument("--check", action="store_true", help="check the committed NBT without writing")
    args = parser.parse_args()
    ship = Ship()
    ship.hull()
    ship.forecastle()
    ship.stern()
    ship.breach()
    ship.cabins()
    ship.rigging()
    ship.finish()
    reached = validate(ship.blocks)
    payload = template(ship.blocks, SIZE)
    if args.check:
        # Compare decompressed NBT so gzip-library differences do not matter.
        if gzip.decompress(args.output.read_bytes()) != gzip.decompress(payload):
            raise SystemExit("Template differs from the editable design.")
    else:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_bytes(payload)
    counts = Counter(b[0] for b in ship.blocks.values())
    print(f"{SIZE}, {len(ship.blocks)} recorded cells, {counts['water']} water sources, "
          f"{len(counts)} block IDs, {reached} connected two-block swimming positions.")
    print(", ".join(sorted(counts)))


if __name__ == "__main__":
    main()
