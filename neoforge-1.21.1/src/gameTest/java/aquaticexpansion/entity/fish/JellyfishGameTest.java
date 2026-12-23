package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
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
public final class JellyfishGameTest {
    private static final String TANK = "predator_waterway";
    private static final ResourceKey<Biome> MIDNIGHT = PelagicBiomes.MIDNIGHT_ZONE;

    @GameTest(template = TANK, batch = "jellyfish_registry", timeoutTicks = 300)
    public static void habitatsAttributesAndEmptyLoot(GameTestHelper test) {
        verify(test, ModEntityTypes.SPOTTED_JELLYFISH.get(), 6, 2, 5, Map.of(
                Biomes.OCEAN, 2, Biomes.DEEP_OCEAN, 2, Biomes.WARM_OCEAN, 5,
                Biomes.LUKEWARM_OCEAN, 5, Biomes.DEEP_LUKEWARM_OCEAN, 5));
        verify(test, ModEntityTypes.IMMORTAL_JELLYFISH.get(), 4, 2, 5, Map.of(MIDNIGHT, 5));
        verify(test, ModEntityTypes.LIONS_MANE_JELLYFISH.get(), 16, 1, 2, Map.of(
                Biomes.OCEAN, 1, Biomes.DEEP_OCEAN, 1, Biomes.COLD_OCEAN, 2, Biomes.DEEP_COLD_OCEAN, 2,
                Biomes.FROZEN_OCEAN, 2, Biomes.DEEP_FROZEN_OCEAN, 2));
        verify(test, ModEntityTypes.GIANT_PHANTOM_JELLYFISH.get(), 30, 1, 1, Map.of(MIDNIGHT, 1));
        test.succeed();
    }

