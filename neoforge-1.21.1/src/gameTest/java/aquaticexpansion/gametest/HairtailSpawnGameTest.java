package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.fish.Hairtail;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.HairtailSpawns;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class HairtailSpawnGameTest {
    private static final MobCategory CATEGORY = MobCategory.WATER_AMBIENT;

    // The gameTest source set is excluded from release builds.
    @SubscribeEvent
    public static void registerQuery(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hairtailchunk").requires(source -> source.hasPermission(2))
                .executes(ctx -> {
                    var source = ctx.getSource();
                    var pos = BlockPos.containing(source.getPosition());
                    boolean special = HairtailSpawns.isRibbonfishChunk(source.getLevel().getSeed(), pos);
                    source.sendSuccess(() -> Component.literal("Ribbonfish chunk " + new ChunkPos(pos) + ": " + special), false);
                    return special ? 1 : 0;
                }));
    }

    @GameTest(template = "sea_platinum_test")
    public static void ribbonfishChunksAreStableAndIndependent(GameTestHelper test) {
        test.assertTrue(HairtailSpawns.isRibbonfishChunk(1, -1, 8)
                        && HairtailSpawns.isRibbonfishChunk(-8675309L, -1, -12)
                        && !HairtailSpawns.isRibbonfishChunk(20261129, -1, 8),
                "Fixed ribbonfish chunk locations changed");
        int[] edges = {-33, -32, -17, -16, -15, -1, 0, 1, 15, 16, 17, 31, 32, 128};
        for (long seed : new long[]{1, -8675309, 20261129}) {
            for (int x : edges) for (int z : edges) {
                boolean expected = HairtailSpawns.isRibbonfishChunk(seed, Math.floorDiv(x, 16), Math.floorDiv(z, 16));
                test.assertTrue(expected == HairtailSpawns.isRibbonfishChunk(seed, new BlockPos(x, -64, z))
                                && expected == HairtailSpawns.isRibbonfishChunk(seed, new BlockPos(x, 319, z)),
                        "Block-to-chunk conversion failed at " + x + "," + z);
            }
            int fish = 0, slime = 0, both = 0;
            for (int x = -160; x < 160; x++) for (int z = -160; z < 160; z++) {
                boolean special = HairtailSpawns.isRibbonfishChunk(seed, x, z);
                boolean vanilla = WorldgenRandom.seedSlimeChunk(x, z, seed, 987234911L).nextInt(10) == 0;
                if (special) fish++;
                if (vanilla) slime++;
                if (special && vanilla) both++;
            }
            LogUtils.getLogger().info("Ribbonfish seed={} sample=102400 fish={} slime={} both={}", seed, fish, slime, both);
            test.assertTrue(Math.abs(fish - 10240) < 500 && Math.abs(both - 1024) < 160,
                    "Unexpected distribution or correlation with slime chunks");
        }
        test.succeed();
    }

    // An east-facing edge in negative coordinates, found arithmetically without loading any chunks.
    private static BlockPos edge(ServerLevel level) {
        for (int z = -4; z > -24; z--) for (int x = -4; x > -24; x--) {
            if (HairtailSpawns.isRibbonfishChunk(level.getSeed(), x, z)
                    && !HairtailSpawns.isRibbonfishChunk(level.getSeed(), x + 1, z)) {
                return new ChunkPos(x, z).getBlockAt(15, 45, 8);
            }
        }
        throw new AssertionError("No test edge");
    }

    private static List<SpawnerData> candidates(ServerLevel level, BlockPos pos) {
        var base = level.getChunkSource().getGenerator().getMobsAt(level.getBiome(pos), level.structureManager(),
                CATEGORY, pos);
        var actual = EventHooks.getPotentialSpawns(level, CATEGORY, pos, base).unwrap();
        var fish = ModEntityTypes.HAIRTAIL.get();
        if (!actual.stream().filter(e -> e.type != fish).toList().equals(base.unwrap())) {
            throw new AssertionError("Other species changed or static biome pool contains hairtail");
        }
        return actual.stream().filter(e -> e.type == fish).toList();
    }

    private static boolean natural(ServerLevel level, BlockPos pos) {
        return SpawnPlacements.checkSpawnRules(ModEntityTypes.HAIRTAIL.get(), level, MobSpawnType.NATURAL,
                pos, level.random);
    }

    @GameTest(template = "sea_platinum_test", batch = "hairtail_pools")
    public static void hairtailPoolsUseActualPositionAndDepth(GameTestHelper test) {
        var level = test.getLevel();
        var edge = edge(level);
        var expected = Map.of(Biomes.DEEP_LUKEWARM_OCEAN, 12, Biomes.DEEP_OCEAN, 12, Biomes.DEEP_COLD_OCEAN, 5,
                Biomes.DEEP_FROZEN_OCEAN, 2, PelagicBiomes.PELAGIC_OCEAN, 10);
        var type = ModEntityTypes.HAIRTAIL.get();
        test.assertTrue(type.getCategory() == CATEGORY && type.create(level).getMaxSpawnClusterSize() == 6
                && SpawnPlacements.getPlacementType(type) == net.minecraft.world.entity.SpawnPlacementTypes.IN_WATER, "Wrong hairtail type");
        var before = new HashMap<BlockPos, BlockState>();
        try {
            for (var biome : List.of(Biomes.DEEP_LUKEWARM_OCEAN, Biomes.DEEP_OCEAN, Biomes.DEEP_COLD_OCEAN,
                    Biomes.DEEP_FROZEN_OCEAN, PelagicBiomes.PELAGIC_OCEAN, PelagicBiomes.MIDNIGHT_ZONE,
                    Biomes.WARM_OCEAN, Biomes.LUKEWARM_OCEAN, Biomes.OCEAN, Biomes.COLD_OCEAN,
                    Biomes.FROZEN_OCEAN, Biomes.MANGROVE_SWAMP, Biomes.RIVER)) {
                var pos = biome == PelagicBiomes.MIDNIGHT_ZONE ? edge.atY(-20) : edge;
                var undo = new ArrayList<Runnable>();
                try {
                    TestBiomes.setBiome(level, pos, biome, undo);
                    for (var cell : BlockPos.betweenClosed(pos.below(5), pos.east().above(5))) {
                        before.putIfAbsent(cell.immutable(), level.getBlockState(cell));
                        level.setBlock(cell, Math.abs(cell.getY() - pos.getY()) == 5
                                ? Blocks.STONE.defaultBlockState() : Blocks.WATER.defaultBlockState(), 2);
                    }
                    test.assertTrue(level.getBiome(pos).is(biome) && level.getBiome(pos.east()).is(biome),
                            "Bad test biome " + biome);
                    var entries = candidates(level, pos);
                    test.assertTrue(candidates(level, pos.east()).isEmpty() && !natural(level, pos.east()),
                            "Crossed out of the ribbonfish chunk in " + biome);
                    if (expected.containsKey(biome)) {
                        test.assertTrue(entries.size() == 1 && entries.get(0).getWeight().asInt() == expected.get(biome)
                                && entries.get(0).minCount == 3 && entries.get(0).maxCount == 6
                                && candidates(level, pos).contains(entries.get(0)) && natural(level, pos),
                                "Invalid natural entry in " + biome);
                        level.setBlock(pos.above(4), Blocks.STONE.defaultBlockState(), 2);
                        test.assertTrue(!natural(level, pos), "Eight water blocks are too shallow");
                    } else {
                        test.assertTrue(entries.isEmpty() && !natural(level, pos), "Unexpected hairtail in " + biome);
                    }
                } finally {
                    undo.forEach(Runnable::run);
                }
            }
        } finally {
            before.forEach((p, state) -> level.setBlock(p, state, 2));
        }
        test.succeed();
    }

    private static void setTankBiome(ServerLevel level, BlockPos edge, ResourceKey<Biome> key, List<Runnable> undo) {
        for (int x = -6; x <= 6; x += 6) for (int z = -6; z <= 6; z += 6) {
            TestBiomes.setBiome(level, edge.offset(x, 0, z), key, undo);
        }
    }

    private static int execute(Commands commands, net.minecraft.commands.CommandSourceStack source, String command) {
        int[] result = {-1};
        commands.performPrefixedCommand(source.withCallback((success, value) -> result[0] = success ? value : -1), command);
        return result[0];
    }

    private static void spawnPass(ServerLevel level, BlockPos edge, List<Mob> spawned) {
        NaturalSpawner.spawnCategoryForPosition(CATEGORY, level, level.getChunkAt(edge), edge.west(2),
                (candidate, pos, access) -> candidate == ModEntityTypes.HAIRTAIL.get(),
                (mob, access) -> { if (level.getEntity(mob.getUUID()) == mob) spawned.add(mob); });
    }

    @GameTest(template = "sea_platinum_test", batch = "hairtail_packs")
    public static void naturalHairtailPacksRespectTheBorder(GameTestHelper test) {
        var level = test.getLevel();
        BlockPos edge = edge(level);
        var undo = new ArrayList<Runnable>();
        var before = new HashMap<BlockPos, BlockState>();
        var observer = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "HairtailQA"));
        observer.moveTo(Vec3.atBottomCenterOf(edge.west(38)));
        var spawned = new ArrayList<Mob>();
        var sizes = new TreeMap<Integer, Integer>();
        var type = ModEntityTypes.HAIRTAIL.get();
        level.players().add(observer);
        try {
            setTankBiome(level, edge, Biomes.DEEP_OCEAN, undo);
            for (BlockPos p : BlockPos.betweenClosed(edge.offset(-7, -4, -7), edge.offset(7, 4, 7))) {
                before.put(p.immutable(), level.getBlockState(p));
                level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
            }
            var chunk = level.getChunkAt(edge);
            int onBorder = 0;
            for (int pass = 0; pass < 160; pass++) {
                spawnPass(level, edge, spawned);
                var groups = new HashMap<UUID, Integer>();
                var cells = new HashSet<BlockPos>();
                for (var mob : spawned) {
                    var pos = mob.blockPosition();
                    test.assertTrue(new ChunkPos(pos).equals(chunk.getPos()) && cells.add(pos) && natural(level, pos),
                            "Illegal pack member at " + pos);
                    if (pos.getX() == edge.getX()) onBorder++;
                    groups.merge(mob.saveWithoutId(new CompoundTag()).getUUID("School"), 1, Integer::sum);
                }
                groups.values().forEach(count -> sizes.merge(count, 1, Integer::sum));
                spawned.forEach(Mob::discard);
                spawned.clear();
            }
            LogUtils.getLogger().info("Ribbonfish controlled origins=160 edge={} membersOnEdge={} schools={}",
                    edge, onBorder, sizes);
            test.assertTrue(onBorder > 0 && sizes.containsKey(6) && sizes.lastKey() == 6, "Missing six-fish pack or edge");
            // Confirm the other four pools also survive Forge's final membership and insertion checks.
            for (var key : List.of(Biomes.DEEP_LUKEWARM_OCEAN, Biomes.DEEP_COLD_OCEAN,
                    Biomes.DEEP_FROZEN_OCEAN, PelagicBiomes.PELAGIC_OCEAN)) {
                setTankBiome(level, edge, key, undo);
                int tries = 0;
                while (spawned.isEmpty() && tries++ < 256) {
                    spawnPass(level, edge, spawned);
                }
                test.assertTrue(!spawned.isEmpty() && spawned.stream().allMatch(mob ->
                        new ChunkPos(mob.blockPosition()).equals(chunk.getPos()) && level.getBiome(mob.blockPosition()).is(key)),
                        "No valid natural school for " + key);
                LogUtils.getLogger().info("Ribbonfish {} first successful pass={} members={}", key.location(), tries, spawned.size());
                spawned.forEach(Mob::discard);
                spawned.clear();
            }
            var outside = edge.east(3);
            test.assertTrue(!natural(level, outside), "Expected ordinary chunk");
            var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
            var commands = level.getServer().getCommands();
            test.assertTrue(execute(commands, source.withPosition(Vec3.atBottomCenterOf(edge)), "hairtailchunk") == 1
                            && execute(commands, source.withPosition(Vec3.atBottomCenterOf(outside)), "hairtailchunk") == 0,
                    "Wrong development query at the chunk border");
            var egg = ModItems.HAIRTAIL_SPAWN_EGG.get().getDefaultInstance();
            var swimmer = type.spawn(level, egg, null, edge.west(), MobSpawnType.SPAWN_EGG, false, false);
            test.assertTrue(swimmer != null, "Could not spawn swimmer for border test");
            spawned.add(swimmer);
            // Keep random cruising from replacing the requested path during the crossing.
            swimmer.goalSelector.removeAllGoals(goal -> goal.getFlags().contains(net.minecraft.world.entity.ai.goal.Goal.Flag.MOVE));
            swimmer.setYRot(-90);
            swimmer.baseTick();
            test.assertTrue(swimmer.getNavigation().moveTo(outside.getX() + 1.5, outside.getY(), outside.getZ() + 0.5, 1),
                    "No cross-border water path");
            for (int i = 0; i < 48; i++) swimmer.tick();
            test.assertTrue(swimmer.isAlive() && swimmer.getHealth() == swimmer.getMaxHealth()
                    && swimmer.getX() > edge.getX() + 1, "Swimmer rejected the ordinary chunk, delta X="
                    + (swimmer.getX() - edge.getX()) + ", health=" + swimmer.getHealth());
            swimmer.discard();
            spawned.clear();
            var fish = type.spawn(level, egg, null, outside, MobSpawnType.SPAWN_EGG, false, false);
            test.assertTrue(fish != null && level.getEntity(fish.getUUID()) == fish, "Egg denied outside");
            spawned.add(fish);
            int result = execute(commands, source.withPosition(Vec3.atBottomCenterOf(outside.east())),
                    "summon aquatic_expansion:hairtail");
            spawned.addAll(level.getEntitiesOfClass(Hairtail.class, new AABB(outside.east())));
            test.assertTrue(result == 1 && spawned.size() == 2, "Command denied outside");
            ModItems.HAIRTAIL_BUCKET.get().checkExtraContent(null, level, ModItems.HAIRTAIL_BUCKET.get().getDefaultInstance(),
                    outside.west());
            var bucketFish = level.getEntitiesOfClass(Hairtail.class, new AABB(outside.west()));
            spawned.addAll(bucketFish);
            test.assertTrue(bucketFish.size() == 1 && bucketFish.get(0).fromBucket(), "Bucket denied outside");
        } finally {
            spawned.forEach(Mob::discard);
            level.players().remove(observer);
            before.forEach((p, state) -> level.setBlock(p, state, 2));
            for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
        }
        test.succeed();
    }
}
