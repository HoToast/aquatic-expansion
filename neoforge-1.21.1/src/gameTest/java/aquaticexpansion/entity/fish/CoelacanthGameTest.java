package aquaticexpansion.entity.fish;

import net.minecraft.core.component.DataComponents;

import net.minecraft.world.entity.SpawnPlacements;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CoelacanthGameTest {
    private static final String TANK = "predator_waterway";

    @GameTest(template = TANK, batch = "coelacanth_spawn")
    public static void spawnListsAndPlacementUseTheActualDeepBiome(GameTestHelper test) {
        var level = test.getLevel();
        var type = ModEntityTypes.COELACANTH.get();
        var fish = type.create(level);
        test.assertTrue(fish.getMaxHealth() == 14 && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.3
                        && !AgeableMob.class.isInstance(fish) && type.getCategory() == MobCategory.WATER_AMBIENT
                        && SpawnPlacements.getPlacementType(type) == SpawnPlacementTypes.IN_WATER,
                "Incorrect coelacanth attributes or placement type");
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : biomes.holders().toList()) {
            var matches = biome.value().getMobSettings().getMobs(MobCategory.WATER_AMBIENT).unwrap().stream()
                    .filter(entry -> entry.type == type).toList();
            int weight = biome.is(PelagicBiomes.MIDNIGHT_ZONE) ? 3
                    : biome.is(BiomeTags.IS_OCEAN) || biome.is(PelagicBiomes.PELAGIC_OCEAN) ? 1 : 0;
            test.assertTrue(weight == 0 ? matches.isEmpty() : matches.size() == 1
                            && matches.get(0).getWeight().asInt() == weight
                            && matches.get(0).minCount == 1 && matches.get(0).maxCount == 2,
                    "Invalid or duplicate spawn entries in " + biome.key().location());
        }

        var pos = water(test, -17, 1);
        var chunk = level.getChunkAt(pos);
        var original = level.getBiome(pos);
        var sampler = level.getChunkSource().randomState().sampler();
        try {
            for (var key : List.of(PelagicBiomes.MIDNIGHT_ZONE, PelagicBiomes.PELAGIC_OCEAN,
                    Biomes.WARM_OCEAN, Biomes.DEEP_FROZEN_OCEAN, Biomes.OCEAN)) {
                var biome = biomes.getHolderOrThrow(key);
                chunk.fillBiomesFromNoise((x, y, z, state) -> biome, sampler);
                test.assertTrue(SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                        "Water at Y=-17 should pass in " + key.location());
                test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos.above(), level.random),
                        "Water at Y=-16 should fail in " + key.location());
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                    "Coelacanth placement accepted air");
            level.setBlock(pos, Blocks.BARRIER.defaultBlockState(), 2);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                    "Coelacanth placement accepted solid blocks");
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            var river = biomes.getHolderOrThrow(Biomes.RIVER);
            chunk.fillBiomesFromNoise((x, y, z, state) -> river, sampler);
            test.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random),
                    "Coelacanth placement accepted a river");
        } finally {
            chunk.fillBiomesFromNoise((x, y, z, state) -> original, sampler);
        }
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "coelacanth_bucket")
    public static void eggAndBucketWorkOutsideTheNaturalHabitat(GameTestHelper test) {
        var level = test.getLevel();
        var cell = new BlockPos(2, 2, 2);
        test.setBlock(cell.below(), Blocks.STONE);
        var worldCell = test.absolutePos(cell);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CoelacanthTest"));
        var egg = ModItems.COELACANTH_SPAWN_EGG.get();
        test.assertTrue(egg.getType(egg.getDefaultInstance()) == ModEntityTypes.COELACANTH.get() && egg.getColor(0) == 0x344B68
                        && egg.getColor(1) == 0xA4B6C2, "Wrong spawn egg type or colors");
        player.setItemInHand(InteractionHand.MAIN_HAND, egg.getDefaultInstance());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(worldCell), Direction.UP, worldCell.below(), false);
        test.assertTrue(egg.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "Coelacanth egg failed outside its natural habitat");
        var zone = new AABB(worldCell).inflate(0.8);
        var fish = level.getEntitiesOfClass(Coelacanth.class, zone);
        test.assertTrue(fish.size() == 1, "The egg should spawn exactly one coelacanth");
        var original = fish.get(0);
        var name = Component.literal("Old Fin");
        original.setHealth(9);
        original.setCustomName(name);
        test.setBlock(cell, Blocks.WATER);
        test.runAtTickTime(3, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
            test.assertTrue(original.interact(player, InteractionHand.MAIN_HAND).consumesAction() && original.isRemoved(),
                    "Coelacanth pickup did not remove the original fish");
            var bucket = ModItems.COELACANTH_BUCKET.get();
            var stack = player.getItemInHand(InteractionHand.MAIN_HAND);
            test.assertTrue(stack.is(bucket), "Pickup returned the wrong bucket");
            test.setBlock(cell, Blocks.AIR);
            test.assertTrue(bucket.emptyContents(player, level, worldCell, null, stack), "Bucket failed to replace water");
            bucket.checkExtraContent(player, level, stack, worldCell);
            var released = level.getEntitiesOfClass(Coelacanth.class, zone);
            test.assertTrue(released.size() == 1, "Coelacanth bucket should release exactly one fish");
            var result = released.get(0);
            test.assertTrue(result.fromBucket() && result.requiresCustomPersistence() && !result.removeWhenFarAway(20000)
                            && result.getHealth() == 9 && name.equals(result.getCustomName()) && !result.isNoAi(),
                    "Bucket lost health, custom name, AI, or persistence");
            result.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK, batch = "coelacanth_runtime_spawn")
    public static void normalOceanCanProduceCoelacanthThroughTheNaturalSpawner(GameTestHelper test) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(128, 0, 0));
        var center = chunk.getPos().getMiddleBlockPosition(-22);
        var sampler = level.getChunkSource().randomState().sampler();
        var oldBiome = level.getBiome(center);
        var ocean = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.OCEAN);
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "DeepOceanTest"));
        player.moveTo(center.getX() + 36.5, center.getY(), center.getZ() + 0.5, 0, 0);
        level.addNewPlayer(player);
        var spawned = new ArrayList<Coelacanth>();
        try {
            chunk.fillBiomesFromNoise((x, y, z, climate) -> ocean, sampler);
            for (var pos : BlockPos.betweenClosed(center.offset(-7, -2, -7), center.offset(7, 3, 7))) {
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            }
            // Exercise a reproducible sequence of weighted draws in this isolated batch.
            level.random.setSeed(3100L);
            int[] candidates = {0, 0};
            for (int attempt = 0; attempt < 80 && spawned.isEmpty(); attempt++) {
                // Isolate this entry while the runtime spawner still performs its usual pool and placement checks.
                NaturalSpawner.spawnCategoryForPosition(MobCategory.WATER_AMBIENT, level, chunk, center,
                        (type, position, spawnChunk) -> {
                            candidates[0]++;
                            if (type != ModEntityTypes.COELACANTH.get()) {
                                return false;
                            }
                            candidates[1]++;
                            return true;
                        },
                        (mob, spawnChunk) -> {
                            if (mob instanceof Coelacanth fish && fish.isAddedToLevel()) {
                                spawned.add(fish);
                            }
                        });
            }
            test.assertTrue(!spawned.isEmpty() && spawned.stream().allMatch(fish -> fish.getBlockY() == -22
                            && level.getBiome(fish.blockPosition()).is(Biomes.OCEAN)),
                    "Expected coelacanth in ordinary ocean at Y=-22, candidates=" + candidates[0]
                            + ", coelacanth candidates=" + candidates[1] + ", spawned=" + spawned);
        } finally {
            spawned.forEach(Coelacanth::discard);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            chunk.fillBiomesFromNoise((x, y, z, climate) -> oldBiome, sampler);
        }
        test.succeed();
    }

    @GameTest(template = TANK, batch = "coelacanth_bite", timeoutTicks = 185)
    public static void bitesForThreeFourAndFiveDamageWithAThirtyTickCooldown(GameTestHelper test) {
        var level = test.getLevel();
        var original = level.getDifficulty();
        Vec3 start = Vec3.atBottomCenterOf(water(test, 25, 5));
        var difficulties = List.of(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD);
        for (int index = 0; index < difficulties.size(); index++) {
            int stage = index;
            test.runAtTickTime(1 + stage * 65, () -> {
                level.getServer().setDifficulty(difficulties.get(stage), true);
                var prey = spawn(test, ModEntityTypes.FLASHLIGHT_FISH.get(), start.add(1.55, 0, 0));
                prey.setNoAi(true);
                if (stage == 2) {
                    prey.getAttribute(Attributes.MAX_HEALTH).setBaseValue(9);
                    prey.setHealth(9);
                }
                var predator = spawn(test, ModEntityTypes.COELACANTH.get(), start);
                var firstHit = new long[1];
                test.startSequence().thenWaitUntil(() -> {
                    var health = stage == 0 ? 1 : stage == 1 ? 0 : 4;
                    test.assertTrue(prey.getHealth() == health, "Incorrect bite health on " + difficulties.get(stage));
                    firstHit[0] = level.getGameTime();
                }).thenIdle(stage == 0 ? 29 : 1).thenExecute(() -> {
                    if (stage == 0) {
                        test.assertTrue(prey.getHealth() == 1, "The bite cooldown ended early");
                    }
                }).thenWaitUntil(() -> {
                    if (stage == 0) {
                        test.assertTrue(!prey.isAlive() && level.getGameTime() - firstHit[0] >= 30,
                                "The second easy bite must land at least 30 ticks after the first");
                    }
                }).thenExecute(() -> {
                    predator.discard();
                    prey.discard();
                    if (stage == 2) {
                        level.getServer().setDifficulty(original, true);
                        test.succeed();
                    }
                });
            });
        }
    }

    @GameTest(template = TANK, batch = "coelacanth_sight")
    public static void ignoresOtherFishAndNeverAcquiresBlockedOrOutOfRangePrey(GameTestHelper test) {
        var center = water(test, 25, 10);
        var start = Vec3.atBottomCenterOf(center);
        var cod = spawn(test, EntityType.COD, start.add(-1, 0, 0));
        cod.setNoAi(true);
        var blocked = spawn(test, ModEntityTypes.FLASHLIGHT_FISH.get(), start.add(2.3, 0, 0));
        blocked.setNoAi(true);
        var distant = spawn(test, ModEntityTypes.FLASHLIGHT_FISH.get(), start.add(0, 0, -8.2));
        distant.setNoAi(true);
        for (var wall : BlockPos.betweenClosed(center.offset(1, -1, -2), center.offset(1, 3, 2))) {
            test.getLevel().setBlock(wall, Blocks.STONE.defaultBlockState(), 2);
        }
        var predator = spawn(test, ModEntityTypes.COELACANTH.get(), start);
        predator.goalSelector.removeAllGoals(goal -> goal instanceof net.minecraft.world.entity.ai.goal.RandomSwimmingGoal);
        test.runAtTickTime(42, () -> {
            test.assertTrue(predator.getTarget() == null && blocked.getHealth() == 4 && distant.getHealth() == 4
                            && cod.getHealth() == cod.getMaxHealth(), "A blocked, distant or non-prey fish became a target");
            predator.discard();
            cod.discard();
            blocked.discard();
            distant.discard();
            test.succeed();
        });
    }

    @GameTest(template = TANK, batch = "coelacanth_flee", timeoutTicks = 200)
    public static void playerAttackInterruptsTheHuntAndFleeDoesNotStackSpeed(GameTestHelper test) {
        var level = test.getLevel();
        var start = Vec3.atBottomCenterOf(water(test, 28, 14));
        var center = BlockPos.containing(start);
        var chunks = net.minecraft.world.level.ChunkPos.rangeClosed(
                new net.minecraft.world.level.ChunkPos(center.offset(-18, 0, -18)),
                new net.minecraft.world.level.ChunkPos(center.offset(18, 0, 18))).toList();
        var ticket = net.minecraft.server.level.TicketType.PORTAL;
        for (var chunk : chunks) {
            level.getChunkSource().addRegionTicket(ticket, chunk, 2, center);
        }
        var prey = spawn(test, ModEntityTypes.FLASHLIGHT_FISH.get(), start.add(5, 0, 0));
        prey.setNoAi(true);
        var predator = spawn(test, ModEntityTypes.COELACANTH.get(), start);
        predator.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(start.x + 4, start.y, start.z, 0, 0);
        var dolphin = spawn(test, EntityType.DOLPHIN, start.add(5, 1, 0));
        dolphin.setNoAi(true);
        double[] before = {0};
        test.startSequence().thenWaitUntil(() -> {
            test.assertTrue(predator.getTarget() == prey && predator.motion() == Coelacanth.Motion.CHASE
                            && Math.abs(predator.getMoveControl().getSpeedModifier() - 1.6) < 1.0E-6,
                    "The fish did not use the 1.6 pursuit speed");
        }).thenExecute(() -> {
            before[0] = predator.distanceToSqr(player);
            test.assertTrue(predator.hurt(level.damageSources().playerAttack(player), 1)
                            && predator.getTarget() == null && predator.motion() == Coelacanth.Motion.FLEE,
                    "Player damage did not immediately interrupt the hunt");
        }).thenWaitUntil(() -> {
            var path = predator.getNavigation().getPath();
            test.assertTrue(path != null && predator.getMoveControl().hasWanted()
                            && Math.abs(predator.getMoveControl().getSpeedModifier() - 1.6) < 1.0E-6
                            && Vec3.atBottomCenterOf(path.getTarget()).distanceToSqr(player.position()) > before[0],
                    "The flee goal never selected a water path at the expected speed");
        }).thenIdle(22).thenWaitUntil(() -> {
            test.assertTrue(predator.motion() == Coelacanth.Motion.FLEE && predator.distanceToSqr(player) > before[0]
                            && predator.getTarget() == null && prey.getHealth() == 4,
                    "Expected visible escape without attacking: original distance squared=" + before[0]
                            + " current=" + predator.distanceToSqr(player) + " prey health=" + prey.getHealth()
                            + " motion=" + predator.motion() + " pos=" + predator.position());
        }).thenExecute(() -> {
            test.assertTrue(predator.hurt(level.damageSources().mobAttack(dolphin), 1)
                            && predator.getTarget() == null && predator.motion() == Coelacanth.Motion.FLEE,
                    "Mob damage did not refresh passive flight");
            prey.discard();
        }).thenIdle(98).thenExecute(() -> {
            test.assertTrue(predator.motion() == Coelacanth.Motion.FLEE && predator.getTarget() == null,
                    "The second hit should refresh flight without creating a retaliation target");
        }).thenWaitUntil(() -> {
            test.assertTrue(predator.motion() != Coelacanth.Motion.FLEE && predator.getTarget() == null
                            && predator.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.3
                            && (predator.getNavigation().isDone() || predator.getMoveControl().getSpeedModifier() == 1.0),
                    "Flight did not recover to ordinary navigation speed");
        }).thenExecute(() -> {
            predator.discard();
            dolphin.discard();
            for (var chunk : chunks) {
                level.getChunkSource().removeRegionTicket(ticket, chunk, 2, center);
            }
        }).thenSucceed();
    }

    @GameTest(template = "sea_platinum_test", batch = "coelacanth_loot")
    public static void dropsOnlyTheInedibleBrewingIngredient(GameTestHelper test) {
        var level = test.getLevel();
        var fish = ModEntityTypes.COELACANTH.get().create(level);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var ingredient = ModItems.COELACANTH.get();
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                .withParameter(LootContextParams.ATTACKING_ENTITY, player).create(LootContextParamSets.ENTITY);
        var loot = level.getServer().reloadableRegistries().getLootTable(fish.getType().getDefaultLootTable()).getRandomItems(params);
        test.assertTrue(!ingredient.getDefaultInstance().has(DataComponents.FOOD) && loot.size() == 1 && loot.get(0).is(ingredient)
                        && loot.get(0).getCount() == 1, "Incorrect whole coelacanth drop");
        test.succeed();
    }

    private static BlockPos water(GameTestHelper test, int y, int radius) {
        var level = test.getLevel();
        var center = level.getChunkAt(test.absolutePos(BlockPos.ZERO)).getPos().getMiddleBlockPosition(y);
        for (var pos : BlockPos.betweenClosed(center.offset(-radius, -4, -radius), center.offset(radius, 5, radius))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
        }
        return center;
    }

    private static <T extends Mob> T spawn(GameTestHelper test, EntityType<T> type, Vec3 position) {
        var mob = type.create(test.getLevel());
        mob.moveTo(position.x, position.y, position.z, -90, 0);
        mob.setPersistenceRequired();
        test.getLevel().addFreshEntity(mob);
        return mob;
    }
}