    private static void verify(GameTestHelper test, EntityType<Jellyfish> type, int hp, int min, int max,
                               Map<ResourceKey<Biome>, Integer> expected) {
        var level = test.getLevel();
        var fish = type.create(level);
        var attacker = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        test.assertTrue(fish.getMaxHealth() == hp && fish.getMaxSpawnClusterSize() == max
                && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.1
                && type.getCategory() == MobCategory.WATER_CREATURE, "Wrong attributes for " + type);
        attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FISH_FOOD.get()));
        test.assertTrue(!fish.interact(attacker, InteractionHand.MAIN_HAND).consumesAction(), "Accepted fish food");
        if (hp >= 16) {
            attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            test.assertTrue(!fish.interact(attacker, InteractionHand.MAIN_HAND).consumesAction()
                    && fish.isAlive() && attacker.getMainHandItem().is(Items.WATER_BUCKET), "Bucketed a large jelly");
        }
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(attacker))
                .create(LootContextParamSets.ENTITY);
        var loot = level.getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable());
        test.assertTrue(loot.getRandomItems(params).isEmpty(), "Unexpected loot " + type);
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : registry.holders().toList()) {
            var matches = biome.value().getMobSettings().getMobs(type.getCategory()).unwrap().stream()
                    .filter(entry -> entry.type == type).toList();
            int weight = expected.getOrDefault(biome.key(), 0);
            test.assertTrue(weight == 0 ? matches.isEmpty() : matches.size() == 1
                            && matches.get(0).getWeight().asInt() == weight
                            && matches.get(0).minCount == min && matches.get(0).maxCount == max,
                    "Invalid " + type + " spawn entry in " + biome.key().location());
        }
        for (var habitat : expected.keySet()) {
            sampleHabitat(test, type, habitat, habitat.equals(MIDNIGHT) ? -22 : 45);
        }
    }

    @GameTest(template = TANK, batch = "jellyfish_passive")
    public static void passiveAfterHit(GameTestHelper test) {
        for (var cell : BlockPos.betweenClosed(new BlockPos(2, 1, 1), new BlockPos(22, 7, 8))) {
            test.setBlock(cell, Blocks.WATER);
        }
        var level = test.getLevel();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "JellyfishDiver"));
        var group = new ArrayList<Jellyfish>();
        for (var type : java.util.List.of(ModEntityTypes.SPOTTED_JELLYFISH, ModEntityTypes.IMMORTAL_JELLYFISH,
                ModEntityTypes.LIONS_MANE_JELLYFISH, ModEntityTypes.GIANT_PHANTOM_JELLYFISH)) {
            var jelly = test.spawn(type.get(), 4 + group.size() * 5, 5, 4);
            group.add(jelly);
            test.assertTrue(jelly.hurt(level.damageSources().playerAttack(player), 1), "Player attack rejected");
        }
        test.runAtTickTime(35, () -> {
            for (var jelly : group) {
                test.assertTrue(jelly.getTarget() == null && jelly.getDeltaMovement().length() < 0.1
                                && jelly.isInWater(), "Unexpected response " + jelly.species());
                jelly.discard();
            }
            test.succeed();
        });
    }

    @GameTest(template = TANK, batch = "jellyfish_lion")
    public static void lionStrands(GameTestHelper test) {
        contact(test, ModEntityTypes.LIONS_MANE_JELLYFISH.get(), 0.72, 0, 2);
    }

    @GameTest(template = TANK, batch = "jellyfish_phantom")
    public static void phantomRibbons(GameTestHelper test) {
        contact(test, ModEntityTypes.GIANT_PHANTOM_JELLYFISH.get(), 1.10, -0.36, 3);
    }

    private static void contact(GameTestHelper test, EntityType<Jellyfish> type, double dx, double dz, int damage) {
        for (var cell : BlockPos.betweenClosed(new BlockPos(2, 1, 1), new BlockPos(10, 7, 8))) {
            test.setBlock(cell, Blocks.WATER);
        }
        var jelly = test.spawn(type, 6, 5, 4);
        jelly.setNoAi(true);
        jelly.setNoGravity(true);
        jelly.setYRot(0);
        var victim = test.spawn(EntityType.PIG, 6, 3, 4);
        victim.setNoAi(true);
        victim.setNoGravity(true);
        victim.setPos(jelly.position().add(dx, -2, dz));
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(29);
        victim.setHealth(29);
        var small = test.spawn(ModEntityTypes.SPOTTED_JELLYFISH.get(), 6, 2, 4);
        small.setNoAi(true);
        small.setNoGravity(true);
        small.setPos(jelly.position().add(dx, -3, dz));
        var gap = test.spawn(EntityType.TROPICAL_FISH, 6, 3, 4);
        gap.setNoAi(true);
        gap.setNoGravity(true);
        float health = gap.getHealth();
        test.runAtTickTime(5, () -> test.assertTrue(victim.getHealth() == 29 - damage, "First sting " + victim.getHealth()));
        test.runAtTickTime(19, () -> test.assertTrue(victim.getHealth() == 29 - damage, "Contact bypassed cooldown"));
        test.runAtTickTime(25, () -> {
            test.assertTrue(victim.getHealth() == 29 - 2 * damage, "Missing second sting");
            victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
            victim.setHealth(5);
        });
        test.runAtTickTime(50, () -> {
            test.assertTrue(victim.getHealth() == 5, "30 HP threshold failed");
            victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
        });
        test.runAtTickTime(75, () -> {
            test.assertTrue(victim.getHealth() == 5 && gap.getHealth() == health && small.getHealth() == 6
                    && jelly.getTarget() == null, "High health, central gap, immunity or targeting failed");
            victim.discard();
            small.discard();
            gap.discard();
            jelly.discard();
            test.succeed();
        });
    }

    private static void sampleHabitat(GameTestHelper test, EntityType<Jellyfish> type, ResourceKey<Biome> habitat, int y) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(160, 0, 0));
        BlockPos center = chunk.getPos().getMiddleBlockPosition(y);
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        var sampler = level.getChunkSource().randomState().sampler();
        var originalBiomes = new HashMap<BlockPos, net.minecraft.core.Holder<Biome>>();
        int minX = chunk.getPos().x * 4;
        int minZ = chunk.getPos().z * 4;
        for (int x = minX; x < minX + 4; x++) for (int z = minZ; z < minZ + 4; z++) {
            for (int yq = level.getMinBuildHeight() >> 2; yq < level.getMaxBuildHeight() >> 2; yq++) {
                originalBiomes.put(new BlockPos(x, yq, z), chunk.getNoiseBiome(x, yq, z));
            }
        }
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "JellyfishHabitat"));
        player.moveTo(center.getX() + 42.5, center.getY(), center.getZ() + 0.5, 0, 0);
        level.addNewPlayer(player);
        var spawned = new ArrayList<Jellyfish>();
        var previousBlocks = new HashMap<BlockPos, BlockState>();
        try {
            chunk.fillBiomesFromNoise((x, dy, z, climate) -> registry.getHolderOrThrow(habitat), sampler);
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-7, -9, -7), center.offset(7, 3, 7))) {
                previousBlocks.put(pos.immutable(), level.getBlockState(pos));
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            }
            RandomSource random = RandomSource.create(1);
            if (type == ModEntityTypes.GIANT_PHANTOM_JELLYFISH.get()) {
                RandomSource expected = RandomSource.create(1);
                int rejected = 0;
                for (int i = 0; i < 1000; i++) {
                    boolean accepted = SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, random);
                    test.assertTrue(accepted == (expected.nextInt(10) >= 6), "Phantom spawn gate changed or rolled twice");
                    if (!accepted) rejected++;
                }
                LogUtils.getLogger().info("Phantom natural gate in valid water: rejected={}/1000", rejected);
                for (var reason : new MobSpawnType[]{MobSpawnType.SPAWN_EGG, MobSpawnType.COMMAND}) {
                    test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, reason, center, random),
                            "Phantom spawn gate affected " + reason);
                }
                test.assertTrue(random.nextInt() == expected.nextInt(), "Non-natural spawns rolled the gate");
                random = RandomSource.create(2); // First roll passes, so stone must fail the space check.
            } else {
                test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, random),
                        "Valid deep water was rejected in " + habitat.location());
            }
            level.setBlock(center, Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, center, random),
                    "Jellyfish may not spawn in solid stone");
            level.setBlock(center, Blocks.WATER.defaultBlockState(), 2);
            int[] candidates = {0, 0};
            int attempts = 0;
            int inserted = 0;
            while (attempts < 80) {
                attempts++;
                NaturalSpawner.spawnCategoryForPosition(MobCategory.WATER_CREATURE, level, chunk, center,
                        (candidate, pos, spawnChunk) -> {
                            candidates[0]++;
                            // Group positions can cross into a second, also-eligible ocean.
                            if (candidate != type || !level.getBiome(pos).is(habitat)) {
                                return false;
                            }
                            candidates[1]++;
                            return true;
                        },
                        (mob, spawnChunk) -> {
                            if (mob instanceof Jellyfish fish && fish.isAddedToLevel()) {
                                spawned.add(fish);
                            }
                        });
                test.assertTrue(spawned.stream().allMatch(fish -> fish.getBlockY() == y
                                && level.getBiome(fish.blockPosition()).is(habitat)),
                        "A jellyfish was inserted outside the sampled habitat");
                inserted += spawned.size();
                spawned.forEach(Jellyfish::discard);
                spawned.clear();
            }
            LogUtils.getLogger().info("{} natural spawn {} Y={}: attempts={}, candidates={}, jellyfish={}, inserted={}",
                    type, habitat.location(), y, attempts, candidates[0], candidates[1], inserted);
            test.assertTrue(inserted > 0, "NaturalSpawner inserted no jellyfish in " + habitat.location());
        } finally {
            spawned.forEach(Jellyfish::discard);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            previousBlocks.forEach((pos, state) -> level.setBlock(pos, state, 2));
            chunk.fillBiomesFromNoise((x, dy, z, climate) -> originalBiomes.get(new BlockPos(x, dy, z)), sampler);
        }
    }
}
