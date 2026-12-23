package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PelagicWorldgenGameTest {
    private static final int STEP = 32;
    private static final int SIDE = 65;
    private static final int[] HEIGHTS = {20, 0, -1, -20};

    @GameTest(template = "sea_platinum_test", batch = "pelagic_worldgen")
    public static void reportedBasinAndLegacyPalette(GameTestHelper helper) {
        var level = helper.getLevel();
        var source = normalSource(level, -2561205446787893168L, true);
        var region = ((PelagicBiomes.Source) source).aquaticExpansion$region();
        var sampler = level.getChunkSource().randomState().sampler();
        int x = 2100, z = 2320;
        int qx = QuartPos.fromBlock(x), qz = QuartPos.fromBlock(z);
        helper.assertTrue(sample(source, sampler, x, 0, z).is(PelagicBiomes.PELAGIC_OCEAN)
                        && sample(source, sampler, x, -1, z).is(PelagicBiomes.MIDNIGHT_ZONE),
                "The carved basin must resolve both vertical layers at the reported seed and coordinates");

        var chunk = new LevelChunk(level, new ChunkPos(new BlockPos(x, 0, z)));
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var nativeOcean = biomes.getHolderOrThrow(Biomes.DEEP_OCEAN);
        var other = biomes.getHolderOrThrow(Biomes.MUSHROOM_FIELDS);
        chunk.fillBiomesFromNoise((bx, by, bz, climate) -> by == -2 ? other : nativeOcean, sampler);
        for (int offset : new int[]{0, 3}) {
            PelagicBiomeRecovery.recoverPalette(chunk, region, level);
            helper.assertTrue(chunk.getNoiseBiome(qx, 0, qz) == nativeOcean,
                    "The seed or a single matching block cannot authorize rewriting an old palette");
            int bx = x + offset, bz = z + offset, bed = region.terrain().column(bx, bz).basin();
            chunk.getSection(chunk.getSectionIndex(bed)).setBlockState(bx & 15, bed & 15, bz & 15, Blocks.MUD.defaultBlockState());
            chunk.getSection(chunk.getSectionIndex(bed + 1)).setBlockState(bx & 15, (bed + 1) & 15, bz & 15, Blocks.WATER.defaultBlockState());
        }
        PelagicBiomeRecovery.recoverPalette(chunk, region, level);
        helper.assertTrue(chunk.getNoiseBiome(qx, 0, qz).is(PelagicBiomes.PELAGIC_OCEAN)
                        && chunk.getNoiseBiome(qx, -1, qz).is(PelagicBiomes.MIDNIGHT_ZONE)
                        && chunk.getNoiseBiome(qx, -2, qz) == other,
                "Recover the two ocean layers and preserve unrelated saved biome cells");
        helper.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "pelagic_worldgen")
    public static void ordinaryOverworldAcrossSeeds(GameTestHelper helper) {
        for (var dimension : List.of(Level.NETHER, Level.END)) {
            var level = helper.getLevel().getServer().getLevel(dimension);
            helper.assertTrue(level != null && level.getChunkSource().getGenerator().getBiomeSource()
                    .possibleBiomes().stream().noneMatch(PelagicBiomes::isLayer), "Unexpected layer in " + dimension);
        }
        for (long seed : new long[]{42, 20261129, -8675309}) {
            var level = helper.getLevel();
            var source = normalSource(level, seed, true);
            var vanilla = normalSource(level, seed, false);
            var registries = level.registryAccess();
            var settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
            var state = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), seed);
            checkRegionRoll(helper, seed, ((PelagicBiomes.Source) source).aquaticExpansion$region());
            var sampler = state.sampler();
            var upper = source.findClosestBiome3d(new BlockPos(0, 64, 0), 24576, 128, 64,
                    b -> b.is(PelagicBiomes.PELAGIC_OCEAN), sampler, level);
            helper.assertTrue(upper != null, "No searchable remote ocean for seed " + seed);
            BlockPos point = upper.getFirst();
            PelagicTerrainChecks.verify(helper, seed, point, ((PelagicBiomes.Source) source).aquaticExpansion$region().terrain(),
                    state, new NoiseBasedChunkGenerator(source, settings), new NoiseBasedChunkGenerator(vanilla, settings));
            var lower = source.findClosestBiome3d(point, 128, 32, 64, b -> b.is(PelagicBiomes.MIDNIGHT_ZONE), sampler, level);
            helper.assertTrue(lower != null && lower.getFirst().equals(point.atY(-1)), "Locate missed the layer from Y=64");
            helper.assertTrue(!upper.getSecond().value().getMobSettings().getMobs(MobCategory.WATER_AMBIENT).isEmpty(),
                    "Missing pelagic fish");
            for (MobCategory category : MobCategory.values()) {
                var spawns = lower.getSecond().value().getMobSettings().getMobs(category).unwrap();
                if (category == MobCategory.WATER_AMBIENT) {
                    helper.assertTrue(spawns.size() == 6
                                    && spawns.stream().anyMatch(entry -> entry.type == ModEntityTypes.FLASHLIGHT_FISH.get())
                                    && spawns.stream().anyMatch(entry -> entry.type == ModEntityTypes.ANGLERFISH.get())
                                    && spawns.stream().anyMatch(entry -> entry.type == ModEntityTypes.GIANT_GROUPER.get())
                                    && spawns.stream().anyMatch(entry -> entry.type == ModEntityTypes.COELACANTH.get())
                                    && spawns.stream().anyMatch(entry -> entry.type == ModEntityTypes.SLEEPER_SHARK.get())
                                    && spawns.stream().anyMatch(entry -> entry.type == ModEntityTypes.CHIMAERA.get()
                                            && entry.getWeight().asInt() == 3 && entry.minCount == 1 && entry.maxCount == 2),
                            "Unexpected midnight water ambient pool");
                } else if (category == MobCategory.WATER_CREATURE) {
                    helper.assertTrue(spawns.size() == 2
                                    && spawns.stream().anyMatch(entry -> entry.type == ModEntityTypes.IMMORTAL_JELLYFISH.get()
                                            && entry.getWeight().asInt() == 5 && entry.minCount == 2 && entry.maxCount == 5)
                                    && spawns.stream().anyMatch(entry -> entry.type == ModEntityTypes.GIANT_PHANTOM_JELLYFISH.get()
                                            && entry.getWeight().asInt() == 1 && entry.minCount == 1 && entry.maxCount == 1),
                            "Unexpected midnight jellyfish pool");
                } else if (category == MobCategory.MONSTER) {
                    helper.assertTrue(spawns.size() == 2 && spawns.stream().anyMatch(entry ->
                                    entry.type == ModEntityTypes.SEA_DRAKE.get() && entry.getWeight().asInt() == 3
                                            && entry.minCount == 1 && entry.maxCount == 1)
                                    && spawns.stream().anyMatch(entry -> entry.type == ModEntityTypes.SKELETON_FISH.get()
                                            && entry.getWeight().asInt() == 6 && entry.minCount == 1 && entry.maxCount == 3),
                            "Unexpected midnight monster pool");
                } else {
                    helper.assertTrue(spawns.isEmpty(), "Unexpected midnight spawns in " + category);
                }
            }
            survey(helper, seed, point, source, vanilla, sampler);
            BlockPos edge = point;
            while (sample(source, sampler, edge.getX(), 64, edge.getZ()).is(PelagicBiomes.PELAGIC_OCEAN)) {
                edge = edge.east(4);
                helper.assertTrue(edge.getX() - point.getX() <= 8192, "No eastern deep-ocean rim");
            }
            var rim = sample(source, sampler, edge.getX(), 64, edge.getZ());
            helper.assertTrue(PelagicBiomes.isVanillaDeepOcean(rim),
                    "First exterior quart must be an allowed vanilla deep ocean at " + edge);
            LogUtils.getLogger().info("Pelagic rim seed={} first exterior={} biome={}", seed, edge, rim.unwrapKey().orElseThrow().location());
            checkPalettes(helper, seed, edge, source, sampler);
        }
        helper.succeed();
    }

    private static void checkRegionRoll(GameTestHelper helper, long seed, PelagicRegion region) {
        int accepted = 0;
        for (int x = -64; x < 64; x++) {
            for (int z = -64; z < 64; z++) {
                boolean pass = region.passesRegionRoll(x, z);
                helper.assertTrue(pass == region.passesRegionRoll(x, z), "Inconsistent pelagic region roll");
                if (pass) accepted++;
            }
        }
        double rate = accepted / (128.0 * 128);
        LogUtils.getLogger().info("Pelagic region roll seed={} accepted={}/16384", seed, accepted);
        helper.assertTrue(rate > 0.78 && rate < 0.82, "Unexpected pelagic pass rate for seed " + seed);
    }

    static MultiNoiseBiomeSource normalSource(ServerLevel level, long seed, boolean bind) {
        var registries = level.registryAccess();
        var preset = registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
        var source = MultiNoiseBiomeSource.createFromPreset(preset);
        if (bind) {
            var settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
            PelagicBiomes.bindOverworld(new NoiseBasedChunkGenerator(source, settings), registries, seed);
        }
        return source;
    }

    private static Holder<Biome> sample(MultiNoiseBiomeSource source, Climate.Sampler sampler, int x, int y, int z) {
        return source.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), sampler);
    }

    private static void survey(GameTestHelper helper, long seed, BlockPos center, MultiNoiseBiomeSource source,
            MultiNoiseBiomeSource vanilla, Climate.Sampler sampler) {
        int startX = center.getX() - (SIDE / 2) * STEP;
        int startZ = center.getZ() - (SIDE / 2) * STEP;
        // Independent surface-biome raster, offset from both the survey and the production probes.
        // The halo includes every possible land sample within 1024 blocks of any surveyed column.
        var protectedCoast = new CoastalIslands((qx, qz) ->
                !vanilla.getNoiseBiome(qx, QuartPos.fromBlock(64), qz, sampler).is(BiomeTags.IS_OCEAN));
        var land = new ArrayList<ColumnPos>();
        for (int x = startX - 1056 + 12; x <= startX + (SIDE - 1) * STEP + 1056; x += STEP) {
            for (int z = startZ - 1056 + 20; z <= startZ + (SIDE - 1) * STEP + 1056; z += STEP) {
                if (!sample(vanilla, sampler, x, 64, z).is(BiomeTags.IS_OCEAN)
                        && protectedCoast.isMainland(QuartPos.fromBlock(x), QuartPos.fromBlock(z))) {
                    land.add(new ColumnPos(x, z));
                }
            }
        }
        BitSet inside = new BitSet(SIDE * SIDE);
        int far = 0;
        int closestSq = Integer.MAX_VALUE;
        for (int i = 0; i < SIDE * SIDE; i++) {
            int x = startX + i % SIDE * STEP;
            int z = startZ + i / SIDE * STEP;
            var surface = sample(source, sampler, x, 64, z);
            var original = sample(vanilla, sampler, x, 64, z);
            boolean upper = surface.is(PelagicBiomes.PELAGIC_OCEAN);
            for (int y : HEIGHTS) {
                var actual = sample(source, sampler, x, y, z);
                helper.assertTrue(actual.is(y < 0 ? PelagicBiomes.MIDNIGHT_ZONE : PelagicBiomes.PELAGIC_OCEAN) == upper
                        && PelagicBiomes.isLayer(actual) == upper, "Unpaired column at " + new BlockPos(x, y, z));
            }
            if (!upper) {
                helper.assertTrue(surface == original, "Changed exterior surface at " + x + ", " + z);
                continue;
            }
            helper.assertTrue(PelagicBiomes.isVanillaDeepOcean(original), "Replaced a non-deep-ocean column");
            inside.set(i);
            int nearestSq = Integer.MAX_VALUE;
            for (ColumnPos coast : land) {
                int dx = x - coast.x();
                int dz = z - coast.z();
                nearestSq = Math.min(nearestSq, dx * dx + dz * dz);
            }
            closestSq = Math.min(closestSq, nearestSq);
            if (nearestSq >= PelagicRegion.OFFSHORE_DISTANCE_BLOCKS * PelagicRegion.OFFSHORE_DISTANCE_BLOCKS) far++;
        }
        int count = inside.cardinality();
        int components = 0, largest = 0, tinyInterior = 0;
        var pending = new ArrayDeque<Integer>();
        while (!inside.isEmpty()) {
            int first = inside.nextSetBit(0);
            pending.add(first);
            inside.clear(first);
            int size = 0;
            boolean clipped = false;
            while (!pending.isEmpty()) {
                int index = pending.removeFirst();
                size++;
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    int x = index % SIDE + direction.getStepX();
                    int z = index / SIDE + direction.getStepZ();
                    if (x < 0 || x >= SIDE || z < 0 || z >= SIDE) {
                        clipped = true;
                    } else if (inside.get(x + z * SIDE)) {
                        inside.clear(x + z * SIDE);
                        pending.add(x + z * SIDE);
                    }
                }
            }
            components++;
            largest = Math.max(largest, size);
            if (!clipped && size <= 2) tinyInterior++;
        }
        LogUtils.getLogger().info("Pelagic survey seed={} center={} paired={}/{} offshore256={} nearestSample={} components={} largest={} tinyInterior={}",
                seed, center, count, SIDE * SIDE, far, (int) Math.sqrt(closestSq), components, largest, tinyInterior);
        helper.assertTrue(count > 0 && far == count && largest >= 16 && tinyInterior == 0,
                "Remote-ocean clearance or continuity regression for seed " + seed);
    }

    private static void checkPalettes(GameTestHelper helper, long seed, BlockPos edge, MultiNoiseBiomeSource source,
            Climate.Sampler sampler) {
        var level = helper.getLevel();
        var second = normalSource(level, seed, true);
        Map<ChunkPos, ProtoChunk> forward = new HashMap<>(), reverse = new HashMap<>();
        var positions = ChunkPos.rangeClosed(new ChunkPos(edge), 2).toList();
        for (int i = 0; i < positions.size(); i++) {
            var a = positions.get(i);
            var b = positions.get(positions.size() - 1 - i);
            forward.put(a, palette(level, a, source, sampler));
            reverse.put(b, palette(level, b, second, sampler));
        }
        var manager = new BiomeManager((x, y, z) -> forward.get(new ChunkPos(QuartPos.toSection(x), QuartPos.toSection(z)))
                .getNoiseBiome(x, y, z), BiomeManager.obfuscateSeed(seed));
        for (int x = edge.getX() - 16; x <= edge.getX() + 16; x++) {
            for (int z = edge.getZ() - 16; z <= edge.getZ() + 16; z++) {
                boolean inside = sample(source, sampler, x, 64, z).is(PelagicBiomes.PELAGIC_OCEAN);
                for (int y : HEIGHTS) {
                    var pos = new BlockPos(x, y, z);
                    var raw = manager.getNoiseBiomeAtPosition(pos);
                    var other = reverse.get(new ChunkPos(pos)).getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z));
                    var block = manager.getBiome(pos);
                    helper.assertTrue(raw == other && PelagicBiomes.isLayer(raw) == inside && PelagicBiomes.isLayer(block) == inside
                            && (!inside || (raw == block && raw.is(y < 0 ? PelagicBiomes.MIDNIGHT_ZONE : PelagicBiomes.PELAGIC_OCEAN))),
                            "Palette, block lookup or generation order mismatch at " + pos);
                }
            }
        }
    }

    private static ProtoChunk palette(ServerLevel level, ChunkPos pos, MultiNoiseBiomeSource source, Climate.Sampler sampler) {
        var chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level, level.registryAccess().registryOrThrow(Registries.BIOME), null);
        chunk.fillBiomesFromNoise(source, sampler);
        chunk.setPersistedStatus(ChunkStatus.BIOMES);
        return chunk;
    }
}
