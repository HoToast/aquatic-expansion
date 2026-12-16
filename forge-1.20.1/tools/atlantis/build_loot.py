"""Export the Atlantis 1.20.1 chest pools. Each tuple is item, min, max, optional weight."""
import argparse
import json
from math import lcm
from pathlib import Path

MOD = "aquatic_expansion"
PREFIX = f"{MOD}:chests/atlantis/"
OUTPUT = Path(__file__).resolve().parents[2] / f"src/main/resources/data/{MOD}/loot_tables/chests/atlantis"
TABLES = {}


def resource(name):
    return name if ":" in name else "minecraft:" + name


def uniform(low, high):
    return low if low == high else {"type": "minecraft:uniform", "min": low, "max": high}


def stack(name, low=1, high=1, weight=1):
    if name.startswith("@"):
        entry = {"type": "minecraft:loot_table", "name": PREFIX + name[1:]}
    elif name.startswith("#"):
        entry = {"type": "minecraft:tag", "name": resource(name[1:]), "expand": True}
    elif name.startswith("!"):
        if (low, high) != (1, 1):
            # set_count clamps to an item's max stack size. Each bottle must be its own stack.
            kind = resource(name[1:]).replace(":", "/")
            children = []
            for count in range(low, high + 1):
                amount = f"pools/potions/{kind}/{count}"
                if amount not in TABLES:
                    table(amount, pool(count, [stack(name)]))
                children.append(stack("@" + amount))
            choice = f"pools/potions/{kind}/range_{low}_{high}"
            if choice not in TABLES:
                table(choice, pool(1, children))
            return stack("@" + choice, weight=weight)
        entry = {"type": "minecraft:item", "name": "minecraft:potion",
                 "functions": [{"function": "minecraft:set_potion", "id": resource(name[1:])}]}
    else:
        entry = {"type": "minecraft:item", "name": resource(name)}
    if weight != 1:
        entry["weight"] = weight
    if (low, high) != (1, 1):
        entry.setdefault("functions", []).append({"function": "minecraft:set_count", "count": uniform(low, high)})
    return entry


def empty(weight):
    return {"type": "minecraft:empty", "weight": weight}


def pool(rolls, entries):
    return {"rolls": uniform(*rolls) if isinstance(rolls, tuple) else rolls, "entries": list(entries)}


def chance(entries, rolls=1):
    remainder = 100 - sum(row[3] for row in entries)
    assert remainder >= 0, entries
    return pool(rolls, [stack(*row) for row in entries] + ([empty(remainder)] if remainder else []))


def table(name, *pools):
    assert name not in TABLES, name
    TABLES[name] = {"type": "minecraft:chest", "pools": list(pools)}


def chest(name, ordinary, *, grade=None, supply=(), platinum=(), treasure=(), gear=(), extra=()):
    rolls = grade or ((3, 4) if name.startswith("medium/") or name.endswith("_core") else (2, 3))
    table(name, pool(rolls, [stack(*row) for row in ordinary]),
          *(chance(entries) for entries in (supply, platinum, treasure, gear) if entries), *extra)


