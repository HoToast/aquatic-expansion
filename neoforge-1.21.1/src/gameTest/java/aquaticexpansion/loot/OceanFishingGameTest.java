package aquaticexpansion.loot;

import net.minecraft.world.level.GameType;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.HairtailSpawns;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OceanFishingGameTest {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String TEMPLATE = "sea_urchin_contact";

    @GameTest(template = TEMPLATE, timeoutTicks = 120)
    public static void oceanCatchWeightsAndBobberBiome(GameTestHelper test) {
        Item bream = ModItems.RAW_SEA_BREAM.get();
        Item mackerel = ModItems.RAW_MACKEREL.get();
        Item tuna = ModItems.RAW_SKIPJACK_TUNA.get();
        Item cuttlefish = ModItems.RAW_CUTTLEFISH.get();
        Item angelfish = ModItems.RAW_MARINE_ANGELFISH.get();
        Item grouper = ModItems.RAW_GROUPER.get();
        Item barracuda = ModItems.RAW_BARRACUDA.get();
        Item anglerfish = ModItems.RAW_ANGLERFISH.get();
        Item urchin = ModItems.RAW_SEA_URCHIN.get();
        Item lionfish = ModItems.RAW_LIONFISH.get();
        Item hairtail = ModItems.RAW_HAIRTAIL.get();

        // Fishing uses vanilla weights before Forge modifiers and effective mod weights, in tenths.
        var pools = Map.of(
                Biomes.WARM_OCEAN, Map.ofEntries(Map.entry(bream, 30),
                        Map.entry(Items.TROPICAL_FISH, 50), Map.entry(Items.PUFFERFISH, 150), Map.entry(angelfish, 54),
                        Map.entry(grouper, 30), Map.entry(barracuda, 30), Map.entry(cuttlefish, 60),
                        Map.entry(urchin, 120), Map.entry(lionfish, 30)),
                Biomes.LUKEWARM_OCEAN, Map.ofEntries(Map.entry(bream, 60),
                        Map.entry(Items.COD, 150), Map.entry(Items.TROPICAL_FISH, 50), Map.entry(Items.PUFFERFISH, 50),
                        Map.entry(mackerel, 100), Map.entry(angelfish, 54), Map.entry(grouper, 50),
                        Map.entry(barracuda, 20), Map.entry(cuttlefish, 60), Map.entry(urchin, 120),
                        Map.entry(lionfish, 20), Map.entry(tuna, 50)),
                Biomes.DEEP_LUKEWARM_OCEAN, Map.ofEntries(Map.entry(bream, 60),
                        Map.entry(Items.COD, 80), Map.entry(Items.TROPICAL_FISH, 50), Map.entry(Items.PUFFERFISH, 50),
                        Map.entry(mackerel, 100), Map.entry(angelfish, 36), Map.entry(grouper, 60),
                        Map.entry(barracuda, 20), Map.entry(cuttlefish, 40), Map.entry(urchin, 120), Map.entry(tuna, 100),
                        Map.entry(hairtail, 84)),
                Biomes.OCEAN, Map.ofEntries(Map.entry(bream, 80),
                        Map.entry(Items.COD, 100), Map.entry(mackerel, 220), Map.entry(cuttlefish, 40),
                        Map.entry(urchin, 120), Map.entry(tuna, 120)),
                Biomes.COLD_OCEAN, Map.ofEntries(Map.entry(bream, 30),
                        Map.entry(Items.COD, 150), Map.entry(Items.SALMON, 150), Map.entry(mackerel, 220),
                        Map.entry(cuttlefish, 20), Map.entry(urchin, 120), Map.entry(tuna, 80)),
                Biomes.DEEP_OCEAN, Map.ofEntries(Map.entry(bream, 80),
                        Map.entry(Items.COD, 100), Map.entry(mackerel, 170), Map.entry(cuttlefish, 20),
                        Map.entry(urchin, 120), Map.entry(tuna, 180), Map.entry(hairtail, 84)),
                Biomes.DEEP_COLD_OCEAN, Map.ofEntries(Map.entry(bream, 30),
                        Map.entry(Items.COD, 150), Map.entry(Items.SALMON, 150), Map.entry(mackerel, 170),
                        Map.entry(cuttlefish, 20), Map.entry(urchin, 120), Map.entry(tuna, 120), Map.entry(hairtail, 35)),
                Biomes.FROZEN_OCEAN, Map.ofEntries(Map.entry(Items.SALMON, 150), Map.entry(tuna, 20)),
                Biomes.DEEP_FROZEN_OCEAN, Map.ofEntries(Map.entry(Items.SALMON, 150), Map.entry(tuna, 40),
                        Map.entry(hairtail, 14)),
                PelagicBiomes.PELAGIC_OCEAN, Map.of(Items.COD, 600, Items.SALMON, 250, Items.TROPICAL_FISH, 20,
                        Items.PUFFERFISH, 130, hairtail, 70));
        Set<Item> allCatches = Set.of(bream, mackerel, cuttlefish, angelfish, grouper, barracuda, anglerfish, urchin, lionfish,
                hairtail, tuna, ModItems.SAILFISH_FILLET.get(), ModItems.RAW_CATFISH.get(), ModItems.RAW_STURGEON.get());
        var level = test.getLevel();
        // Select adjacent special and ordinary chunks by seed alone, without loading the search area.
        ChunkPos center = new ChunkPos(test.absolutePos(BlockPos.ZERO));
        long seed = level.getSeed();
        BlockPos pair = BlockPos.findClosestMatch(new BlockPos(center.x, 0, center.z), 16, 0,
                p -> HairtailSpawns.isRibbonfishChunk(seed, p.getX(), p.getZ())
                        && !HairtailSpawns.isRibbonfishChunk(seed, p.getX() + 1, p.getZ())).orElseThrow();
        BlockPos special = new ChunkPos(pair.getX(), pair.getZ()).getMiddleBlockPosition(52);
        BlockPos bobberPos = special.east(16);
        BlockPos playerPos = bobberPos.offset(0, 0, 20);
        test.assertTrue(HairtailSpawns.isRibbonfishChunk(seed, special)
                && !HairtailSpawns.isRibbonfishChunk(seed, bobberPos), "Expected opposite sides of a ribbonfish boundary");
        LootTable fishing = table(level, BuiltInLootTables.FISHING_FISH);
        FishingHook hook = hook(test, bobberPos, playerPos);
        FishingHook specialHook = hook(test, special, playerPos);
        List<Runnable> undo = new ArrayList<>();
        int samples = 8000;
        try {
            setBiome(level, playerPos, Biomes.BEACH, undo);
            for (var pool : pools.entrySet()) {
                var biome = pool.getKey();
                List<Runnable> restoreBobber = new ArrayList<>();
                try {
                    setBiome(level, bobberPos, biome, restoreBobber);
                    var hookBiome = level.getBiome(bobberPos);
                    test.assertTrue(level.getBiome(playerPos).is(Biomes.BEACH) && hookBiome.is(biome),
                            "The hook and the player must occupy different biomes");
                    if (pool.getValue().containsKey(angelfish)) {
                        test.assertTrue(OceanFishing.Species.TROPICAL_FISH.scaledWeight(hookBiome) == pool.getValue().get(Items.TROPICAL_FISH)
                                        && OceanFishing.Species.MARINE_ANGELFISH.scaledWeight(hookBiome) == pool.getValue().get(angelfish),
                                "Wrong tropical fish or angelfish fishing multiplier in " + biome.location());
                    }
                    Map<Item, Integer> actual = sample(test, fishing, params(level, hook, 0), samples);
                    if (pool.getValue().containsKey(hairtail)) {
                        setBiome(level, special, biome, restoreBobber);
                        test.assertTrue(level.getBiome(special).is(biome)
                                        && OceanFishing.Species.HAIRTAIL.scaledWeight(hookBiome) == pool.getValue().get(hairtail),
                                "Wrong regional hairtail weight in " + biome);
                        // sample() replays the same seeds for both hooks.
                        var other = sample(test, fishing, params(level, specialHook, 0), samples);
                        test.assertTrue(actual.equals(other), "Ribbonfish chunk changed catches in " + biome + ": " + other);
                        LOGGER.info("Hairtail in {} ordinary/special chunks: {}/{} of {} each",
                                biome.location(), actual.get(hairtail), other.get(hairtail), samples);
                    }
                    test.assertTrue(actual.keySet().equals(pool.getValue().keySet()),
                            biome.location() + " has wrong catch candidates: " + actual);
                    int units = pool.getValue().values().stream().mapToInt(Integer::intValue).sum();
                    for (var entry : pool.getValue().entrySet()) {
                        int count = actual.get(entry.getKey());
                        double expected = samples * (double) entry.getValue() / units;
                        test.assertTrue(Math.abs(count - expected) <= Math.max(12, 5 * Math.sqrt(expected)),
                                biome.location() + " incorrect weight for " + entry.getKey() + ": " + count + " expected " + expected);
                    }
                    LOGGER.info("Unified ocean fish pool {}: {}", biome.location(), actual);
                } finally {
                    restore(restoreBobber);
                }
            }
            BlockPos midnight = special.atY(-16);
            setBiome(level, midnight, PelagicBiomes.MIDNIGHT_ZONE, undo);
            specialHook.setPos(Vec3.atCenterOf(midnight));
            test.assertTrue(level.getBiome(midnight).is(PelagicBiomes.MIDNIGHT_ZONE)
                            && !sample(test, fishing, params(level, specialHook, 0), 1000).containsKey(hairtail),
                    "A ribbonfish chunk must not grant hairtail in the midnight zone");
            for (var biome : List.of(Biomes.SWAMP, Biomes.MANGROVE_SWAMP)) {
                List<Runnable> restoreBobber = new ArrayList<>();
                try {
                    setBiome(level, bobberPos, biome, restoreBobber);
                    var drops = sample(test, fishing, params(level, hook, 0), 350);
                    test.assertTrue(drops.keySet().stream().noneMatch(allCatches::contains), biome + " changed vanilla fishing");
                    test.assertTrue(drops.keySet().stream().allMatch(item -> item != ModItems.ANGLERFISH_LIVER.get()
                            && item != ModItems.CUTTLEBONE.get()), biome + " produced an ocean treasure");
                } finally {
                    restore(restoreBobber);
                }
            }
        } finally {
            specialHook.discard();
            hook.discard();
            restore(undo);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void riverUsesOneWeightedFishPoolAtTheBobber(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(2, 12, 2));
        var angler = pos.offset(0, 0, 20);
        var catfish = ModItems.RAW_CATFISH.get();
        List<Runnable> undo = new ArrayList<>();
        FishingHook hook = null;
        try {
            setBiome(level, pos, Biomes.RIVER, undo);
            setBiome(level, angler, Biomes.BEACH, undo);
            var biome = level.getBiome(pos);
            test.assertTrue(biome.is(Biomes.RIVER) && level.getBiome(angler).is(Biomes.BEACH),
                    "Expected the bobber in a river and the player on a beach");
            test.assertTrue(OceanFishing.Species.CATFISH.scaledWeight(biome) == 20
                    && OceanFishing.Species.SALMON.scaledWeight(biome) == 50,
                    "River weights in tenths must be 20 (catfish) and 50 (salmon)");
            prepareWater(level, pos, false);
            hook = hook(test, pos, angler);
            positionReadyHook(hook, pos);
            test.assertTrue(hook.isOpenWaterFishing(), "River was not open water");
            int rolls = 8000;
            var fish = sample(test, table(level, BuiltInLootTables.FISHING_FISH), params(level, hook, 0), rolls);
            test.assertTrue(fish.keySet().equals(Set.of(catfish, Items.SALMON))
                    && Math.abs(fish.get(catfish) - rolls * 2.0 / 7.0) < 220,
                    "Wrong river catches or relative weights: " + fish);
            var treasure = sample(test, table(level, BuiltInLootTables.FISHING_TREASURE), params(level, hook, 3), 1000);
            test.assertTrue(treasure.containsKey(Items.NAME_TAG) && !treasure.containsKey(catfish)
                    && !treasure.containsKey(ModItems.CUTTLEBONE.get()) && !treasure.containsKey(ModItems.ANGLERFISH_LIVER.get()),
                    "River treasure changed: " + treasure);
            var junk = sample(test, table(level, BuiltInLootTables.FISHING_JUNK), params(level, hook, 3), 1000);
            test.assertTrue(junk.containsKey(Items.STICK) && !junk.containsKey(catfish), "River junk changed: " + junk);
            LOGGER.info("Unified river fish pool, bobber in river and player on beach: {}", fish);
        } finally {
            if (hook != null) hook.discard();
            restore(undo);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void frozenRiverUsesFractionalSturgeonWeightAtTheBobber(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(2, 12, 2));
        var angler = pos.offset(0, 0, 20);
        var sturgeon = ModItems.RAW_STURGEON.get();
        List<Runnable> undo = new ArrayList<>();
        FishingHook hook = null;
        try {
            setBiome(level, pos, Biomes.FROZEN_RIVER, undo);
            setBiome(level, angler, Biomes.RIVER, undo);
            var biome = level.getBiome(pos);
            test.assertTrue(biome.is(Biomes.FROZEN_RIVER) && level.getBiome(angler).is(Biomes.RIVER),
                    "Expected the bobber and angler in different river biomes");
            test.assertTrue(OceanFishing.Species.STURGEON.scaledWeight(biome) == 5
                            && OceanFishing.Species.SALMON.scaledWeight(biome) == 50,
                    "Frozen river weight must be five tenths for sturgeon and fifty for salmon");

            prepareWater(level, pos, false);
            hook = hook(test, pos, angler);
            positionReadyHook(hook, pos);
            int rolls = 8000;
            var fish = sample(test, table(level, BuiltInLootTables.FISHING_FISH), params(level, hook, 0), rolls);
            test.assertTrue(fish.keySet().equals(Set.of(sturgeon, Items.SALMON))
                            && Math.abs(fish.get(sturgeon) - rolls / 11.0) < 150,
                    "Wrong frozen river catches or relative weights: " + fish);

            var treasure = sample(test, table(level, BuiltInLootTables.FISHING_TREASURE), params(level, hook, 3), 1000);
            var junk = sample(test, table(level, BuiltInLootTables.FISHING_JUNK), params(level, hook, 3), 1000);
            var excluded = Set.of(sturgeon, ModItems.CAVIAR.get(), ModItems.COOKED_STURGEON.get(),
                    ModItems.STURGEON_BUCKET.get(), ModItems.ANGLERFISH_LIVER.get(), ModItems.CUTTLEBONE.get());
            test.assertTrue(hook.isOpenWaterFishing() && treasure.containsKey(Items.NAME_TAG) && junk.containsKey(Items.STICK)
                            && treasure.keySet().stream().noneMatch(excluded::contains)
                            && junk.keySet().stream().noneMatch(excluded::contains),
                    "Frozen river treasure or junk changed: " + treasure + "; " + junk);
            LOGGER.info("Unified frozen river fish pool, player in ordinary river: {}", fish);
        } finally {
            if (hook != null) hook.discard();
            restore(undo);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120)
    public static void oceanTreasureUsesVanillaWaterAndLuck(GameTestHelper test) {
        BlockPos pos = test.absolutePos(new BlockPos(2, 12, 2));
        var level = test.getLevel();
        var liver = ModItems.ANGLERFISH_LIVER.get();
        var bone = ModItems.CUTTLEBONE.get();
        LootTable fishing = table(level, BuiltInLootTables.FISHING);
        LootTable treasure = table(level, BuiltInLootTables.FISHING_TREASURE);
        LootTable fish = table(level, BuiltInLootTables.FISHING_FISH);
        List<Runnable> undo = new ArrayList<>();
        try {
            setBiome(level, pos, Biomes.DEEP_OCEAN, undo);
            prepareWater(level, pos, false);
            var open = readyHook(test, pos);
            test.assertTrue(open.isOpenWaterFishing(), "Vanilla hook failed to recognize open water");
            var deepTreasure = sample(test, treasure, params(level, open, 0), 2500);
            test.assertTrue(!deepTreasure.containsKey(liver) && deepTreasure.containsKey(bone)
                    && deepTreasure.containsKey(Items.NAME_TAG), "Wrong treasure candidates in deep ocean");
            var noLuck = sample(test, fishing, params(level, open, 0), 8000);
            var lucky = sample(test, fishing, params(level, open, 3), 8000);
            var ordinary = sample(test, fish, params(level, open, 0), 3000).keySet();
            int fishCount = countItems(noLuck, ordinary);
            int treasureCount = countItems(noLuck, deepTreasure.keySet());
            int junkCount = 8000 - fishCount - treasureCount;
            test.assertTrue(Math.abs(fishCount - 6800) < 180 && Math.abs(treasureCount - 400) < 100
                    && Math.abs(junkCount - 800) < 150, "Top-level fishing branch proportions changed");
            LOGGER.info("Unenchanted ocean fishing branches: fish {}, treasure {}, junk {}", fishCount, treasureCount, junkCount);
            int unenchantedBone = noLuck.getOrDefault(bone, 0);
            int luckyBone = lucky.getOrDefault(bone, 0);
            test.assertTrue(unenchantedBone > 0 && luckyBone > unenchantedBone + 15,
                    "Luck of the Sea stopped increasing the deep treasure rate: " + unenchantedBone + "/" + luckyBone);
            test.assertTrue(noLuck.containsKey(Items.COD) && noLuck.containsKey(Items.STICK)
                    && noLuck.containsKey(Items.NAME_TAG), "Vanilla fish, junk, or treasure disappeared");
            open.discard();

            prepareWater(level, pos, true);
            var closed = readyHook(test, pos);
            test.assertTrue(!closed.isOpenWaterFishing(), "Vanilla hook accepted an obstructed pool");
            var closedDrops = sample(test, fishing, params(level, closed, 3), 3500);
            test.assertTrue(!closedDrops.containsKey(bone) && !closedDrops.containsKey(Items.NAME_TAG),
                    "A closed-water catch produced treasure");
            test.assertTrue(!sample(test, treasure, params(level, closed, 3), 350).containsKey(bone),
                    "Direct treasure table access ignored the hook's open-water state");
            closed.discard();

            setBiome(level, pos, Biomes.WARM_OCEAN, undo);
            prepareWater(level, pos, false);
            var warm = readyHook(test, pos);
            var warmTreasure = sample(test, treasure, params(level, warm, 0), 2500);
            test.assertTrue(warmTreasure.containsKey(bone) && !warmTreasure.containsKey(liver)
                    && warmTreasure.containsKey(Items.NAME_TAG), "Wrong treasure candidates in warm ocean");
            var fishDrops = sample(test, fish, params(level, warm, 3), 350);
            test.assertTrue(!fishDrops.containsKey(liver) && !fishDrops.containsKey(bone),
                    "A treasure was added to the fish loot table");
            warm.discard();
            LOGGER.info("Ocean treasury results: deep={}, warm={}, cuttlebone at luck 0/3={}/{} of 8000",
                    deepTreasure, warmTreasure, unenchantedBone, luckyBone);
        } finally {
            restore(undo);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "fishing_entries")
    public static void anglerfishIsAbsentFromFishingTables(GameTestHelper test) {
        // A zero-weight or unfulfilled condition would also pass a sampling-only test.
        for (var species : OceanFishing.Species.values()) {
            test.assertTrue(!species.name().equals("ANGLERFISH"), "Dormant anglerfish fishing candidate");
        }
        var json = JsonParser.parseString("""
                {"type":"minecraft:fishing","pools":[{"rolls":1,"entries":[
                  {"type":"minecraft:item","name":"minecraft:name_tag"}
                ]}]}
                """);
        LootDataType.TABLE.deserialize(BuiltInLootTables.FISHING_TREASURE.location(),
                test.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE), json).orElseThrow();
        var entries = json.getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries");
        test.assertTrue(entries.size() == 2 && !json.toString().contains("anglerfish"), "Unexpected treasure " + json);
        var extra = entries.get(1).getAsJsonObject();
        test.assertTrue(extra.get("name").getAsString().equals(ModItems.CUTTLEBONE.getId().toString())
                && extra.get("weight").getAsInt() == 2, "Cuttlebone treasure changed");
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void oceanCatchPreservesAdditionalLootEntries(GameTestHelper test) {
        // A neighboring mod's weighted entry and independent pool should both survive our hook.
        var json = JsonParser.parseString("""
                {"type":"minecraft:fishing","pools":[
                  {"rolls":1,"entries":[
                    {"type":"minecraft:item","name":"minecraft:cod","weight":60},
                    {"type":"minecraft:item","name":"minecraft:salmon","weight":25},
                    {"type":"minecraft:item","name":"minecraft:tropical_fish","weight":2},
                    {"type":"minecraft:item","name":"minecraft:pufferfish","weight":13},
                    {"type":"minecraft:item","name":"minecraft:diamond","weight":100}
                  ]},
                  {"rolls":1,"entries":[{"type":"minecraft:item","name":"minecraft:gold_nugget"}]}
                ]}
                """);
        var level = test.getLevel();
        LootTable table = LootDataType.TABLE.deserialize(BuiltInLootTables.FISHING_FISH.location(),
                level.registryAccess().createSerializationContext(JsonOps.INSTANCE), json).orElseThrow();
        BlockPos pos = test.absolutePos(new BlockPos(2, 12, 2));
        List<Runnable> undo = new ArrayList<>();
        try {
            setBiome(level, pos, Biomes.WARM_OCEAN, undo);
            var hook = hook(test, pos, pos.offset(0, 0, 6));
            var params = params(level, hook, 0);
            var random = RandomSource.create(721988);
            int diamonds = 0;
            int specials = 0;
            for (int i = 0; i < 4000; i++) {
                var drops = table.getRandomItems(params, random.nextLong());
                test.assertTrue(drops.size() == 2 && drops.get(1).is(Items.GOLD_NUGGET), "An additional pool was changed");
                Item result = drops.get(0).getItem();
                if (result == Items.DIAMOND) {
                    diamonds++;
                } else if (result == ModItems.RAW_MARINE_ANGELFISH.get()) {
                    specials++;
                }
            }
            test.assertTrue(Math.abs(diamonds - 2000) < 150 && specials > 100,
                    "A compatible neighboring loot entry lost its weight: " + diamonds + " diamonds, " + specials + " angelfish");
            hook.discard();
        } finally {
            restore(undo);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void reelingOceanFishGivesOneItemAndVanillaExperience(GameTestHelper test) {
        verifyReel(test, Biomes.DEEP_FROZEN_OCEAN, ModItems.RAW_SKIPJACK_TUNA.get());
    }

    @GameTest(template = TEMPLATE)
    public static void reelingRiverFishGivesOneItemAndDoesNotSpawnCatfish(GameTestHelper test) {
        verifyReel(test, Biomes.RIVER, ModItems.RAW_CATFISH.get());
    }

    private static void verifyReel(GameTestHelper test, ResourceKey<Biome> biome, Item specialCatch) {
        var level = test.getLevel();
        // Vanilla adds 0.5 to the player's Z when creating XP. Keep both query boxes inside one ticking chunk.
        var anchor = test.absolutePos(new BlockPos(2, 12, 2));
        BlockPos pos = level.getChunkAt(anchor).getPos().getMiddleBlockPosition(anchor.getY()).north(4);
        BlockPos playerPos = pos.south(8);
        test.assertTrue(level.isPositionEntityTicking(pos) && level.isPositionEntityTicking(playerPos.south()),
                "Inactive fishing fixture at " + pos + ", player=" + playerPos);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ocean_fishing_test"));
        player.moveTo(Vec3.atBottomCenterOf(playerPos));
        var tool = new ItemStack(Items.FISHING_ROD);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        List<Runnable> undo = new ArrayList<>();
        try {
            setBiome(level, pos, biome, undo);
            prepareWater(level, pos, false);
            var itemBox = new AABB(pos).inflate(1);
            var xpBox = new AABB(playerPos).inflate(1);
            int special = 0;
            for (int i = 0; i < 35; i++) {
                var hook = new FishingHook(player, level, 0, 0);
                positionReadyHook(hook, pos);
                int previousDamage = tool.getDamageValue();
                tool.use(level, player, InteractionHand.MAIN_HAND);
                var drops = level.getEntitiesOfClass(ItemEntity.class, itemBox);
                var xp = level.getEntitiesOfClass(ExperienceOrb.class, xpBox);
                test.assertTrue(tool.getDamageValue() == previousDamage + 1
                        && hook.isRemoved() && player.fishing == null, "A successful reel changed rod durability or hook cleanup");
                test.assertTrue(drops.size() == 1 && expectedStackSize(drops.get(0).getItem()),
                        "Unexpected item reward at " + pos + ", reel=" + i + ", drops="
                                + drops.stream().map(ItemEntity::getItem).toList());
                test.assertTrue(xp.size() == 1 && xp.get(0).getValue() >= 1 && xp.get(0).getValue() <= 6,
                        "Expected one XP orb worth 1-6 at " + playerPos + ", reel=" + i + ", values="
                                + xp.stream().map(ExperienceOrb::getValue).toList());
                var stack = drops.get(0).getItem();
                if (stack.is(specialCatch)) {
                    special++;
                }
                test.assertTrue(level.getEntitiesOfClass(Mob.class, itemBox).isEmpty(), "Fishing spawned a live mob");
                drops.forEach(ItemEntity::discard);
                xp.forEach(ExperienceOrb::discard);
            }
            test.assertTrue(special > 0, "The normal rod path never returned " + specialCatch);
        } finally {
            player.discard();
            restore(undo);
        }
        test.succeed();
    }

    private static FishingHook hook(GameTestHelper test, BlockPos pos, BlockPos playerPos) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(Vec3.atBottomCenterOf(playerPos));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        var hook = new FishingHook(player, test.getLevel(), 0, 0);
        hook.setPos(Vec3.atBottomCenterOf(pos).add(0, 0.75, 0));
        hook.setDeltaMovement(Vec3.ZERO);
        return hook;
    }

    private static FishingHook readyHook(GameTestHelper test, BlockPos pos) {
        FishingHook hook = hook(test, pos, pos.offset(0, 0, 6));
        positionReadyHook(hook, pos);
        return hook;
    }

    private static void positionReadyHook(FishingHook hook, BlockPos pos) {
        hook.setPos(Vec3.atBottomCenterOf(pos).add(0, 0.75, 0));
        hook.setDeltaMovement(Vec3.ZERO);
        try {
            Field nibble = FishingHook.class.getDeclaredField("nibble");
            nibble.setAccessible(true);
            nibble.setInt(hook, 10);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not stage the vanilla hook's bite timer", e);
        }
        hook.tick();
        hook.tick();
    }

    private static LootParams params(ServerLevel level, FishingHook hook, float luck) {
        return new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, hook.position())
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD))
                .withParameter(LootContextParams.THIS_ENTITY, hook)
                .withParameter(LootContextParams.ATTACKING_ENTITY, hook.getOwner())
                .withLuck(luck).create(LootContextParamSets.FISHING);
    }

    private static LootTable table(ServerLevel level, ResourceKey<LootTable> id) {
        return level.getServer().reloadableRegistries().getLootTable(id);
    }

    private static Map<Item, Integer> sample(GameTestHelper test, LootTable loot, LootParams params, int count) {
        Map<Item, Integer> counts = new HashMap<>();
        var random = RandomSource.create(617395);
        for (int i = 0; i < count; i++) {
            var drops = loot.getRandomItems(params, random.nextLong());
            test.assertTrue(drops.size() == 1 && expectedStackSize(drops.get(0)),
                    "Expected exactly one item from the standard fishing loot table, got " + drops);
            counts.merge(drops.get(0).getItem(), 1, Integer::sum);
        }
        return counts;
    }

    private static int countItems(Map<Item, Integer> catches, Set<Item> items) {
        return items.stream().mapToInt(item -> catches.getOrDefault(item, 0)).sum();
    }

    private static boolean expectedStackSize(ItemStack stack) {
        return stack.getCount() == (stack.is(Items.INK_SAC) ? 10 : 1);
    }

    private static void prepareWater(ServerLevel level, BlockPos pos, boolean obstructed) {
        for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 2, 2))) {
            var block = cell.getY() <= pos.getY() ? Blocks.WATER : Blocks.AIR;
            level.setBlockAndUpdate(cell, block.defaultBlockState());
        }
        if (obstructed) {
            level.setBlockAndUpdate(pos.offset(2, 0, 0), Blocks.STONE.defaultBlockState());
        }
    }

    private static void setBiome(ServerLevel level, BlockPos center, ResourceKey<Biome> key, List<Runnable> undo) {
        var biome = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(key);
        int qx = QuartPos.fromBlock(center.getX());
        int qy = QuartPos.fromBlock(center.getY());
        int qz = QuartPos.fromBlock(center.getZ());
        // The vanilla biome zoomer selects from nearby quart cells around the queried block.
        for (int x = qx - 1; x <= qx + 1; x++) {
            for (int y = qy - 1; y <= qy + 1; y++) {
                for (int z = qz - 1; z <= qz + 1; z++) {
                    setQuartBiome(level, x, y, z, biome, undo);
                }
            }
        }
    }

    private static void setQuartBiome(ServerLevel level, int x, int y, int z, Holder<Biome> biome,
                                     List<Runnable> undo) {
        var chunk = level.getChunk(x >> 2, z >> 2);
        var section = chunk.getSection(chunk.getSectionIndex(QuartPos.toBlock(y)));
        var biomes = (PalettedContainer<Holder<Biome>>) section.getBiomes();
        var original = biomes.getAndSet(x & 3, y & 3, z & 3, biome);
        undo.add(() -> biomes.set(x & 3, y & 3, z & 3, original));
    }

    private static void restore(List<Runnable> undo) {
        for (int i = undo.size() - 1; i >= 0; i--) {
            undo.get(i).run();
        }
    }
}

