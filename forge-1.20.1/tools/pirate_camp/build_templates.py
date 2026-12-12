"""Author the abandoned pirate camp layouts. Coordinates are relative to ground level."""
from collections import Counter
from pathlib import Path
from struct import pack
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "large_shipwreck"))
from build_ship import compound, tag_list, template, utf

DEST = HERE.parents[1] / "src/main/resources/data/aquatic_expansion/structures/abandoned_pirate_camp"
INWARD = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
OUTWARD = {"north": "south", "south": "north", "east": "west", "west": "east"}


class Camp:
    def __init__(self):
        self.blocks = {}
        self.loot = {}
        self.entities = {}

    def put(self, x, y, z, block, **properties):
        assert 0 <= x < 23 and 0 <= z < 23 and 0 <= y < 8
        self.blocks[x, y, z] = block, tuple(sorted(properties.items()))

    def chest(self, x, z, facing, role):
        self.put(x, 1, z, "chest", facing=facing, type="single", waterlogged="false")
        self.loot[x, 1, z] = "aquatic_expansion:chests/abandoned_pirate_camp_" + role

    def ground(self, x, z, floor):
        self.put(x, 0, z, floor)
        for y in range(1, 5):
            self.put(x, y, z, "air")

    def tent(self, x, z, inward, role, damage=0):
        dx, dz = INWARD[inward]
        width = 3 if role == "treasure" else 2
        depth = 6 if role == "treasure" else 5
        facing = OUTWARD[inward]

        def column(across, along):
            return x - dz * across + dx * along, z + dx * across + dz * along

        for along in range(depth):
            for across in range(-width, width + 1):
                px, pz = column(across, along)
                self.ground(px, pz, "spruce_planks" if role == "treasure" else "coarse_dirt")
                height = width + 2 - abs(across)
                canvas = "light_gray_wool" if along == depth - 2 else "white_wool"
                if role == "treasure" and along in (0, depth - 1):
                    canvas = "red_wool"
                torn = role != "treasure" and (across, along) in (
                    {(width, 2), (width - 1, 2), (width, 3)} if damage % 2 == 0
                    else {(-width, 1), (-width + 1, 1), (-width, 2), (-width, 3)})
                if not torn:
                    self.put(px, height, pz, canvas)
                elif along == 2:
                    self.put(px, height - 1, pz, "stripped_spruce_log", axis="x" if dx else "z")
                if abs(across) == width and along in (0, depth - 1):
                    self.put(px, 1, pz, "spruce_fence")
                if along == depth - 1 and abs(across) < width:
                    for y in range(1, height):
                        self.put(px, y, pz, canvas if across else "stripped_spruce_log")
        # Carpet bedrolls leave enough headroom under the sloping canvas.
        for along in (1, 2, 3):
            px, pz = column(-1, along)
            self.put(px, 1, pz, "gray_carpet" if along == 3 else "brown_carpet")
        if role:
            px, pz = column(1, depth - 2)
            self.chest(px, pz, facing, role)
        if role == "treasure":
            px, pz = column(-2, depth - 2)
            self.put(px, 1, pz, "cartography_table")
            px, pz = column(0, 1)
            self.put(px, width + 1, pz, "lantern", hanging="true")
        else:
            px, pz = column(-width, depth - 1)
            self.put(px, 1, pz, "cobweb")

    def yard(self, x, z):
        # Re-used spars, a rolled canvas and a work bench under a torn lean-to.
        for dx in range(5):
            for dz in range(4):
                self.ground(x + dx, z + dz, "spruce_planks")
                if dz >= 1 and (dx, dz) not in {(4, 1), (4, 2), (3, 1)}:
                    self.put(x + dx, 4, z + dz, "gray_wool" if dx == 1 else "brown_wool")
        for dx in (0, 4):
            for dz in (1, 3):
                for y in range(1, 3 if (dx, dz) == (4, 1) else 4):
                    self.put(x + dx, y, z + dz, "spruce_fence")
        self.chest(x + 2, z + 2, "north", "weapon")
        self.put(x + 1, 1, z + 3, "fletching_table")
        self.put(x + 3, 1, z + 3, "barrel", facing="north")
        self.put(x + 3, 2, z + 3, "white_carpet")
        self.put(x + 1, 1, z, "stripped_spruce_log", axis="x")

    def hearth(self, x, z):
        for dx in range(-3, 4):
            for dz in range(-3, 4):
                if abs(dx) + abs(dz) <= 3 and (dx, dz) not in {(-3, 0), (1, -2), (3, 0)}:
                    self.put(x + dx, 0, z + dz, "dirt_path")
        self.ground(x, z, "gravel")
        self.put(x, 1, z, "campfire", lit="false", waterlogged="false")
        self.fixture(x - 2, z + 1, "mossy_cobblestone_slab")
        for dx in (0, 1):
            self.fixture(x + dx, z + 2, "stripped_spruce_log", axis="x")

    def fixture(self, x, z, block, **properties):
        self.put(x, 0, z, "coarse_dirt")
        self.put(x, 1, z, block, **properties)

    def flag(self, entrance):
        x, z, inward = entrance
        dx, dz = INWARD[inward]
        # Stand on a pole near the chief's entrance, clear of the aisle.
        for side in (3, -3, 2, -2):
            px, pz = x - dx - dz * side, z - dz + dx * side
            if (px, 0, pz) not in self.blocks:
                break
        self.fixture(px, pz, "stripped_spruce_log")
        for y in (2, 3):
            self.put(px, y, pz, "spruce_fence")
        rotation = {"south": 0, "west": 4, "north": 8, "east": 12}[OUTWARD[inward]]
        self.put(px, 4, pz, "black_banner", rotation=str(rotation))
        pattern = compound((8, "Pattern", utf("sku")), (3, "Color", pack(">i", 0)))
        self.entities[px, 4, pz] = [(8, "id", utf("minecraft:banner")), (9, "Patterns", tag_list(10, [pattern]))]

    def paths(self, fire, destinations):
        for index, (tx, tz) in enumerate(destinations):
            x, z = fire
            while (x, z) != (tx, tz):
                step_x = x != tx and (z == tz or (x + z + index) % 3 != 0)
                if step_x:
                    x += 1 if x < tx else -1
                else:
                    z += 1 if z < tz else -1
                self.blocks.setdefault((x, 0, z), ("dirt_path", ()))
                for px, pz in ((x + 1, z), (x, z - 1)):
                    if 0 <= px < 23 and 0 <= pz < 23 and (px * 7 + pz * 3 + index) % 5 <= 1:
                        self.blocks.setdefault((px, 0, pz), ("dirt_path", ()))


