package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ChimaeraGameTest {
    private static final String TANK = "predator_waterway";
    private static final Map<ResourceKey<Biome>, Integer> HABITATS = Map.of(
            PelagicBiomes.MIDNIGHT_ZONE, 3, PelagicBiomes.PELAGIC_OCEAN, 1, Biomes.DEEP_OCEAN, 1,
            Biomes.DEEP_LUKEWARM_OCEAN, 1, Biomes.DEEP_COLD_OCEAN, 1, Biomes.DEEP_FROZEN_OCEAN, 1);

    @GameTest(template = TANK, batch = "chimaera_registry")
    public static void passiveProfileAndWeightedHabitats(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.CHIMAERA.get();
        var fish = type.create(level);
        var attacker = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var cod = EntityType.COD.create(level);
        test.assertTrue(fish != null && cod != null && fish.getMaxHealth() == 16
                        && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.35
                        && fish.getExperienceReward(level, attacker) == 0 && type.getCategory() == MobCategory.WATER_AMBIENT
                        && !Bucketable.class.isInstance(fish)
                        && !fish.canAttack(attacker) && !fish.canAttack(cod) && !fish.doHurtTarget(attacker),
                "Invalid chimaera attributes or passive behavior");

        var damage = level.damageSources().playerAttack(attacker);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, damage)
                .create(LootContextParamSets.ENTITY);
        test.assertTrue(level.getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable()).getRandomItems(params).isEmpty(),
                "Chimaera should have an empty death loot table");
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : registry.holders().toList()) {
            var pool = biome.value().getMobSettings().getMobs(type.getCategory());
            var matches = pool.unwrap().stream().filter(entry -> entry.type == type).toList();
            int weight = HABITATS.getOrDefault(biome.key(), 0);
            test.assertTrue(weight == 0 ? matches.isEmpty() : matches.size() == 1
                            && matches.get(0).getWeight().asInt() == weight
                            && matches.get(0).minCount == 1 && matches.get(0).maxCount == 2,
                    "Invalid chimaera spawn entry in " + biome.key().location());
            if (weight == 0) {
                continue;
            }
            int totalWeight = pool.unwrap().stream().mapToInt(entry -> entry.getWeight().asInt()).sum();
            RandomSource random = RandomSource.create(2300L);
            int draws = 10_000;
            int chimaera = 0;
            for (int i = 0; i < draws; i++) {
                if (pool.getRandom(random).orElseThrow().type == type) {
                    chimaera++;
                }
            }
            double expected = (double) weight / totalWeight;
            double actual = (double) chimaera / draws;
            double tolerance = 5.0 * Math.sqrt(expected * (1.0 - expected) / draws);
            LogUtils.getLogger().info("Chimaera pool {}: weight {}/{}, draws {}/{}",
                    biome.key().location(), weight, totalWeight, chimaera, draws);
            test.assertTrue(Math.abs(actual - expected) <= tolerance,
                    "Chimaera draws disagree with the active spawn weights in " + biome.key().location());
        }
        test.succeed();
    }

    @GameTest(template = TANK, batch = "chimaera_habitat")
    public static void placementAndNaturalSpawner(GameTestHelper test) {
        sampleHabitat(test, PelagicBiomes.MIDNIGHT_ZONE, -24, 128);
        sampleHabitat(test, Biomes.DEEP_OCEAN, 35, 160);
        test.succeed();
    }

    private static void sampleHabitat(GameTestHelper test, ResourceKey<Biome> habitat, int y, int offset) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(offset, 0, 0));
        BlockPos center = chunk.getPos().getMiddleBlockPosition(y);
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        var sampler = level.getChunkSource().randomState().sampler();
        var oldBiome = level.getBiome(center);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ChimaeraHabitat"));
        player.moveTo(center.getX() + 42.5, center.getY(), center.getZ() + 0.5, 0, 0);
        level.addNewPlayer(player);
        var spawned = new ArrayList<Chimaera>();
        var previousBlocks = new HashMap<BlockPos, BlockState>();
        var type = ModEntityTypes.CHIMAERA.get();
        try {
            chunk.fillBiomesFromNoise((x, dy, z, climate) -> registry.getHolderOrThrow(habitat), sampler);
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-7, -2, -7), center.offset(7, 3, 7))) {
                previousBlocks.put(pos.immutable(), level.getBlockState(pos));
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            }
            RandomSource random = RandomSource.create(1);
            test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, random),
                    "Valid deep water was rejected in " + habitat.location());
            level.setBlock(center, Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, random),
                    "Chimaera may not spawn in solid stone");
            level.setBlock(center, Blocks.WATER.defaultBlockState(), 2);
            if (habitat.equals(Biomes.DEEP_OCEAN)) {
                BlockPos ceiling = center.atY(52);
                previousBlocks.put(ceiling.below(2), level.getBlockState(ceiling.below(2)));
                level.setBlock(ceiling.below(2), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = -1; dy <= 2; dy++) {
                    BlockPos pos = ceiling.above(dy);
                    previousBlocks.put(pos, level.getBlockState(pos));
                    level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                }
                test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, ceiling, random)
                                && !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, ceiling.above(), random),
                        "Chimaera must pass at Y=52 near the seabed and fail at Y=53");
                for (var excluded : List.of(Biomes.OCEAN, Biomes.RIVER)) {
                    chunk.fillBiomesFromNoise((x, dy, z, climate) -> registry.getHolderOrThrow(excluded), sampler);
                    test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, random),
                            "Chimaera entered an excluded habitat " + excluded.location());
                }
                chunk.fillBiomesFromNoise((x, dy, z, climate) -> registry.getHolderOrThrow(habitat), sampler);
            }
            int[] candidates = {0, 0};
            int attempts = 0;
            int inserted = 0;
            while (attempts < 512) {
                attempts++;
                NaturalSpawner.spawnCategoryForPosition(MobCategory.WATER_AMBIENT, level, chunk, center,
                        (candidate, pos, spawnChunk) -> {
                            candidates[0]++;
                            if (candidate != type) {
                                return false;
                            }
                            candidates[1]++;
                            return true;
                        },
                        (mob, spawnChunk) -> {
                            if (mob instanceof Chimaera fish && fish.isAddedToLevel()) {
                                spawned.add(fish);
                            }
                        });
                test.assertTrue(spawned.stream().allMatch(fish -> fish.getBlockY() == y
                                && level.getBiome(fish.blockPosition()).is(habitat)),
                        "A chimaera was inserted outside the sampled habitat");
                inserted += spawned.size();
                spawned.forEach(Chimaera::discard);
                spawned.clear();
            }
            LogUtils.getLogger().info("Chimaera natural spawn {} Y={}: attempts={}, candidates={}, chimaera={}, inserted={}",
                    habitat.location(), y, attempts, candidates[0], candidates[1], inserted);
            test.assertTrue(inserted > 0, "NaturalSpawner inserted no chimaera in " + habitat.location());
        } finally {
            spawned.forEach(Chimaera::discard);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            previousBlocks.forEach((pos, state) -> level.setBlock(pos, state, 2));
            chunk.fillBiomesFromNoise((x, dy, z, climate) -> oldBiome, sampler);
        }
    }

    @GameTest(template = TANK, batch = "chimaera_flee", timeoutTicks = 150)
    public static void playerDamageStartsFlightAndNeverTargetsTheAttacker(GameTestHelper test) {
        var level = test.getLevel();
        for (BlockPos pos : BlockPos.betweenClosed(test.absolutePos(new BlockPos(4, 2, 1)),
                test.absolutePos(new BlockPos(24, 6, 7)))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        var fish = ModEntityTypes.CHIMAERA.get().create(level);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var position = test.absolutePos(new BlockPos(10, 4, 4));
        fish.setPos(Vec3.atBottomCenterOf(position));
        player.setPos(Vec3.atBottomCenterOf(position.west(2)));
        level.addFreshEntity(fish);
        test.runAtTickTime(5, () -> test.assertTrue(
                fish.hurt(level.damageSources().playerAttack(player), 1), "Player hit did not register"));
        test.runAtTickTime(20, () -> test.assertTrue(fish.isFleeing() && fish.getTarget() == null
                        && fish.getNavigation().getPath() != null && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.35,
                "Expected evasive navigation without retaliation or an attribute change"));
        test.runAtTickTime(120, () -> {
            test.assertTrue(!fish.isFleeing() && fish.getTarget() == null, "Flight should expire without retaliation");
            fish.discard();
            test.succeed();
        });
    }
}
