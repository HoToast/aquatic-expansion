package aquaticexpansion.entity.fish;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.gametest.TestBiomes;
import aquaticexpansion.mixin.NaturalSpawnStateAccess;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.registry.ModMobCategories;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaterBenthicGameTest {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final MobCategory BENTHIC = ModMobCategories.WATER_BENTHIC;
    private static final MobCategory AMBIENT = MobCategory.WATER_AMBIENT;
    private static final Map<ResourceKey<Biome>, Integer> CRAB_WEIGHTS = Map.of(
            Biomes.COLD_OCEAN, 2, Biomes.DEEP_COLD_OCEAN, 4, Biomes.FROZEN_OCEAN, 8, Biomes.DEEP_FROZEN_OCEAN, 8);
    private static final Set<ResourceKey<Biome>> URCHIN_BIOMES = Set.of(Biomes.WARM_OCEAN, Biomes.LUKEWARM_OCEAN,
            Biomes.DEEP_LUKEWARM_OCEAN, Biomes.OCEAN, Biomes.DEEP_OCEAN, Biomes.COLD_OCEAN, Biomes.DEEP_COLD_OCEAN);

    @GameTest(template = TEMPLATE, batch = "water_benthic_registry")
    public static void registersASeparateFriendlyCategoryAndPreservesThePools(GameTestHelper test) {
        var level = test.getLevel();
        var urchin = ModEntityTypes.SEA_URCHIN.get();
        var crab = ModEntityTypes.KING_CRAB.get();
        var encoded = MobCategory.CODEC.encodeStart(JsonOps.INSTANCE, BENTHIC).result().orElseThrow();
        test.assertTrue(BENTHIC.name().equals("AQUATIC_EXPANSION_WATER_BENTHIC")
                        && BENTHIC.getSerializedName().equals("aquatic_expansion:water_benthic")
                        && MobCategory.CODEC.parse(JsonOps.INSTANCE, encoded).result().orElseThrow() == BENTHIC
                        && BENTHIC.getMaxInstancesPerChunk() == 15 && BENTHIC.isFriendly() && !BENTHIC.isPersistent()
                        && BENTHIC.getDespawnDistance() == AMBIENT.getDespawnDistance()
                        && BENTHIC.getNoDespawnDistance() == AMBIENT.getNoDespawnDistance(),
                "Incorrect benthic enum registration");
        test.assertTrue(urchin.getCategory() == BENTHIC && crab.getCategory() == BENTHIC
                        && AMBIENT.getMaxInstancesPerChunk() == 50
                        && ModEntityTypes.MACKEREL.get().getCategory() == AMBIENT
                        && ModEntityTypes.SKIPJACK_TUNA.get().getCategory() == AMBIENT
                        && ModEntityTypes.FLASHLIGHT_FISH.get().getCategory() == AMBIENT,
                "Unexpected changes to entity categories or to the ambient budget");
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (var biome : biomes.holders().toList()) {
            var settings = biome.value().getMobSettings();
            int crabWeight = CRAB_WEIGHTS.getOrDefault(biome.key(), 0);
            int urchinWeight = URCHIN_BIOMES.contains(biome.key()) ? 12 : 0;
            for (var category : MobCategory.values()) {
                var pool = settings.getMobs(category).unwrap();
                assertEntry(test, pool, crab, category == BENTHIC ? crabWeight : 0, 1, 2);
                assertEntry(test, pool, urchin, category == BENTHIC ? urchinWeight : 0, 4, 8);
            }
        }
        var cold = biomes.getOrThrow(Biomes.COLD_OCEAN).getMobSettings().getMobs(BENTHIC);
        var random = RandomSource.create(3737);
        int crabs = 0;
        for (int roll = 0; roll < 1000; roll++) {
            if (cold.getRandom(random).orElseThrow().type == crab) {
                crabs++;
            }
        }
        test.assertTrue(crabs >= 48 && crabs <= 108, "Cold-ocean benthic weighted draws were not close to 2 of 26");
        LogUtils.getLogger().info("BENTHIC-QA cold-ocean weighted draws king_crab={} other_benthic={}", crabs, 1000 - crabs);
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "water_benthic_reloads")
    public static void savedEntityIdsAndPersistentBucketDataStillLoad(GameTestHelper test) {
        var level = test.getLevel();
        for (var type : List.of(ModEntityTypes.SEA_URCHIN.get(), ModEntityTypes.KING_CRAB.get())) {
            var original = type.create(level);
            original.setHealth(2);
            original.setCustomName(Component.literal("Previous occupant"));
            original.setFromBucket(true);
            var data = new CompoundTag();
            test.assertTrue(original.save(data), "Could not save " + type);
            var loaded = (AbstractBucketableMarineFish) EntityType.loadEntityRecursive(data, level, entity -> entity);
            test.assertTrue(loaded != null && loaded.getUUID().equals(original.getUUID())
                            && loaded.getType() == type && loaded.getType().getCategory() == BENTHIC
                            && loaded.getHealth() == 2 && loaded.fromBucket() && loaded.requiresCustomPersistence()
                            && original.getCustomName().equals(loaded.getCustomName()),
                    "Previous entity NBT did not survive reload for " + type);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "water_benthic_natural_spawn", timeoutTicks = 200)
    public static void actualNaturalLoopRespectsBothIndependentBudgetsInPeaceful(GameTestHelper test) {
        var level = test.getLevel();
        var chunk = level.getChunkAt(test.absolutePos(BlockPos.ZERO).offset(192, 0, 0));
        var pos = chunk.getPos();
        // A newly loaded terrain chunk may not have a queryable entity section yet.
        boolean added = level.setChunkForced(pos.x, pos.z, true);
        test.runAfterDelay(20, () -> {
            try {
                verifySpawnBudgets(test, chunk);
            } finally {
                if (added) level.setChunkForced(pos.x, pos.z, false);
            }
        });
    }

    private static void verifySpawnBudgets(GameTestHelper test, LevelChunk chunk) {
        var level = test.getLevel();
        var server = level.getServer();
        var difficulty = level.getDifficulty();
        var origin = chunk.getPos().getMiddleBlockPosition(51);
        var min = origin.offset(-8, -75, -8);
        var max = origin.offset(7, 10, 7);
        var undo = new ArrayList<Runnable>();
        var zone = new AABB(origin).inflate(39, 120, 39);
        var preexisting = Set.copyOf(level.getEntitiesOfClass(Mob.class, zone));
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "BenthicCapTest"));
        player.moveTo(origin.getX() + 36.5, origin.getY(), origin.getZ() + 0.5, 0, 0);
        level.addNewPlayer(player);
        try {
            server.setDifficulty(Difficulty.PEACEFUL, true);
            for (var pos : BlockPos.betweenClosed(min, max)) {
                level.setBlock(pos, (Math.floorMod(pos.getY(), 3) == 2 ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 2);
            }
            for (var fixture : List.of(Biomes.WARM_OCEAN, Biomes.FROZEN_OCEAN)) {
                TestBiomes.setRegion(level, min, max, fixture, undo);
                var edge = origin.offset(5, 3, -8);
                test.assertTrue(level.getBiome(edge).is(fixture), "Unexpected biome at shelf edge " + edge);
                var type = fixture == Biomes.WARM_OCEAN ? ModEntityTypes.SEA_URCHIN.get() : ModEntityTypes.KING_CRAB.get();
                var state = state(test, chunk, 289, 50, 14);
                test.assertTrue(!canSpawn(state, AMBIENT, chunk) && canSpawn(state, BENTHIC, chunk)
                                && state.getMobCategoryCounts().getInt(AMBIENT) == 50
                                && state.getMobCategoryCounts().getInt(BENTHIC) == 14,
                        "Ambient saturation also blocked benthic spawning");
                // Observe this synchronous spawn pass directly. Newly inserted mobs can precede
                // the chunk's entity section becoming visible to a spatial query.
                var mobs = new ArrayList<Mob>();
                java.util.function.Consumer<EntityJoinLevelEvent> joined = event -> {
                    if (event.getLevel() == level && event.getEntity() instanceof Mob mob
                            && mob.getType().getCategory() == BENTHIC) mobs.add(mob);
                };
                int passes;
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, EntityJoinLevelEvent.class, joined);
                try {
                    passes = advance(test, chunk, state, BENTHIC, 14);
                } finally {
                    NeoForge.EVENT_BUS.unregister(joined);
                }
                test.assertTrue(state.getMobCategoryCounts().getInt(BENTHIC) == 15
                                && state.getMobCategoryCounts().getInt(AMBIENT) == 50
                                && mobs.size() == 1 && mobs.get(0).isAddedToLevel() && zone.contains(mobs.get(0).position())
                                && (mobs.get(0).getType() == type || mobs.get(0).getType() ==
                                (fixture == Biomes.WARM_OCEAN ? ModEntityTypes.SWIMMING_CRAB.get() : ModEntityTypes.BROWN_CRAB.get()))
                                && level.getBiome(mobs.get(0).blockPosition()).is(fixture)
                                && SeabedNavigation.hasSeabed(level, mobs.get(0).blockPosition()),
                        "Expected one benthic spawn in " + fixture.location() + " after " + passes
                                + " passes, counts=" + state.getMobCategoryCounts() + ", nearby="
                                + mobs.stream().map(mob -> EntityType.getKey(mob.getType()) + " at " + mob.blockPosition()).toList());
                for (int extra = 0; extra < 12; extra++) {
                    NaturalSpawner.spawnForChunk(level, chunk, state, true, false, false);
                }
                test.assertTrue(state.getMobCategoryCounts().getInt(BENTHIC) == 15, "Benthic spawning continued at cap");
                LogUtils.getLogger().info("BENTHIC-QA {} spawnForChunk passes={} benthic=14->15 ambient=50 success=1",
                        fixture.location(), passes);
                mobs.forEach(Mob::discard);
            }

            TestBiomes.setRegion(level, min, max, Biomes.WARM_OCEAN, undo);
            // Ordinary fish require water on both vertical neighbors. The two-block benthic
            // shelves above deliberately exercise a different placement predicate.
            for (var pos : BlockPos.betweenClosed(origin.offset(-8, -2, -8), origin.offset(7, 8, 7))) {
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            }
            var state = state(test, chunk, 289, 49, 15);
            test.assertTrue(canSpawn(state, AMBIENT, chunk) && !canSpawn(state, BENTHIC, chunk),
                    "Benthic saturation also blocked ambient spawning");
            int passes = advance(test, chunk, state, AMBIENT, 49);
            int ambient = state.getMobCategoryCounts().getInt(AMBIENT);
            test.assertTrue(ambient > 49 && state.getMobCategoryCounts().getInt(BENTHIC) == 15,
                    "Natural ambient spawning failed with a full benthic budget");
            LogUtils.getLogger().info("BENTHIC-QA reverse spawnForChunk passes={} ambient=49->{} benthic=15", passes, ambient);

            var localOnly = state(test, chunk, 578, 0, 15);
            var globalOnly = state(test, chunk, 25, 0, 1);
            test.assertTrue(!canSpawn(localOnly, BENTHIC, chunk) && !canSpawn(globalOnly, BENTHIC, chunk),
                    "Benthic cap did not apply independently at the local and scaled global stages");
            for (var type : List.of(ModEntityTypes.SEA_URCHIN.get(), ModEntityTypes.KING_CRAB.get())) {
                test.assertTrue(SpawnPlacements.getPlacementType(type) == SpawnPlacementTypes.IN_WATER
                                && !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, origin.above(),
                                RandomSource.create(1)),
                        "A benthic species accepted midwater without seabed support");
            }
        } finally {
            level.getEntitiesOfClass(Mob.class, zone, mob -> !preexisting.contains(mob)).forEach(Mob::discard);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
            server.setDifficulty(difficulty, true);
        }
        test.succeed();
    }

    private static void assertEntry(GameTestHelper test,
                                    List<SpawnerData> pool,
                                    EntityType<?> type, int weight, int min, int max) {
        var entries = pool.stream().filter(entry -> entry.type == type).toList();
        test.assertTrue(weight == 0 ? entries.isEmpty() : entries.size() == 1
                        && entries.get(0).getWeight().asInt() == weight
                        && entries.get(0).minCount == min && entries.get(0).maxCount == max,
                "Wrong spawn entry for " + type);
    }

    private static NaturalSpawner.SpawnState state(GameTestHelper test, LevelChunk chunk, int chunks,
                                                    int ambient, int benthic) {
        var level = test.getLevel();
        var actors = new ArrayList<Entity>();
        var position = chunk.getPos().getMiddleBlockPosition(51);
        for (var type : List.of(ModEntityTypes.MACKEREL.get(), ModEntityTypes.SEA_URCHIN.get(), ModEntityTypes.KING_CRAB.get())) {
            int count = type == ModEntityTypes.MACKEREL.get() ? ambient
                    : type == ModEntityTypes.SEA_URCHIN.get() ? benthic / 2 : benthic - benthic / 2;
            for (int i = 0; i < count; i++) {
                var mob = type.create(level);
                mob.moveTo(position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
                actors.add(mob);
            }
        }
        return NaturalSpawner.createState(chunks, actors, (key, consumer) -> consumer.accept(chunk),
                new LocalMobCapCalculator(level.getChunkSource().chunkMap));
    }

    private static boolean canSpawn(NaturalSpawner.SpawnState state, MobCategory category, LevelChunk chunk) {
        return ((NaturalSpawnStateAccess) (Object) state).aquaticExpansion$canSpawnForCategory(category, chunk.getPos());
    }

    private static int advance(GameTestHelper test, LevelChunk chunk, NaturalSpawner.SpawnState state,
                               MobCategory category, int initialCount) {
        int passes = 0;
        while (passes < 300 && state.getMobCategoryCounts().getInt(category) == initialCount) {
            NaturalSpawner.spawnForChunk(test.getLevel(), chunk, state, true, false, false);
            passes++;
        }
        return passes;
    }
}