# Tent coordinates mark the centre of the entrance, direction points into the tent.
LAYOUTS = {
    "quartermaster_yard": ((11, 7, "north"), [(6, 12, "west"), (16, 12, "east")],
                           (15, 17), (11, 12), 1),
    "muster_ring": ((7, 10, "west"), [(12, 6, "north"), (12, 16, "south"), (17, 10, "east")],
                    (3, 17), (12, 11), 2),
    "split_watch": ((15, 14, "east"), [(5, 7, "north"), (5, 15, "south"), (15, 6, "north")],
                    (8, 18), (9, 11), 2),
    "horseshoe": ((11, 16, "south"), [(7, 9, "west"), (15, 10, "east")],
                  (9, 2), (11, 10), 1),
    "forked_trail": ((8, 14, "west"), [(9, 7, "north"), (16, 7, "north"), (14, 16, "south")],
                     (17, 12), (12, 12), 2),
    "long_court": ((11, 8, "north"), [(6, 12, "west"), (16, 13, "east"), (11, 16, "south")],
                   (1, 17), (11, 12), 2),
}


def main():
    DEST.mkdir(parents=True, exist_ok=True)
    for name, (chief, crew, stores, fire, food_count) in LAYOUTS.items():
        camp = Camp()
        camp.hearth(*fire)
        camp.yard(*stores)
        camp.tent(*chief, "treasure")
        for index, site in enumerate(crew):
            camp.tent(*site, "food" if index < food_count else None, damage=index+len(name))
        camp.flag(chief)
        for x, z in ((8, 10), (14, 14), (8, 14), (13, 8), (18, 17), (3, 13)):
            if (x, 0, z) not in camp.blocks:
                camp.fixture(x, z, "barrel", facing="up")
                break
        for x, z in ((2, 15), (3, 15), (5, 16), (20, 11), (20, 12)):
            if (x, 0, z) not in camp.blocks:
                camp.fixture(x, z, "spruce_fence")
        camp.paths(fire, [(x, z) for x, z, _ in [chief, *crew]] + [(stores[0] + 2, stores[1])])
        assert Counter(v.rsplit("_", 1)[1] for v in camp.loot.values()) == {
            "food": food_count, "weapon": 1, "treasure": 1}
        for x, y, z in camp.loot:
            assert camp.blocks[x, y, z][0] == "chest" and camp.blocks[x, y+1, z][0] == "air"
        assert sum(block[0] == "campfire" for block in camp.blocks.values()) == 1
        assert set(camp.entities).isdisjoint(camp.loot)
        (DEST / (name + ".nbt")).write_bytes(template(camp.blocks, (23, 6, 23), camp.loot, camp.entities))


if __name__ == "__main__":
    main()