def books(name, options):
    # Equal odds for levels within each candidate enchantment, retaining its specified total weight.
    multiple = lcm(*(high - low + 1 for _, low, high, _ in options))
    entries = []
    for enchantment, low, high, weight in options:
        for level in range(low, high + 1):
            entry = stack("enchanted_book", weight=weight * multiple // (high - low + 1))
            entry["functions"] = [{"function": "minecraft:set_nbt",
                                   "tag": '{StoredEnchantments:[{id:"minecraft:%s",lvl:%ds}]}' % (enchantment, level)}]
            entries.append(entry)
    table("pools/books/" + name, pool(1, entries))


def unique_heart(name, rolls, entries):
    """Keep the requested rolls and marginal odds. A repeated heart draw resolves as empty."""
    heart = next(e for e in entries if e[0] == "heart_of_the_sea")
    other = [e for e in entries if e != heart]
    weight = heart[3]
    blank = 100 - sum(e[3] for e in entries)
    root = "pools/treasure/" + name
    table(f"{root}/1", chance(entries))
    for n in range(2, rolls[1] + 1):
        table(f"{root}/{n}_heart", pool(1, [stack(*heart[:3])]), chance(other, n - 1))
        table(f"{root}/{n}_other", pool(1, [stack(*row) for row in other] + [empty(blank)]),
              pool(1, [stack(f"@{root}/{n - 1}")]))
        table(f"{root}/{n}", pool(1, [stack(f"@{root}/{n}_heart", weight=weight),
                                      stack(f"@{root}/{n}_other", weight=100 - weight)]))
    return pool(1, [stack(f"@{root}/{n}") for n in range(rolls[0], rolls[1] + 1)])


def define_tables():
    water = [("respiration", 2, 3, 1), ("aqua_affinity", 1, 1, 1), ("depth_strider", 2, 3, 1)]
    books("underwater", water)
    books("trident", [("impaling", 3, 5, 1), ("loyalty", 2, 3, 1), ("riptide", 2, 3, 1), ("channeling", 1, 1, 1)])
    books("combat", [("sharpness", 3, 5, 1), ("smite", 3, 5, 1), ("bane_of_arthropods", 3, 5, 1),
                     ("protection", 3, 4, 1), ("knockback", 1, 2, 1), ("looting", 2, 3, 1)])
    books("general", [("unbreaking", 2, 3, 1), ("efficiency", 3, 5, 1), ("fortune", 2, 3, 1),
                      ("protection", 2, 4, 1)] + water)
    books("advanced", [(e, n, n, w) for e, n, w in (
        ("mending", 1, 2), ("unbreaking", 3, 3), ("protection", 4, 3), ("sharpness", 5, 3),
        ("efficiency", 5, 3), ("fortune", 3, 2), ("looting", 3, 2), ("respiration", 3, 3),
        ("depth_strider", 3, 3), ("aqua_affinity", 1, 3), ("impaling", 5, 3), ("loyalty", 3, 2),
        ("riptide", 3, 2), ("channeling", 1, 1))])
    table("pools/sea_platinum_tools", pool(1, [stack(MOD + ":sea_platinum_" + tool) for tool in ("pickaxe", "axe", "shovel")]))
    table("pools/iron_armor", pool(1, [stack("iron_" + part) for part in ("helmet", "chestplate", "leggings", "boots")]))
    # Each sherd gets one ticket; the calling pool assigns the awarded stack size.
    table("pools/pottery_sherds", pool(1, [{"type": "minecraft:tag", "name": "minecraft:decorated_pot_sherds", "expand": True}]))

    nugget, ingot, block = (MOD + ":sea_platinum_" + part for part in ("nugget", "ingot", "block"))
    harpoon, platinum_harpoon = MOD + ":shark_tooth_harpoon", MOD + ":sea_platinum_harpoon"
    coral, cursed = MOD + ":coral_sword", MOD + ":cursed_coral_sword"
    tooth, bone, maw = MOD + ":shark_tooth", MOD + ":cuttlebone", MOD + ":fish_maw"
    short, long, merfolk = "!water_breathing", "!long_water_breathing", f"!{MOD}:merfolk"
    tool, sherd = "@pools/sea_platinum_tools", "@pools/pottery_sherds"
    general, underwater, combat, advanced = ("@pools/books/" + category for category in ("general", "underwater", "combat", "advanced"))

    chest("small/house_01", [("copper_ingot", 2, 5), ("gold_nugget", 3, 10), ("bowl", 1, 3)],
          supply=[("bread", 2, 5, 70)], treasure=[("emerald", 1, 2, 15)])
    chest("small/house_02", [("clay_ball", 4, 10), ("brick", 3, 8), ("gold_nugget", 3, 8)],
          supply=[("bread", 1, 3, 40)], treasure=[(sherd, 1, 2, 40)])
    chest("small/house_03", [("copper_ingot", 3, 6), ("gold_nugget", 4, 12), ("gold_ingot", 1, 3)],
          supply=[("bread", 2, 4, 60)], platinum=[(nugget, 1, 3, 10)], treasure=[("emerald", 1, 3, 20)])
    chest("small/shop", [("emerald", 2, 4), ("prismarine_shard", 3, 6)],
          supply=[("bread", 3, 6, 45), ("dried_kelp", 3, 8, 30), (short, 1, 1, 20)],
          treasure=[("nautilus_shell", 1, 2, 35), (tooth, 1, 3, 30), (bone, 1, 1, 20)], gear=[(harpoon, 1, 2, 20)])
    chest("small/shrine", [("gold_nugget", 5, 12), ("gold_ingot", 2, 4), ("prismarine_crystals", 3, 6)],
          supply=[(short, 1, 1, 25)], platinum=[(nugget, 2, 4, 20)], treasure=[("nautilus_shell", 1, 2, 50)])
    chest("small/warehouse", [("iron_ingot", 3, 8), ("copper_ingot", 4, 10), ("gold_ingot", 2, 4), ("prismarine_shard", 3, 8)],
          supply=[("bread", 3, 8, 50), (short, 1, 2, 35)], platinum=[(nugget, 3, 6, 30), (ingot, 1, 1, 10)],
          treasure=[("nautilus_shell", 1, 2, 30), (tooth, 1, 3, 25), (bone, 1, 2, 20)],
          gear=[(harpoon, 1, 3, 20), (tool, 1, 1, 5)])

    hide_pool = chance([(MOD + ":sea_drake_hide", 3, 6, 30)])
    chest("medium/domus", [("gold_ingot", 3, 6), ("emerald", 3, 6), ("gold_nugget", 6, 15)],
          supply=[("bread", 3, 6, 40), (short, 1, 2, 30), (long, 1, 1, 15)], platinum=[(nugget, 3, 8, 50), (ingot, 1, 2, 20)],
          treasure=[("diamond", 1, 3, 25), ("heart_of_the_sea", 1, 1, 15), (maw, 1, 1, 10)],
          gear=[(coral, 1, 1, 20), (tool, 1, 1, 15)], extra=[hide_pool])
    chest("medium/stoa", [("copper_ingot", 5, 12), ("gold_ingot", 2, 5), ("emerald", 3, 8), ("prismarine_shard", 4, 10)],
          supply=[("bread", 2, 5, 35), (short, 1, 2, 35), (long, 1, 1, 15)], platinum=[(nugget, 3, 6, 40), (ingot, 1, 1, 15)],
          treasure=[("nautilus_shell", 1, 3, 45)], gear=[(coral, 1, 1, 15), (tool, 1, 1, 10), (harpoon, 1, 3, 15)])
    chest("medium/bouleuterion", [("book", 2, 5), ("gold_ingot", 3, 6), ("emerald", 3, 6)],
          supply=[(short, 1, 1, 20)], platinum=[(nugget, 2, 6, 40), (ingot, 1, 1, 15)],
          treasure=[(general, 1, 1, 35)], gear=[(coral, 1, 1, 20)])
    chest("medium/lighthouse", [("prismarine_crystals", 4, 10), ("copper_ingot", 3, 8), ("paper", 3, 6)],
          supply=[("bread", 2, 5, 20), (short, 1, 2, 45), (long, 1, 1, 30)], platinum=[(nugget, 2, 5, 30)],
          treasure=[("compass", 1, 1, 25), ("spyglass", 1, 1, 25), ("heart_of_the_sea", 1, 1, 30)])
    chest("medium/thermae", [("prismarine_shard", 4, 10), ("prismarine_crystals", 4, 10), ("gold_ingot", 2, 4)],
          supply=[(short, 1, 3, 60), (long, 1, 2, 30)],
          treasure=[("sponge", 1, 3, 30), ("nautilus_shell", 1, 3, 35), (underwater, 1, 1, 20)])

    library = [("book", 3, 8), ("paper", 4, 16), ("gold_ingot", 3, 6), ("emerald", 3, 6)]
    chest("large/library", library, extra=[hide_pool])
    chest("large/library_core", library, supply=[(long, 1, 1, 20)], platinum=[(nugget, 4, 8, 40), (ingot, 1, 2, 25)],
          treasure=[(general, 1, 1, 30), ("diamond", 1, 4, 30), (advanced, 1, 1, 20)],
          extra=[pool(1, [stack(advanced)])])
    temple = [("gold_ingot", 4, 10), ("prismarine_crystals", 4, 10), ("prismarine_shard", 4, 10), ("emerald", 3, 8)]
    chest("large/temple", temple)
    chest("large/temple_core", temple, supply=[(short, 1, 2, 30), (long, 1, 2, 40), (merfolk, 1, 1, 15)],
          platinum=[(nugget, 5, 12, 40), (ingot, 2, 4, 50)], gear=[(coral, 1, 1, 40), ("trident", 1, 1, 20), (cursed, 1, 1, 10)],
          extra=[unique_heart("temple", (1, 2), [("nautilus_shell", 2, 4, 30), ("heart_of_the_sea", 1, 1, 30), (underwater, 1, 1, 25)])])
    chest("large/theatre", [("gold_nugget", 6, 18), ("gold_ingot", 3, 6), ("emerald", 3, 5), ("copper_ingot", 4, 10)],
          supply=[("bread", 2, 5, 50)], platinum=[(nugget, 2, 5, 15)], treasure=[(sherd, 1, 3, 40)])
    arena = [("iron_ingot", 4, 12), ("gold_ingot", 3, 8), ("prismarine_shard", 3, 8)]
    chest("large/amphitheatre", arena, gear=[("iron_sword", 1, 1, 20), ("@pools/iron_armor", 1, 1, 30), (harpoon, 1, 2, 20)],
          extra=[hide_pool])
    chest("large/amphitheatre_core", arena, supply=[("bread", 3, 8, 40), (short, 1, 2, 30), (long, 1, 1, 25)],
          platinum=[(nugget, 4, 9, 30), (ingot, 2, 5, 60)], gear=[(coral, 1, 1, 40), ("trident", 1, 1, 25), (platinum_harpoon, 1, 2, 15), (harpoon, 2, 4, 15)],
          extra=[chance([("diamond", 2, 4, 30), (combat, 1, 1, 35), (tooth, 2, 5, 25)], (1, 2))])
    chest("large/palace", [("gold_ingot", 4, 10), ("gold_nugget", 8, 20), ("emerald", 3, 8),
                          ("prismarine_shard", 4, 10), ("prismarine_crystals", 4, 10), ("copper_ingot", 3, 8)],
          supply=[("bread", 3, 8, 45), (short, 1, 2, 30), (long, 1, 1, 20)], platinum=[(nugget, 4, 9, 50), (ingot, 1, 2, 25)],
          treasure=[("heart_of_the_sea", 1, 1, 20), ("nautilus_shell", 1, 3, 20), ("gold_block", 1, 2, 15),
                    ("diamond", 1, 3, 20), (advanced, 1, 1, 15)], gear=[(coral, 1, 1, 20), (tool, 1, 1, 15)],
          extra=[hide_pool])
    chest("large/palace_core", [("gold_ingot", 5, 12), ("gold_nugget", 10, 24), ("emerald", 4, 10),
                               ("prismarine_shard", 5, 12), ("prismarine_crystals", 5, 12)],
          supply=[(long, 1, 2, 50), (merfolk, 1, 1, 25)], platinum=[(ingot, 4, 8, 70), (block, 1, 1, 10)],
          gear=[("trident", 1, 1, 50), (cursed, 1, 1, 50)],
          extra=[unique_heart("palace", (2, 3), [("gold_block", 1, 2, 15), ("diamond", 2, 4, 20),
                                               ("nautilus_shell", 2, 4, 20), ("heart_of_the_sea", 1, 1, 15), (advanced, 1, 1, 20)])])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="verify the checked-in loot JSON")
    check = parser.parse_args().check
    define_tables()
    for name, data in TABLES.items():
        path = OUTPUT / (name + ".json")
        content = json.dumps(data, indent=2) + "\n"
        if check:
            assert path.read_text(encoding="utf-8") == content, path
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content, encoding="utf-8")
    print(f"{len(TABLES)} Atlantis loot tables {'verified' if check else 'exported'}")
