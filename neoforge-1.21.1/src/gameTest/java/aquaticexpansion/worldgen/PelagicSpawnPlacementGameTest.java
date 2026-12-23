package aquaticexpansion.worldgen;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.gametest.TestBiomes;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PelagicSpawnPlacementGameTest {
    @GameTest(template = "sea_platinum_test", batch = "pelagic_spawn_placement")
    public static void surfaceFishCanSpawnBelowY50OnlyInPelagicWater(GameTestHelper test) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO));
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var upper = biomes.getHolderOrThrow(PelagicBiomes.PELAGIC_OCEAN);
        var lower = biomes.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
        var ordinaryOcean = biomes.getHolderOrThrow(Biomes.DEEP_OCEAN);
        var sampler = level.getChunkSource().randomState().sampler();
        var types = List.of(EntityType.COD, EntityType.DOLPHIN, ModEntityTypes.MACKEREL.get(),
                ModEntityTypes.SKIPJACK_TUNA.get(), ModEntityTypes.SAILFISH.get(), ModEntityTypes.TUNA.get());
        Map<BlockPos, Holder<Biome>> originalBiomes = new HashMap<>();
        int minX = QuartPos.fromSection(chunk.getPos().x);
        int minZ = QuartPos.fromSection(chunk.getPos().z);
        int minY = QuartPos.fromBlock(level.getMinBuildHeight());
        int maxY = QuartPos.fromBlock(level.getMaxBuildHeight());
        for (int x = minX; x < minX + 4; x++) {
            for (int z = minZ; z < minZ + 4; z++) {
                for (int y = minY; y < maxY; y++) {
                    originalBiomes.put(new BlockPos(x, y, z), chunk.getNoiseBiome(x, y, z));
                }
            }
        }
        Map<BlockPos, BlockState> originalBlocks = new HashMap<>();
        BlockPos center = chunk.getPos().getMiddleBlockPosition(0);
        try {
            chunk.fillBiomesFromNoise((x, y, z, climate) -> y >= 0 ? upper : lower, sampler);
            for (int y : new int[]{-35, -15, 16, 17, 33, 45, 54}) {
                for (BlockPos cursor : BlockPos.betweenClosed(center.offset(-1, y - 4, -1), center.offset(1, y + 4, 1))) {
                    BlockPos pos = cursor.immutable();
                    originalBlocks.putIfAbsent(pos, level.getBlockState(pos));
                    level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                }
            }
            for (EntityType<?> type : types) {
                test.assertTrue(SpawnPlacements.getPlacementType(type) == SpawnPlacementTypes.IN_WATER,
                        "Changed placement type for " + type);
                for (int y : new int[]{17, 33, 45, 54}) {
                    test.assertTrue(allows(type, level, MobSpawnType.NATURAL, center.atY(y)),
                            "Pelagic placement rejected " + type + " at Y=" + y);
                }
                test.assertTrue(!allows(type, level, MobSpawnType.NATURAL, center.atY(16))
                                && !allows(type, level, MobSpawnType.NATURAL, center.atY(-15))
                                && !allows(type, level, MobSpawnType.CHUNK_GENERATION, center.atY(45)),
                        "Pelagic predicate leaked across its height, layer or spawn reason for " + type);
            }
            var flashlight = ModEntityTypes.FLASHLIGHT_FISH.get();
            test.assertTrue(allows(flashlight, level, MobSpawnType.NATURAL, center.atY(-35))
                            && allows(flashlight, level, MobSpawnType.NATURAL, center.atY(-15)),
                    "Midnight water rejected the flashlight fish at a valid depth");
            level.setBlock(center.atY(-36), Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(!allows(flashlight, level, MobSpawnType.NATURAL, center.atY(-35)),
                    "Midnight placement accepted a flashlight fish directly on the seabed");
            BlockPos ceiling = center.atY(46);
            level.setBlock(ceiling, Blocks.STONE.defaultBlockState(), 2);
            for (EntityType<?> type : types) {
                test.assertTrue(!allows(type, level, MobSpawnType.NATURAL, center.atY(45)),
                        "Pelagic placement accepted obstructed water for " + type);
            }
            level.setBlock(ceiling, Blocks.WATER.defaultBlockState(), 2);
            BlockPos edge = center.atY(45).east();
            level.setBlock(edge, Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(!allows(ModEntityTypes.TUNA.get(), level, MobSpawnType.NATURAL, center.atY(45)),
                    "Tuna spawned with its body in a wall");
            level.setBlock(edge, Blocks.WATER.defaultBlockState(), 2);
            chunk.fillBiomesFromNoise((x, y, z, climate) -> ordinaryOcean, sampler);
            for (EntityType<?> type : types) {
                test.assertTrue(!allows(type, level, MobSpawnType.NATURAL, center.atY(45))
                                && allows(type, level, MobSpawnType.NATURAL, center.atY(54)),
                        "Ordinary ocean surface placement changed for " + type);
            }
        } finally {
            originalBlocks.forEach((pos, state) -> level.setBlock(pos, state, 2));
            chunk.fillBiomesFromNoise((x, y, z, climate) -> originalBiomes.get(new BlockPos(x, y, z)), sampler);
        }
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "compact_natural_schools")
    public static void naturalSchoolMembersSpawnInDistinctCellsNearTheirPack(GameTestHelper test) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO));
        var center = chunk.getPos().getMiddleBlockPosition(45);
        test.assertTrue(level.isPositionEntityTicking(center), "School sampling needs a ticking chunk at " + center);
        var undo = new ArrayList<Runnable>();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SchoolSpawnTest"));
        var types = List.of(ModEntityTypes.MACKEREL.get(), ModEntityTypes.SKIPJACK_TUNA.get(),
                ModEntityTypes.FLASHLIGHT_FISH.get());
        var originalBlocks = new HashMap<BlockPos, BlockState>();
        var spawned = new ArrayList<Mob>();
        player.moveTo(center.getX() + 39.5, center.getY(), center.getZ() + 0.5, 0, 0);
        level.addNewPlayer(player);
        try {
            TestBiomes.setRegion(level, center.offset(-7, -1, -7), center.offset(7, 1, 7), PelagicBiomes.PELAGIC_OCEAN, undo);
            var deep = center.atY(-20);
            TestBiomes.setRegion(level, deep.offset(-7, -1, -7), deep.offset(7, 1, 7), PelagicBiomes.MIDNIGHT_ZONE, undo);
            for (var type : types) {
                var origin = center.atY(type == ModEntityTypes.FLASHLIGHT_FISH.get() ? -20 : 45);
                player.moveTo(origin.getX() + 39.5, origin.getY(), origin.getZ() + 0.5, 0, 0);
                for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-7, -1, -7), origin.offset(7, 1, 7))) {
                    originalBlocks.putIfAbsent(pos.immutable(), level.getBlockState(pos));
                    level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                }
                boolean foundSchool = false;
                for (int attempt = 0; attempt < 60 && !foundSchool; attempt++) {
                    NaturalSpawner.spawnCategoryForPosition(MobCategory.WATER_AMBIENT, level, chunk, origin,
                            (candidate, position, spawnChunk) -> candidate == type,
                            (mob, spawnChunk) -> {
                                if (mob.isAddedToLevel()) {
                                    spawned.add(mob);
                                }
                            });
                    var cells = new HashSet<BlockPos>();
                    var schools = new HashMap<UUID, List<BlockPos>>();
                    for (Mob fish : spawned) {
                        BlockPos cell = fish.blockPosition();
                        test.assertTrue(cells.add(cell), "Duplicate spawn cell for " + type + " at " + cell + ", attempt=" + attempt);
                        test.assertTrue(cell.getY() == origin.getY(), "Changed pack depth for " + type + " at " + cell + ", origin=" + origin);
                        var nbt = fish.saveWithoutId(new CompoundTag());
                        schools.computeIfAbsent(nbt.getUUID("School"), id -> new ArrayList<>()).add(cell);
                    }
                    for (var school : schools.values()) {
                        for (BlockPos cell : school) {
                            test.assertTrue(school.stream().allMatch(other -> Math.abs(other.getX() - cell.getX()) <= 4
                                            && Math.abs(other.getZ() - cell.getZ()) <= 4),
                                    "Natural pack spread outside its 5-by-5 area for " + type);
                        }
                        foundSchool |= school.size() >= 6;
                    }
                    spawned.forEach(Mob::discard);
                    spawned.clear();
                }
                test.assertTrue(foundSchool, "No full-size natural school sampled for " + type);
            }
        } finally {
            spawned.forEach(Mob::discard);
            originalBlocks.forEach((pos, state) -> level.setBlock(pos, state, 2));
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
        }
        test.succeed();
    }

    private static boolean allows(EntityType<?> type, ServerLevel level, MobSpawnType reason, BlockPos pos) {
        return SpawnPlacements.checkSpawnRules(type, level, reason, pos, level.getRandom());
    }
}
