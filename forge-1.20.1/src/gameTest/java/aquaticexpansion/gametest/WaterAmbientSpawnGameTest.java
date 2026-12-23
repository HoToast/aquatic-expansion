package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.config.WaterAmbientCapConfig;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.profiling.ActiveProfiler;
import net.minecraft.util.profiling.ProfileResults;
import net.minecraft.util.profiling.ProfilerPathEntry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaterAmbientSpawnGameTest {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final MobCategory CATEGORY = MobCategory.WATER_AMBIENT;
    private static final ForgeConfigSpec.BooleanValue CAP_ENABLED =
            WaterAmbientCapConfig.SPEC.getValues().get("enableWaterAmbientCapPatch");
    private static final ForgeConfigSpec.IntValue CAP = WaterAmbientCapConfig.SPEC.getValues().get("waterAmbientCap");
    private static final ForgeConfigSpec.BooleanValue EXTRA_ENABLED =
            WaterAmbientCapConfig.SPEC.getValues().get("enableExtraWaterAmbientSpawnAttempt");
    private static final ForgeConfigSpec.DoubleValue PROBABILITY =
            WaterAmbientCapConfig.SPEC.getValues().get("extraWaterAmbientSpawnAttemptProbability");

    static int defaultCap() {
        return CAP.getDefault();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void waterAmbientExtraPositionUsesAnIndependentConfigAndChance(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(BlockPos.ZERO);
        var chunk = level.getChunk(origin.getX() >> 4, origin.getZ() >> 4);
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "SpawnCapTest"));
        var local = localCap(chunk.getPos(), player, 0);
        var state = spawnState(chunk, local, 289, 0);
        int originalCap = CATEGORY.getMaxInstancesPerChunk();
        double originalProbability = WaterAmbientCapConfig.extraAttemptProbability();
        try (var config = new SpawnConfigScope()) {
            config.apply(false, 50, EXTRA_ENABLED.getDefault(), PROBABILITY.getDefault());
            test.assertTrue(CATEGORY.getMaxInstancesPerChunk() == 20
                    && WaterAmbientCapConfig.extraAttemptProbability() == 0.67, "Extra attempts must be independent of the cap");
            var sampled = profile(level, () -> {
                for (int i = 0; i < 2400; i++) {
                    runPass(level, chunk, state);
                }
            });
            double ratio = (double) sampled.extraAttempts / sampled.baseAttempts;
            LOGGER.info("WATER_AMBIENT defaults: {} base positions and {} extra positions ({}x)",
                    sampled.baseAttempts, sampled.extraAttempts, 1.0 + ratio);
            test.assertTrue(sampled.baseAttempts > 2100 && ratio > 0.62 && ratio < 0.72,
                    "Extra positions must occur at about 67% of ordinary positions");
            test.assertTrue(sampled.baseSpawns == 0 && sampled.extraSpawns == 0,
                    "No fish can spawn without an eligible nearby player");

            config.apply(true, 50, false, 1);
            var disabled = profile(level, () -> runPass(level, chunk, state));
            int disabledCap = CATEGORY.getMaxInstancesPerChunk();
            LOGGER.info("WATER_AMBIENT extra switch off: cap {}, extra probability {}, extra positions {}",
                    disabledCap, WaterAmbientCapConfig.extraAttemptProbability(), disabled.extraAttempts);
            test.assertTrue(disabledCap == 50, "Turning off extra attempts changed the enabled cap to " + disabledCap);
            test.assertTrue(WaterAmbientCapConfig.extraAttemptProbability() == 0 && disabled.extraAttempts == 0,
                    "Turning off extra attempts still added a spawn position");
            config.apply(true, 50, true, 0);
            var zero = profile(level, () -> runPass(level, chunk, state));
            test.assertTrue(zero.extraAttempts == 0, "Zero probability still added a spawn position");
        }
        LOGGER.info("WATER_AMBIENT restored: cap {}, extra probability {}",
                CATEGORY.getMaxInstancesPerChunk(), WaterAmbientCapConfig.extraAttemptProbability());
        test.assertTrue(CATEGORY.getMaxInstancesPerChunk() == originalCap
                        && WaterAmbientCapConfig.extraAttemptProbability() == originalProbability,
                "The water spawn configuration was not restored");
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void waterAmbientExtraPositionSharesActualGlobalAndLocalCounts(GameTestHelper test) {
        var level = test.getLevel();
        var chunk = level.getChunk(12, 12);
        var pos = chunk.getPos();
        int sea = level.getSeaLevel();
        // The real spawn pipeline can broadcast to the test player while it is in the level player list.
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SpawnCountTest"));
        player.setPos(pos.getMinBlockX() + 46.0, sea - 6, pos.getMinBlockZ() + 8.0);
        var warm = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.WARM_OCEAN);
        var deepCold = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.DEEP_COLD_OCEAN);
        var observer = new ObserveNaturalFish(level);
        MinecraftForge.EVENT_BUS.register(observer);
        try (var config = new SpawnConfigScope()) {
            config.apply(true, 50, true, 1);
            fillOcean(level, chunk, warm);
            level.players().add(player);
            var local = localCap(pos, player, 0);
            var globalNearCap = spawnState(chunk, local, 289, 49);
            var global = profile(level, () -> {
                for (int i = 0; i < 700; i++) {
                    runPass(level, chunk, globalNearCap);
                }
            });
            LOGGER.info("WATER_AMBIENT warm ocean, one global slot: {}, total global {}, entities inserted {}",
                    global, globalNearCap.getMobCategoryCounts().getInt(CATEGORY), observer.liveCount());
            test.assertTrue(globalNearCap.getMobCategoryCounts().getInt(CATEGORY) == 50
                            && global.baseSpawns + global.extraSpawns == 1 && observer.liveCount() == 1,
                    "Only one actual entity should use the remaining global cap slot");
            test.assertTrue(profile(level, () -> runPass(level, chunk, globalNearCap)).baseAttempts == 0,
                    "An exhausted global cap must stop another pass");
            observer.clear();

            fillOcean(level, chunk, deepCold);
            local = localCap(pos, player, 49);
            var localNearCap = spawnState(chunk, local, 578, 0);
            var localSample = profile(level, () -> {
                for (int i = 0; i < 700; i++) {
                    runPass(level, chunk, localNearCap);
                }
            });
            LOGGER.info("WATER_AMBIENT deep cold ocean, one local slot: {}, total global {}, entities inserted {}",
                    localSample, localNearCap.getMobCategoryCounts().getInt(CATEGORY), observer.liveCount());
            test.assertTrue(!local.canSpawn(CATEGORY, pos) && localNearCap.getMobCategoryCounts().getInt(CATEGORY) == 1
                            && localSample.baseSpawns + localSample.extraSpawns == 1
                            && observer.liveCount() == 1,
                    "A real spawn must use the last player-local slot and also increment the global count");
            test.assertTrue(profile(level, () -> runPass(level, chunk, localNearCap)).extraAttempts == 0,
                    "An exhausted player-local cap must stop added positions");
            observer.clear();

            // One large pack can consume the entire cap before the other position succeeds.
            // Check every population, and require both paths to contribute to the same population.
            int sharedSamples = 0;
            for (int sample = 0; sample < 8; sample++) {
                var belowCaps = spawnState(chunk, localCap(pos, player, 0), 578, 0);
                var open = profile(level, () -> {
                    for (int i = 0; i < 120; i++) {
                        runPass(level, chunk, belowCaps);
                    }
                });
                int counted = belowCaps.getMobCategoryCounts().getInt(CATEGORY);
                long inserted = observer.liveCount();
                LOGGER.info("WATER_AMBIENT deep cold ocean, sample {}: {}, total global {}, entities inserted {}",
                        sample, open, counted, inserted);
                test.assertTrue(counted == open.baseSpawns + open.extraSpawns && inserted == counted && counted <= 50,
                        "Every inserted fish must count exactly once and respect the local cap in sample " + sample);
                if (open.extraSpawns > 0 && open.baseSpawns > 0) {
                    sharedSamples++;
                }
                observer.clear();
            }
            test.assertTrue(sharedSamples > 0, "Both positions must insert and count fish through the vanilla pipeline");

            var canceledState = spawnState(chunk, localCap(pos, player, 0), 289, 0);
            var canceller = new CancelNaturalFish(level);
            MinecraftForge.EVENT_BUS.register(canceller);
            try {
                var canceled = profile(level, () -> {
                    for (int i = 0; i < 120; i++) {
                        runPass(level, chunk, canceledState);
                    }
                });
                test.assertTrue(canceller.rejections > 0 && canceled.extraAttempts > 0
                                && canceled.baseSpawns + canceled.extraSpawns == 0
                                && canceledState.getMobCategoryCounts().getInt(CATEGORY) == 0
                                && observer.liveCount() == 0,
                        "A Forge-canceled spawn must leave both counts untouched");
            } finally {
                MinecraftForge.EVENT_BUS.unregister(canceller);
            }
        } finally {
            level.players().remove(player);
            MinecraftForge.EVENT_BUS.unregister(observer);
            observer.clear();
        }
        test.succeed();
    }

    private static void fillOcean(ServerLevel level, LevelChunk chunk, Holder<Biome> biome) {
        var pos = chunk.getPos();
        int sea = level.getSeaLevel();
        for (BlockPos block : BlockPos.betweenClosed(new BlockPos(pos.getMinBlockX(), sea - 12, pos.getMinBlockZ()),
                new BlockPos(pos.getMaxBlockX(), sea - 1, pos.getMaxBlockZ()))) {
            level.setBlock(block, block.getY() == sea - 12 ? Blocks.STONE.defaultBlockState()
                    : Blocks.WATER.defaultBlockState(), 2);
        }
        for (var section : chunk.getSections()) {
            var biomes = (PalettedContainer<Holder<Biome>>) section.getBiomes();
            for (int x = 0; x < 4; x++) {
                for (int y = 0; y < 4; y++) {
                    for (int z = 0; z < 4; z++) {
                        biomes.set(x, y, z, biome);
                    }
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static LocalMobCapCalculator localCap(ChunkPos pos, ServerPlayer player, int used) {
        // Only the nearby-player lookup is seeded. Vanilla still maintains and checks the per-player counts.
        var local = new LocalMobCapCalculator(null);
        try {
            var neighbors = (Long2ObjectMap<List<ServerPlayer>>)
                    field(LocalMobCapCalculator.class, "playersNearChunk").get(local);
            neighbors.putIfAbsent(ChunkPos.asLong(0, 0), List.of());
            for (int x = pos.x - 1; x <= pos.x + 1; x++) {
                for (int z = pos.z - 1; z <= pos.z + 1; z++) {
                    neighbors.put(ChunkPos.asLong(x, z), List.of(player));
                }
            }
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
        for (int i = 0; i < used; i++) {
            local.addMob(pos, CATEGORY);
        }
        return local;
    }

    private static NaturalSpawner.SpawnState spawnState(LevelChunk chunk, LocalMobCapCalculator local,
                                                         int eligibleChunks, int used) {
        List<Entity> fish = new ArrayList<>();
        for (int i = 0; i < used; i++) {
            fish.add(EntityType.COD.create(chunk.getLevel()));
        }
        return NaturalSpawner.createState(eligibleChunks, fish, (id, consumer) -> consumer.accept(chunk), local);
    }

    private static void runPass(ServerLevel level, LevelChunk chunk, NaturalSpawner.SpawnState state) {
        NaturalSpawner.spawnForChunk(level, chunk, state, true, false, false);
    }

    private static SpawnSample profile(ServerLevel level, Runnable action) {
        var server = level.getServer();
        var profiler = new ActiveProfiler(Util::getNanos, server::getTickCount, false);
        try {
            Field profilerField = field(MinecraftServer.class, "profiler");
            var previous = profilerField.get(server);
            profilerField.set(server, profiler);
            profiler.startTick();
            try {
                action.run();
            } finally {
                profiler.endTick();
                profilerField.set(server, previous);
            }
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
        ProfilerPathEntry entry = profiler.getEntry("root" + ProfileResults.PATH_SEPARATOR + "spawner");
        return new SpawnSample(count(entry, "base_attempt"), count(entry, "base_spawn"),
                count(entry, "extra_attempt"), count(entry, "extra_spawn"));
    }

    private static long count(ProfilerPathEntry entry, String suffix) {
        return entry == null ? 0 : entry.getCounters().getLong("aquatic_expansion.water_ambient." + suffix);
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    public static final class ObserveNaturalFish {
        private final ServerLevel level;
        private final List<Entity> joins = new ArrayList<>();

        ObserveNaturalFish(ServerLevel level) {
            this.level = level;
        }

        @SubscribeEvent
        public void onJoin(EntityJoinLevelEvent event) {
            Entity entity = event.getEntity();
            // Natural packs can walk out of the origin chunk while this synchronous test runs.
            if (event.getLevel() == level && !event.loadedFromDisk() && entity.getType().getCategory() == CATEGORY) {
                joins.add(entity);
            }
        }

        long liveCount() {
            return joins.stream().filter(Entity::isAddedToWorld).count();
        }

        void clear() {
            joins.stream().filter(Entity::isAddedToWorld).forEach(Entity::discard);
            joins.clear();
        }
    }

    public static final class CancelNaturalFish {
        private final ServerLevel level;
        private int rejections;

        CancelNaturalFish(ServerLevel level) {
            this.level = level;
        }

        @SubscribeEvent
        public void onJoin(EntityJoinLevelEvent event) {
            Entity entity = event.getEntity();
            if (event.getLevel() == level && !event.loadedFromDisk() && entity.getType().getCategory() == CATEGORY) {
                rejections++;
                event.setCanceled(true);
            }
        }
    }

    private record SpawnSample(long baseAttempts, long baseSpawns, long extraAttempts, long extraSpawns) {
    }

    static final class SpawnConfigScope implements AutoCloseable {
        private final ModConfig config =
                ConfigTracker.INSTANCE.fileMap().get(AquaticExpansion.MOD_ID + "-server.toml");
        private final CommentedConfig original = config.getConfigData();
        private final CommentedConfig overrides = CommentedConfig.inMemory();

        SpawnConfigScope() {
            // The actual file config autosaves each setter, which can race its own reload watcher.
            overrides.putAll(original);
            overrides.putAllComments(original);
        }

        void apply(boolean capEnabled, int cap, boolean extraEnabled, double probability) {
            overrides.set(EXTRA_ENABLED.getPath(), extraEnabled);
            overrides.set(PROBABILITY.getPath(), probability);
            setCap(capEnabled, cap);
        }

        void setCap(boolean enabled, int cap) {
            overrides.set(CAP_ENABLED.getPath(), enabled);
            overrides.set(CAP.getPath(), cap);
            reload(overrides);
        }

        @Override
        public void close() {
            reload(original);
        }

        private void reload(CommentedConfig data) {
            WaterAmbientCapConfig.SPEC.acceptConfig(data);
            WaterAmbientCapConfig.onConfigChanged(new ModConfigEvent.Reloading(config));
        }
    }
}
