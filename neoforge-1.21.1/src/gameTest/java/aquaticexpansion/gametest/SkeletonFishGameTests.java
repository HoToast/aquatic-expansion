package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.monster.SkeletonFish;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.worldgen.PelagicBiomes;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SkeletonFishGameTests {
    private static final String ROOM = "predator_waterway";

    @GameTest(template = ROOM, batch = "skeleton_fish_pools")
    public static void skeletonFishUsesAllOceanMonsterPools(GameTestHelper test) {
        var fish = ModEntityTypes.SKELETON_FISH.get();
        test.assertTrue(fish.getCategory() == MobCategory.MONSTER, "Skeleton fish must use the monster cap");
        var biomes = test.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : List.of(Biomes.OCEAN, Biomes.WARM_OCEAN, Biomes.LUKEWARM_OCEAN, Biomes.COLD_OCEAN, Biomes.FROZEN_OCEAN,
                Biomes.DEEP_OCEAN, Biomes.DEEP_LUKEWARM_OCEAN, Biomes.DEEP_COLD_OCEAN, Biomes.DEEP_FROZEN_OCEAN,
                PelagicBiomes.PELAGIC_OCEAN, PelagicBiomes.MIDNIGHT_ZONE, Biomes.RIVER, Biomes.SWAMP, Biomes.PLAINS)) {
            int weight = biome == PelagicBiomes.MIDNIGHT_ZONE ? 6 : biome == PelagicBiomes.PELAGIC_OCEAN ? 3
                    : biome == Biomes.RIVER || biome == Biomes.SWAMP || biome == Biomes.PLAINS ? 0
                    : biome.location().getPath().startsWith("deep_") ? 3 : 1;
            var entries = biomes.getOrThrow(biome).getMobSettings().getMobs(MobCategory.MONSTER).unwrap().stream()
                    .filter(spawn -> spawn.type == fish).toList();
            test.assertTrue(entries.size() == (weight == 0 ? 0 : 1), "Unexpected number of spawn entries for " + biome);
            if (weight != 0) {
                var entry = entries.get(0);
                test.assertTrue(entry.getWeight().asInt() == weight && entry.minCount == 1 && entry.maxCount == 3,
                        "Wrong spawn weight or pack size for " + biome);
            }
        }
        test.succeed();
    }

    @GameTest(template = ROOM, batch = "skeleton_fish_spawn")
    public static void skeletonFishNaturalPlacementRequiresDarkOceanWater(GameTestHelper test) {
        var level = test.getLevel();
        int y = level.getSeaLevel() - 6 - test.absolutePos(BlockPos.ZERO).getY();
        var wet = new BlockPos(5, y, 4);
        for (var pos : BlockPos.betweenClosed(2, y - 2, 1, 8, y + 3, 7)) {
            boolean shell = pos.getX() == 2 || pos.getX() == 8 || pos.getY() == y - 2 || pos.getY() == y + 3
                    || pos.getZ() == 1 || pos.getZ() == 7;
            test.setBlock(pos, shell ? Blocks.STONE : Blocks.WATER);
        }
        var absolute = test.absolutePos(wet);
        var undo = new ArrayList<Runnable>();
        TestBiomes.setBiome(level, absolute, Biomes.FROZEN_OCEAN, undo);
        // Light propagation is asynchronous. Check the actual fixture before testing any spawn rule.
        test.runAfterDelay(15, () -> verifyPlacement(test, wet, undo, false, 30));
    }

    private static void verifyPlacement(GameTestHelper test, BlockPos wet, List<Runnable> undo, boolean lit, int remaining) {
        var level = test.getLevel();
        var absolute = test.absolutePos(wet);
        boolean pending = level.getBrightness(LightLayer.SKY, absolute) != 0
                || (level.getBrightness(LightLayer.BLOCK, absolute) > 0) != lit;
        if (pending && remaining > 0) {
            test.runAfterDelay(1, () -> verifyPlacement(test, wet, undo, lit, remaining - 1));
            return;
        }
        boolean nextPhase = false;
        try {
            test.assertTrue(!pending, "Lighting did not settle, expected lit=" + lit + ", " + spawnConditions(level, absolute));
            if (lit) {
                test.assertTrue(!spawnAllowed(level, absolute, MobSpawnType.NATURAL), "Lit ocean water must reject a natural spawn");
                for (var reason : List.of(MobSpawnType.STRUCTURE, MobSpawnType.SPAWN_EGG, MobSpawnType.COMMAND)) {
                    test.assertTrue(spawnAllowed(level, absolute.above(), reason), reason + " must bypass natural-only depth, light and chance");
                }
                test.succeed();
                return;
            }
            test.assertTrue(spawnAllowed(level, absolute, MobSpawnType.NATURAL),
                    "Sea level minus six must admit dark frozen ocean spawns: " + spawnConditions(level, absolute));
            test.assertTrue(!spawnAllowed(level, absolute.above(), MobSpawnType.NATURAL), "Sea level minus five must reject natural spawns");
            test.setBlock(wet.below(), Blocks.STONE);
            test.assertTrue(!spawnAllowed(level, absolute, MobSpawnType.NATURAL), "The water column must extend one block below the spawn");
            test.setBlock(wet.below(), Blocks.WATER);
            var old = level.getDifficulty();
            try {
                level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
                test.assertTrue(!spawnAllowed(level, absolute, MobSpawnType.NATURAL), "Peaceful must reject natural spawns");
            } finally {
                level.getServer().setDifficulty(old, true);
            }
            TestBiomes.setBiome(level, absolute, Biomes.RIVER, undo);
            test.assertTrue(!spawnAllowed(level, absolute, MobSpawnType.NATURAL), "Dark river water must reject a spawn");
            for (var biome : List.of(Biomes.OCEAN, Biomes.DEEP_OCEAN, PelagicBiomes.PELAGIC_OCEAN, PelagicBiomes.MIDNIGHT_ZONE)) {
                TestBiomes.setBiome(level, absolute, biome, undo);
                var vanillaRolls = RandomSource.create(421065);
                var fishRolls = RandomSource.create(421065);
                int passed = 0;
                for (int i = 0; i < 8000; i++) {
                    boolean expected = Monster.isDarkEnoughToSpawn(level, absolute, vanillaRolls) && vanillaRolls.nextInt(40) == 0;
                    boolean actual = SkeletonFish.checkSpawnRules(ModEntityTypes.SKELETON_FISH.get(), level,
                            MobSpawnType.NATURAL, absolute, fishRolls);
                    test.assertTrue(actual == expected, "Natural placement diverged from vanilla darkness plus one chance in forty");
                    if (actual) passed++;
                }
                test.assertTrue(passed >= 150 && passed <= 250, "Unexpected dark-water placement sample: " + passed);
                LogUtils.getLogger().info("SKELETON_FISH_SPAWN_RATE biome={} passed={}/8000", biome.location(), passed);
            }
            test.assertTrue(!spawnAllowed(level, test.absolutePos(wet.above(3)), MobSpawnType.NATURAL), "Dry cells must reject a spawn");
            test.setBlock(wet.east(), Blocks.GLOWSTONE);
            test.runAfterDelay(15, () -> verifyPlacement(test, wet, undo, true, 30));
            nextPhase = true;
        } finally {
            if (!nextPhase) {
                for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
            }
        }
    }

    private static boolean spawnAllowed(ServerLevel level, BlockPos pos, MobSpawnType reason) {
        var random = RandomSource.create(17);
        for (int attempt = 0; attempt < 512; attempt++) {
            if (SkeletonFish.checkSpawnRules(ModEntityTypes.SKELETON_FISH.get(), level, reason, pos, random)) return true;
        }
        return false;
    }

    @GameTest(template = ROOM, batch = "skeleton_fish_natural_spawner", timeoutTicks = 270)
    public static void naturalSkeletonFishKeepPatrollingOutsideDespawnResetRange(GameTestHelper test) {
        checkIdlePatrol(test, true);
    }

    @GameTest(template = ROOM, batch = "skeleton_fish_idle_patrol", timeoutTicks = 270)
    public static void idleSkeletonFishRestartPatrolWithoutSpawnLottery(GameTestHelper test) {
        checkIdlePatrol(test, false);
    }

    private static void checkIdlePatrol(GameTestHelper test, boolean natural) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO));
        var center = chunk.getPos().getMiddleBlockPosition(level.getSeaLevel() - 10);
        var patrolTank = center.atY(175);
        var ticket = net.minecraft.server.level.TicketType.PORTAL;
        level.getChunkSource().addRegionTicket(ticket, chunk.getPos(), 2, center);
        var undo = new ArrayList<Runnable>();
        var spawned = new ArrayList<SkeletonFish>();
        var observer = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SkeletonFishSpawn"));
        observer.setPos(Vec3.atCenterOf(center.east(42)));
        var patrolStart = new Vec3[1];
        var farthestFromStart = new double[1];
        var stateAtPatrolStart = new String[1];
        var setupFailure = new String[1];
        if (natural) {
            TestBiomes.setRegion(level, center.offset(-4, 0, -4), center.offset(4, 0, 4), Biomes.WARM_OCEAN, undo);
            fillPatrolTank(level, center, 2);
        }
        // Leave at least 100 idle ticks before the fixed tick-150 observation.
        test.onEachTick(() -> {
            long tick = test.getTick();
            if (tick < 25 || tick > 48 || !spawned.isEmpty() || setupFailure[0] != null) return;
            if (natural && tick < 48 && level.getBrightness(LightLayer.SKY, center) != 0) return;
            level.players().add(observer);
            var type = ModEntityTypes.SKELETON_FISH.get();
            if (!level.isPositionEntityTicking(center)) {
                setupFailure[0] = "Patrol chunk is not ticking at " + center;
                return;
            }
            if (natural) {
                setupFailure[0] = sampleNaturalPack(level, chunk, center, spawned);
                if (setupFailure[0] != null) return;
            }
            fillPatrolTank(level, patrolTank, 6);
            if (!natural) {
                var subject = type.create(level);
                if (subject != null) {
                    subject.setPos(Vec3.atCenterOf(patrolTank));
                    if (level.addFreshEntity(subject)) spawned.add(subject);
                }
            }
            if (spawned.isEmpty() || !spawned.stream().allMatch(fish -> fish.isAddedToLevel()
                    && !fish.isPersistenceRequired() && (!natural || fish.getBlockY() < level.getSeaLevel() - 5))) {
                setupFailure[0] = "Expected an eligible nonpersistent fish, natural=" + natural + ", fish=" + spawned;
                return;
            }
            for (int i = 1; i < spawned.size(); i++) spawned.get(i).discard();
            spawned.get(0).setPos(Vec3.atCenterOf(patrolTank));
            observer.setPos(Vec3.atCenterOf(patrolTank.east(42)));
        });
        test.runAfterDelay(150, () -> {
            if (setupFailure[0] != null) return;
            var fish = spawned.get(0);
            stateAtPatrolStart[0] = "ticks=" + fish.tickCount + ", idle=" + fish.getNoActionTime()
                    + ", alive=" + fish.isAlive() + ", inWater=" + fish.isInWater() + ", target=" + fish.getTarget()
                    + ", position=" + fish.position() + ", observer distance=" + fish.distanceTo(observer);
            if (!fish.isAlive() || !fish.isInWater() || fish.getTarget() != null || fish.getNoActionTime() < 100) return;
            // Discard any earlier route and drift so the fish must start a new cruise with the despawn timer running.
            fish.getNavigation().stop();
            fish.setPos(Vec3.atCenterOf(patrolTank));
            fish.setDeltaMovement(Vec3.ZERO);
            fish.getRandom().setSeed(42L);
            patrolStart[0] = fish.position();
        });
        test.onEachTick(() -> {
            if (patrolStart[0] != null) {
                farthestFromStart[0] = Math.max(farthestFromStart[0], spawned.get(0).position().distanceToSqr(patrolStart[0]));
            }
        });
        test.runAfterDelay(250, () -> {
            try {
                test.assertTrue(setupFailure[0] == null, "Patrol setup failed: " + setupFailure[0]);
                var fish = spawned.get(0);
                float waterMalus = fish.getPathfindingMalus(PathType.WATER);
                test.assertTrue(waterMalus == 0.0F, "Patrol must accept open water, WATER malus: " + waterMalus);
                test.assertTrue(patrolStart[0] != null, "Fish did not reach the patrol check: " + stateAtPatrolStart[0]);
                test.assertTrue(fish.isAlive() && fish.getTarget() == null && fish.getNoActionTime() >= 100
                        && farthestFromStart[0] > 1.0,
                        "Fish must begin a new patrol after 100 idle ticks. Farthest squared distance: "
                                + farthestFromStart[0] + ", noActionTime: " + fish.getNoActionTime());
                test.succeed();
            } finally {
                spawned.forEach(SkeletonFish::discard);
                level.players().remove(observer);
                for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
                level.getChunkSource().removeRegionTicket(ticket, chunk.getPos(), 2, center);
            }
        });
    }

    private static String sampleNaturalPack(ServerLevel level, net.minecraft.world.level.chunk.LevelChunk chunk,
                                            BlockPos center, List<SkeletonFish> spawned) {
        if (level.getBrightness(LightLayer.SKY, center) != 0 || level.getBrightness(LightLayer.BLOCK, center) != 0) {
            return "Natural tank is not dark: " + spawnConditions(level, center);
        }
        // This checks real insertion, not frequency. Frequency is tested separately against 8,000 seeded rolls.
        // A 16,000-draw warm-ocean sample sometimes never reaches the skeleton fish callback.
        final int sampleLimit = 128_000;
        int attempts = 0;
        int[] candidates = {0};
        var type = ModEntityTypes.SKELETON_FISH.get();
        while (attempts < sampleLimit && spawned.isEmpty()) {
            attempts++;
            NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, chunk, center,
                    (candidate, pos, unused) -> {
                        if (candidate != type || pos.distManhattan(center) > 4) return false;
                        candidates[0]++;
                        return true;
                    }, (mob, unused) -> spawned.add((SkeletonFish) mob));
        }
        LogUtils.getLogger().info("SKELETON_FISH_NATURAL attempts={} candidates={} spawned={} {}", attempts,
                candidates[0], spawned.size(), spawnConditions(level, center));
        return spawned.isEmpty() ? "No natural skeleton fish in " + attempts + " samples, candidates="
                + candidates[0] + ", " + spawnConditions(level, center) : null;
    }

    private static String spawnConditions(ServerLevel level, BlockPos pos) {
        return pos + ", biome=" + level.getBiome(pos).unwrapKey() + ", difficulty=" + level.getDifficulty()
                + ", sky=" + level.getBrightness(LightLayer.SKY, pos) + ", block=" + level.getBrightness(LightLayer.BLOCK, pos);
    }

    private static void fillPatrolTank(ServerLevel level, BlockPos center, int halfHeight) {
        for (var pos : BlockPos.betweenClosed(center.offset(-6, -halfHeight, -6), center.offset(6, halfHeight, 6))) {
            boolean shell = Math.abs(pos.getX() - center.getX()) == 6 || Math.abs(pos.getZ() - center.getZ()) == 6
                    || Math.abs(pos.getY() - center.getY()) == halfHeight;
            level.setBlockAndUpdate(pos, (shell ? Blocks.STONE : Blocks.WATER).defaultBlockState());
        }
    }

    @GameTest(template = ROOM, batch = "skeleton_fish_vertical_patrol", timeoutTicks = 160)
    public static void skeletonFishReachPatrolNodesAboveAndBelow(GameTestHelper test) {
        for (var pos : BlockPos.betweenClosed(1, 1, 1, 14, 7, 7)) test.setBlock(pos, Blocks.WATER);
        var rising = test.spawn(ModEntityTypes.SKELETON_FISH.get(), 4.5F, 2.0F, 4.5F);
        var diving = test.spawn(ModEntityTypes.SKELETON_FISH.get(), 10.5F, 6.0F, 4.5F);
        // Fix the destinations while exercising the normal navigator, controls and water movement.
        for (var fish : List.of(rising, diving)) fish.removeAllGoals(goal -> goal instanceof RandomStrollGoal);
        var upper = test.absolutePos(new BlockPos(5, 6, 4));
        var lower = test.absolutePos(new BlockPos(11, 2, 4));
        test.runAfterDelay(3, () -> {
            startPatrolPath(test, rising, upper);
            startPatrolPath(test, diving, lower);
        });
        test.runAfterDelay(140, () -> {
            try {
                checkPatrolArrival(test, rising, upper);
                checkPatrolArrival(test, diving, lower);
                test.succeed();
            } finally {
                rising.discard();
                diving.discard();
            }
        });
    }

    private static void startPatrolPath(GameTestHelper test, SkeletonFish fish, BlockPos waypoint) {
        var path = fish.getNavigation().createPath(waypoint, 0);
        test.assertTrue(path != null && path.canReach() && fish.getNavigation().moveTo(path, 1.0),
                "No patrol path from " + fish.position() + " to " + waypoint);
    }

    private static void checkPatrolArrival(GameTestHelper test, SkeletonFish fish, BlockPos waypoint) {
        test.assertTrue(fish.isAlive() && fish.isInWater() && fish.getTarget() == null
                        && fish.getNavigation().isDone() && Math.abs(fish.getY() - waypoint.getY()) < 1.0,
                "Expected patrol arrival at " + waypoint + ", position=" + fish.position()
                        + ", path=" + fish.getNavigation().getPath() + ", pitch=" + fish.getXRot());
    }

    @GameTest(template = ROOM, batch = "skeleton_fish_undead")
    public static void skeletonFishObeysVanillaUndeadRules(GameTestHelper test) {
        var level = test.getLevel();
        var fish = test.spawn(ModEntityTypes.SKELETON_FISH.get(), 3.5F, 2.0F, 4.5F);
        test.assertTrue(fish.getMaxHealth() == 16 && fish.getAttributeBaseValue(Attributes.MOVEMENT_SPEED) == 0.45
                && fish.getAttributeBaseValue(Attributes.FOLLOW_RANGE) == 16, "Wrong skeleton fish base attributes");
        test.assertTrue(fish.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD) && fish.getType().is(net.minecraft.tags.EntityTypeTags.SENSITIVE_TO_SMITE),
                "Smite must recognize the fish as undead");
        test.assertTrue(!fish.addEffect(new MobEffectInstance(MobEffects.POISON, 30))
                && !fish.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 30)), "Undead effect immunity missing");
        test.assertTrue(fish.canBreatheUnderwater() && !fish.hurt(level.damageSources().drown(), 4), "Drowning immunity missing");
        fish.setHealth(12);
        MobEffects.HEAL.value().applyInstantenousEffect(null, null, fish, 0, 1);
        test.assertTrue(fish.getHealth() < 12, "Instant Health should damage an undead fish");
        float hurt = fish.getHealth();
        MobEffects.HARM.value().applyInstantenousEffect(null, null, fish, 0, 1);
        test.assertTrue(fish.getHealth() > hurt, "Instant Damage should heal an undead fish");
        fish.discard();
        test.succeed();
    }

    @GameTest(template = ROOM, batch = "skeleton_fish_combat", timeoutTicks = 160)
    public static void skeletonFishAcquiresPlayersAndBitesOnCadence(GameTestHelper test) {
        var level = test.getLevel();
        for (var pos : BlockPos.betweenClosed(1, 2, 2, 13, 5, 6)) test.setBlock(pos, Blocks.WATER);
        var fish = test.spawn(ModEntityTypes.SKELETON_FISH.get(), 2.5F, 2.0F, 4.5F);
        fish.getRandom().setSeed(42L);
        // Keep the non-target nearby but out of the bite corridor.
        var drowned = test.spawn(EntityType.DROWNED, 3.5F, 2.0F, 3.0F);
        drowned.setNoAi(true);
        var target = new BiteTarget(level, fish);
        target.setPos(test.absoluteVec(new Vec3(8.5, 3.0, 4.5)));
        target.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        test.runAfterDelay(10, () -> {
            test.assertTrue(fish.getTarget() == null, "A nearby drowned must not be selected as a target");
            level.players().add(target);
        });
        test.runAfterDelay(130, () -> {
            try {
                test.assertTrue(target.bites.size() >= 2 && target.synchronizedWithJaw, "The player must be pursued and bitten at frame 6: " + target.bites);
                for (int i = 1; i < target.bites.size(); i++) {
                    test.assertTrue(target.bites.get(i) - target.bites.get(i - 1) == 20, "Wrong bite cadence: " + target.bites);
                }
                test.succeed();
            } finally {
                level.players().remove(target);
                fish.discard();
                drowned.discard();
            }
        });
    }

    private static final class BiteTarget extends FakePlayer {
        private final SkeletonFish fish;
        private final List<Long> bites = new ArrayList<>();
        private boolean synchronizedWithJaw = true;

        private BiteTarget(ServerLevel level, SkeletonFish fish) {
            super(level, new GameProfile(UUID.randomUUID(), "SkeletonFishBite"));
            this.fish = fish;
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            if (source.getEntity() != fish) return false;
            float expected = switch (level().getDifficulty()) { case EASY -> 4; case HARD -> 6; default -> 5; };
            synchronizedWithJaw &= fish.biteTicks(0) == 6 && amount == expected;
            bites.add(level().getGameTime());
            return true;
        }
    }

    @GameTest(template = ROOM, batch = "skeleton_fish_stranding", timeoutTicks = 340)
    public static void skeletonFishFlopsInShadeBurnsInSunAndReturnsToWater(GameTestHelper test) {
        var level = test.getLevel();
        long oldTime = level.getDayTime();
        level.setDayTime(6000);
        level.updateSkyBrightness();
        int height = 280 - test.absolutePos(BlockPos.ZERO).getY();
        var dry = new BlockPos(5, height, 4);
        for (var pos : BlockPos.betweenClosed(2, height - 1, 1, 8, height - 1, 7)) test.setBlock(pos, Blocks.STONE);
        for (var pos : BlockPos.betweenClosed(2, height, 1, 8, height + 1, 7)) test.setBlock(pos, Blocks.AIR);
        for (var pos : BlockPos.betweenClosed(2, height + 2, 1, 8, height + 2, 7)) test.setBlock(pos, Blocks.STONE);
        var fish = ModEntityTypes.SKELETON_FISH.get().create(level);
        fish.setPersistenceRequired();
        fish.setPos(Vec3.atBottomCenterOf(test.absolutePos(dry)));
        var hopped = new boolean[1];
        test.onEachTick(() -> hopped[0] |= fish.isAddedToLevel() && fish.getY() > test.absolutePos(dry).getY() + 0.12);
        test.startSequence().thenWaitUntil(() ->
                test.assertTrue(!level.canSeeSky(fish.blockPosition()), "Waiting for the test roof to cast shade"))
                .thenExecute(() -> test.assertTrue(level.addFreshEntity(fish), "Could not place the stranded test fish"))
                .thenIdle(28).thenExecute(() -> {
                    test.assertTrue(fish.flopTicks(0) >= 0 && hopped[0] && fish.getHealth() == 16 && !fish.isOnFire(),
                            "Shaded fish should flop without damage at " + fish.position() + ", hp=" + fish.getHealth()
                                    + ", flop=" + fish.flopTicks(0) + ", jumped=" + hopped[0] + ", fire=" + fish.isOnFire());
                    for (var pos : BlockPos.betweenClosed(2, height + 2, 1, 8, height + 2, 7)) test.setBlock(pos, Blocks.AIR);
                    fish.setNoAi(true);
                })
                .thenWaitUntil(() -> test.assertTrue(fish.isOnFire(), "Waiting for the vanilla sunlight roll at "
                        + fish.blockPosition() + ", day=" + level.isDay() + ", sky=" + level.canSeeSky(fish.blockPosition())))
                .thenExecute(() -> {
                    for (var pos : BlockPos.betweenClosed(4, height, 3, 6, height + 2, 5)) test.setBlock(pos, Blocks.WATER);
                    fish.setPos(Vec3.atBottomCenterOf(test.absolutePos(dry)));
                    fish.setNoAi(false);
                }).thenIdle(12).thenExecute(() -> {
                    try {
                        test.assertTrue(fish.isInWater() && fish.flopTicks(0) < 0 && !fish.isOnFire(),
                                "Re-entry must clear flopping and extinguish fire");
                    } finally {
                        level.setDayTime(oldTime);
                        level.updateSkyBrightness();
                        fish.discard();
                        for (var pos : BlockPos.betweenClosed(4, height, 3, 6, height + 2, 5)) test.setBlock(pos, Blocks.AIR);
                    }
                }).thenSucceed();
    }

    @GameTest(template = ROOM, batch = "skeleton_fish_loot")
    public static void skeletonFishOnlyDropsBonesAndSupportsLooting(GameTestHelper test) {
        var level = test.getLevel();
        var fish = ModEntityTypes.SKELETON_FISH.get().create(level);
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, fish)
                .withParameter(LootContextParams.ORIGIN, fish.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                .withParameter(LootContextParams.ATTACKING_ENTITY, player).create(LootContextParamSets.ENTITY);
        var table = level.getServer().reloadableRegistries().getLootTable(fish.getType().getDefaultLootTable());
        var plain = new ItemStack(Items.IRON_SWORD);
        var looting = plain.copy();
        looting.enchant(aquaticexpansion.gametest.TestSupport.enchantment(test.getLevel(), Enchantments.LOOTING), 3);
        int seen = 0, max = 0;
        for (long seed = 1; seed <= 96; seed++) {
            player.setItemInHand(InteractionHand.MAIN_HAND, plain);
            int base = bones(test, table.getRandomItems(params, seed));
            test.assertTrue(base <= 2, "Base bone yield must not exceed two");
            seen |= 1 << base;
            player.setItemInHand(InteractionHand.MAIN_HAND, looting);
            int bonus = bones(test, table.getRandomItems(params, seed));
            test.assertTrue(bonus >= base && bonus <= base + 3, "Looting III must add at most three bones");
            max = Math.max(max, bonus);
        }
        test.assertTrue(seen == 7 && max == 5, "Expected all base yields and a five-bone Looting III roll");
        test.succeed();
    }

    private static int bones(GameTestHelper test, List<ItemStack> drops) {
        var present = drops.stream().filter(stack -> !stack.isEmpty()).toList();
        test.assertTrue(present.stream().allMatch(stack -> stack.is(Items.BONE)), "Only bones should drop: " + present);
        return present.stream().mapToInt(ItemStack::getCount).sum();
    }
}
