package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import net.minecraft.world.entity.Mob;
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
public final class LeopardSharkGameTest {
    private static final String TANK = "predator_waterway";
    private static final Map<ResourceKey<Biome>, Integer> HABITATS = Map.of(
            Biomes.OCEAN, 3, Biomes.LUKEWARM_OCEAN, 3, Biomes.WARM_OCEAN, 1);

    @GameTest(template = TANK, batch = "leopardShark_registry")
    public static void profileLootAndExclusiveHabitats(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.LEOPARD_SHARK.get();
        var fish = type.create(level);
        var attacker = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        test.assertTrue(fish.getMaxHealth() == 20 && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.5
                        && fish.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) == 4
                        && type.getCategory() == MobCategory.WATER_CREATURE, "Incorrect shark profile");
        var entities = level.registryAccess().registryOrThrow(Registries.ENTITY_TYPE);
        var tag = net.minecraft.tags.TagKey.create(Registries.ENTITY_TYPE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "leopard_shark_prey"));
        var actualPrey = entities.getTag(tag).orElseThrow().stream().map(holder -> holder.value())
                .collect(java.util.stream.Collectors.toSet());
        var expectedPrey = java.util.Set.of(ModEntityTypes.MACKEREL.get(), EntityType.TROPICAL_FISH,
                ModEntityTypes.SWIMMING_CRAB.get(), ModEntityTypes.BROWN_CRAB.get(), ModEntityTypes.SEA_URCHIN.get());
        test.assertTrue(!fish.isAllowedPrey(attacker) && actualPrey.equals(expectedPrey)
                        && !ModEntityTypes.KING_CRAB.get().is(tag), "Unexpected leopard shark prey: " + actualPrey);
        var damage = level.damageSources().playerAttack(attacker);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, damage)
                .create(LootContextParamSets.ENTITY);
        var loot = level.getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable());
        for (int i = 0; i < 32; i++) {
            var drops = loot.getRandomItems(params);
            test.assertTrue(drops.size() == 2 && drops.stream().anyMatch(stack -> stack.is(ModItems.RAW_SHARK_STEAK.get())
                    && stack.getCount() >= 2 && stack.getCount() <= 3)
                    && drops.stream().anyMatch(stack -> stack.is(ModItems.SHARK_TOOTH.get())
                    && stack.getCount() >= 1 && stack.getCount() <= 2), "Unexpected shark drops " + drops);
        }
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : registry.holders().toList()) {
            var pool = biome.value().getMobSettings().getMobs(type.getCategory());
            var matches = pool.unwrap().stream().filter(entry -> entry.type == type).toList();
            int weight = HABITATS.getOrDefault(biome.key(), 0);
            test.assertTrue(weight == 0 ? matches.isEmpty() : matches.size() == 1
                            && matches.get(0).getWeight().asInt() == weight
                            && matches.get(0).minCount == 1 && matches.get(0).maxCount == 3,
                    "Invalid leopardShark spawn entry in " + biome.key().location());
        }
        test.succeed();
    }

    @GameTest(template = TANK, batch = "leopardShark_habitat")
    public static void placementAndNaturalSpawner(GameTestHelper test) {
        sampleHabitat(test, Biomes.OCEAN, 45, 160);
        sampleHabitat(test, Biomes.LUKEWARM_OCEAN, 45, 192);
        sampleHabitat(test, Biomes.WARM_OCEAN, 45, 224);
        test.succeed();
    }

    private static void sampleHabitat(GameTestHelper test, ResourceKey<Biome> habitat, int y, int offset) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(offset, 0, 0));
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
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "LeopardSharkHabitat"));
        player.moveTo(center.getX() + 42.5, center.getY(), center.getZ() + 0.5, 0, 0);
        level.addNewPlayer(player);
        var spawned = new ArrayList<LeopardShark>();
        var previousBlocks = new HashMap<BlockPos, BlockState>();
        var type = ModEntityTypes.LEOPARD_SHARK.get();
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
                    "LeopardShark may not spawn in solid stone");
            level.setBlock(center, Blocks.WATER.defaultBlockState(), 2);
            int[] candidates = {0, 0};
            int attempts = 0;
            int inserted = 0;
            while (attempts < 160) {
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
                            if (mob instanceof LeopardShark fish && fish.isAddedToLevel()) {
                                spawned.add(fish);
                            }
                        });
                test.assertTrue(spawned.stream().allMatch(fish -> fish.getBlockY() == y
                                && level.getBiome(fish.blockPosition()).is(habitat)),
                        "A leopardShark was inserted outside the sampled habitat");
                inserted += spawned.size();
                spawned.forEach(LeopardShark::discard);
                spawned.clear();
            }
            LogUtils.getLogger().info("LeopardShark natural spawn {} Y={}: attempts={}, candidates={}, leopardShark={}, inserted={}",
                    habitat.location(), y, attempts, candidates[0], candidates[1], inserted);
            test.assertTrue(inserted > 0, "NaturalSpawner inserted no leopardShark in " + habitat.location());
        } finally {
            spawned.forEach(LeopardShark::discard);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            previousBlocks.forEach((pos, state) -> level.setBlock(pos, state, 2));
            chunk.fillBiomesFromNoise((x, dy, z, climate) -> originalBiomes.get(new BlockPos(x, dy, z)), sampler);
        }
    }

    @GameTest(template = TANK, batch = "leopardShark_flee", timeoutTicks = 150)
    public static void playerDamageStartsFlightAndNeverTargetsTheAttacker(GameTestHelper test) {
        var level = test.getLevel();
        for (BlockPos pos : BlockPos.betweenClosed(test.absolutePos(new BlockPos(4, 2, 1)),
                test.absolutePos(new BlockPos(24, 6, 7)))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        var fish = ModEntityTypes.LEOPARD_SHARK.get().create(level);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var position = test.absolutePos(new BlockPos(10, 4, 4));
        fish.setPos(Vec3.atBottomCenterOf(position));
        player.setPos(Vec3.atBottomCenterOf(position.west(2)));
        level.addFreshEntity(fish);
        test.runAtTickTime(5, () -> test.assertTrue(
                fish.hurt(level.damageSources().playerAttack(player), 1), "Player hit did not register"));
        boolean[] swamAway = {false};
        for (int sample = 10; sample <= 95; sample += 5) {
            test.runAtTickTime(sample, () -> {
                test.assertTrue(fish.getTarget() == null && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.5,
                        "Player became a target or base speed changed");
                if (fish.motion() == AbstractMarinePredator.Motion.FLEE && fish.getNavigation().getPath() != null
                        && fish.distanceToSqr(player) > 9.0) {
                    swamAway[0] = true;
                }
            });
        }
        test.runAtTickTime(120, () -> {
            test.assertTrue(swamAway[0], "Shark did not swim away from its attacker");
            test.assertTrue(fish.motion() != AbstractMarinePredator.Motion.FLEE && fish.getTarget() == null, "Flight should expire without retaliation");
            fish.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK, batch = "leopard_reef", timeoutTicks = 250)
    public static void swimsAroundAReefToReachBottomPrey(GameTestHelper test) {
        prepareHuntingTank(test, true);
        var shark = test.spawn(ModEntityTypes.LEOPARD_SHARK.get(), 6, 4, 4);
        var prey = test.spawn(EntityType.TROPICAL_FISH, 15, 3, 7);
        prey.setNoAi(true);
        prey.setNoGravity(true);
        float initial = prey.getHealth();
        test.succeedWhen(() -> {
            test.assertTrue(shark.getX() > test.absolutePos(new BlockPos(11, 2, 2)).getX()
                            && shark.isInWater() && prey.getHealth() < initial,
                    "Shark did not pass the ridge and bite its near-floor prey: " + shark.position()
                            + " targetMatches=" + (shark.getTarget() == prey) + " prey=" + prey.position());
            shark.discard();
            prey.discard();
        });
    }

    private static void prepareHuntingTank(GameTestHelper test, boolean reef) {
        // Bound the encounter so a patrol cannot leave the search radius before its first scan.
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(4, 1, 1), new BlockPos(18, 7, 9))) {
            boolean boundary = p.getX() == 4 || p.getX() == 18 || p.getY() == 1 || p.getY() == 7
                    || p.getZ() == 1 || p.getZ() == 9;
            boolean ridge = reef && p.getX() >= 9 && p.getX() <= 11 && p.getY() <= 3 && p.getZ() <= 5;
            test.setBlock(p, boundary || ridge ? Blocks.STONE : Blocks.WATER);
        }
    }

    private static void hunt(GameTestHelper test, EntityType<? extends Mob> type) {
        prepareHuntingTank(test, false);
        boolean benthic = type == ModEntityTypes.SEA_URCHIN.get() || type == ModEntityTypes.SWIMMING_CRAB.get()
                || type == ModEntityTypes.BROWN_CRAB.get();
        var prey = test.spawn(type, 11, benthic ? 2 : 4, 4);
        prey.setNoAi(true);
        prey.setNoGravity(true);
        var shark = test.spawn(ModEntityTypes.LEOPARD_SHARK.get(), 7, 4, 4);
        float initial = prey.getHealth();
        test.succeedWhen(() -> {
            test.assertTrue(prey.getHealth() < initial, "No bite on " + type + " motion=" + shark.motion()
                    + " distance=" + shark.distanceTo(prey) + " targetMatches=" + (shark.getTarget() == prey)
                    + " route=" + shark.getNavigation().getPath() + " arrived=" + shark.getNavigation().isDone()
                    + " shark=" + shark.position() + " prey=" + prey.position());
            test.assertTrue(prey.getHealth() == Math.max(0, initial - 4), "First bite was not 4 HP");
            shark.discard();
            prey.discard();
        });
    }

    @GameTest(template = TANK, batch = "leopard_hunt_Mackerel", timeoutTicks = 240)
    public static void huntsMackerel(GameTestHelper test) {
        hunt(test, ModEntityTypes.MACKEREL.get());
    }

    @GameTest(template = TANK, batch = "leopard_hunt_TropicalFish", timeoutTicks = 240)
    public static void huntsTropicalFish(GameTestHelper test) {
        hunt(test, EntityType.TROPICAL_FISH);
    }

    @GameTest(template = TANK, batch = "leopard_hunt_SwimmingCrab", timeoutTicks = 240)
    public static void huntsSwimmingCrab(GameTestHelper test) {
        hunt(test, ModEntityTypes.SWIMMING_CRAB.get());
    }

    @GameTest(template = TANK, batch = "leopard_hunt_BrownCrab", timeoutTicks = 240)
    public static void huntsBrownCrab(GameTestHelper test) {
        hunt(test, ModEntityTypes.BROWN_CRAB.get());
    }

    @GameTest(template = TANK, batch = "leopard_hunt_SeaUrchin", timeoutTicks = 240)
    public static void huntsSeaUrchin(GameTestHelper test) {
        hunt(test, ModEntityTypes.SEA_URCHIN.get());
    }
}
