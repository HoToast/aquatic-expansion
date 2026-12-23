package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/** One continuous sea floor for both noise filling and generator height/column queries. */
public final class PelagicTerrain {
    public static final int CORE_FLOOR = -40;
    public static final int LOWEST_FLOOR = -48;
    public static final int SLOPE_RADIUS = 40; // kernel support on each side of the biome edge, in blocks
    private static final int TILE = 64, STEP = 8, NODES = TILE / STEP + 1;
    private static final int REFERENCE_STEP = 16, REFERENCES = TILE / REFERENCE_STEP + 1;
    private static final int DEEP_HALO = 32, QUART = QuartPos.toBlock(1);
    private static final int DEEP_SIDE = (TILE + 2 * DEEP_HALO) / QUART + 1;
    private static final Tile EMPTY = new Tile(null, null);

    private final PelagicRegion region;
    final MidnightRelief landforms;
    private final SimplexNoise relief, detail, pockets, slope, sediment;
    private final RandomState state;
    private final NoiseBasedChunkGenerator original;
    private final LevelHeightAccessor height;
    private final LoadingCache<Long, Integer> reference = CacheBuilder.newBuilder().maximumSize(8192)
            .build(CacheLoader.from(this::originalFloor));
    private final LoadingCache<Long, Tile> tiles = CacheBuilder.newBuilder().maximumSize(1024)
            .build(CacheLoader.from(this::buildTile));

    PelagicTerrain(PelagicRegion region, RandomState state, Holder<NoiseGeneratorSettings> settings, Holder<Biome> ocean) {
        this.region = region;
        this.state = state;
        // A fixed source cannot acquire a PelagicRegion. This reference query reads only original noise and aquifers.
        this.original = new NoiseBasedChunkGenerator(new FixedBiomeSource(ocean), settings);
        var noise = settings.value().noiseSettings();
        this.height = LevelHeightAccessor.create(noise.minY(), noise.height());
        var random = state.getOrCreateRandomFactory(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "pelagic_seabed"));
        this.landforms = new MidnightRelief(random);
        this.relief = new SimplexNoise(random.fromHashOf("relief"));
        this.detail = new SimplexNoise(random.fromHashOf("detail"));
        this.pockets = new SimplexNoise(random.fromHashOf("pockets"));
        this.slope = new SimplexNoise(random.fromHashOf("slope"));
        this.sediment = new SimplexNoise(random.fromHashOf("sediment"));
    }

    private int originalFloor(long pos) {
        return original.getBaseHeight(ColumnPos.getX(pos), ColumnPos.getZ(pos), Heightmap.Types.OCEAN_FLOOR_WG, height, state) - 1;
    }

    int originalFloor(int x, int z) {
        return reference.getUnchecked(ColumnPos.asLong(x, z));
    }

    private Tile tile(int x, int z) {
        return tiles.getUnchecked(ColumnPos.asLong(Math.floorDiv(x, TILE), Math.floorDiv(z, TILE)));
    }

    private Tile buildTile(long key) {
        int x = ColumnPos.getX(key) * TILE, z = ColumnPos.getZ(key) * TILE;
        if (!region.overlapsCandidate(x - SLOPE_RADIUS, z - SLOPE_RADIUS, x + TILE + SLOPE_RADIUS, z + TILE + SLOPE_RADIUS)) {
            return EMPTY;
        }
        int radius = SLOPE_RADIUS / STEP, side = NODES + 2 * radius;
        boolean[] footprint = new boolean[side * side];
        boolean anyInside = false;
        for (int j = 0; j < side; j++) {
            for (int i = 0; i < side; i++) {
                boolean inside = region.contains(QuartPos.fromBlock(x + (i - radius) * STEP),
                        QuartPos.fromBlock(z + (j - radius) * STEP));
                footprint[j * side + i] = inside;
                anyInside |= inside;
            }
        }
        if (!anyInside) return EMPTY;

        // Shared quart-resolution clearance for all 81 vertices. A single shallow quart cannot disappear
        // between terrain samples or acquire an interpolated shelf in its block column.
        boolean[] deep = new boolean[DEEP_SIDE * DEEP_SIDE];
        for (int j = 0; j < DEEP_SIDE; j++) {
            for (int i = 0; i < DEEP_SIDE; i++) {
                deep[j * DEEP_SIDE + i] = region.deepAt(x - DEEP_HALO + i * QUART, z - DEEP_HALO + j * QUART);
            }
        }
        double[] weights = new double[NODES * NODES];
        boolean any = false, coreOnly = true;
        for (int j = 0; j < NODES; j++) {
            for (int i = 0; i < NODES; i++) {
                int occupied = 0, total = 0;
                for (int dz = -radius; dz <= radius; dz++) {
                    for (int dx = -radius; dx <= radius; dx++) {
                        if (dx * dx + dz * dz <= radius * radius) {
                            total++;
                            if (footprint[(j + radius + dz) * side + i + radius + dx]) occupied++;
                        }
                    }
                }
                double w = (double) occupied / total;
                if (w > 0) {
                    int px = x + i * STEP, pz = z + j * STEP;
                    w += 0.95 * w * (1 - w) * slope.getValue(px / 84.0, pz / 84.0);
                    w = Math.min(w, deepClearance(deep, i * STEP, j * STEP));
                }
                weights[j * NODES + i] = w;
                any |= w > 0;
                coreOnly &= w == 1;
            }
        }
        if (!any) return EMPTY;
        int[] heights = null;
        if (!coreOnly) {
            heights = new int[REFERENCES * REFERENCES];
            for (int j = 0; j < REFERENCES; j++) {
                for (int i = 0; i < REFERENCES; i++) {
                    heights[j * REFERENCES + i] = reference.getUnchecked(ColumnPos.asLong(x + i * REFERENCE_STEP, z + j * REFERENCE_STEP));
                }
            }
        }
        return new Tile(weights, heights);
    }

    /** Taper the outer shoulder before a non-deep biome, including small holes in the original deep-ocean mask. */
    private static double deepClearance(boolean[] deep, int x, int z) {
        int nearest = DEEP_HALO * DEEP_HALO;
        for (int dz = -DEEP_HALO; dz <= DEEP_HALO; dz += QUART) {
            int row = (z + dz + DEEP_HALO) / QUART * DEEP_SIDE;
            for (int dx = -DEEP_HALO; dx <= DEEP_HALO; dx += QUART) {
                int d = dx * dx + dz * dz;
                if (d < nearest && !deep[row + (x + dx + DEEP_HALO) / QUART]) nearest = d;
            }
        }
        return Mth.smoothstep(Mth.clamp((Math.sqrt(nearest) - 12) / 18.0, 0, 1));
    }

    // NoiseChunk origins and widths are aligned to a noise cell or a chunk; neither crosses a 64-block tile.
    public boolean affects(int x, int z, int width) {
        Tile t = tile(x, z);
        if (t == EMPTY) return false;
        int left = Math.floorMod(x, TILE) / STEP, top = Math.floorMod(z, TILE) / STEP;
        int right = (Math.floorMod(x, TILE) + width - 1) / STEP + 1;
        int bottom = (Math.floorMod(z, TILE) + width - 1) / STEP + 1;
        for (int j = top; j <= bottom; j++) {
            for (int i = left; i <= right; i++) {
                if (t.weights[j * NODES + i] > 0) return true;
            }
        }
        return false;
    }

    public Column column(int x, int z) {
        Tile t = tile(x, z);
        if (t == EMPTY) return Column.OUTSIDE;
        int lx = Math.floorMod(x, TILE), lz = Math.floorMod(z, TILE);
        int i = lx / STEP + NODES * (lz / STEP);
        double w = Mth.lerp2((lx % STEP) / (double) STEP, (lz % STEP) / (double) STEP,
                t.weights[i], t.weights[i + 1], t.weights[i + NODES], t.weights[i + NODES + 1]);
        if (w <= 0) return Column.OUTSIDE;
        double medium = detail.getValue(x / 48.0, z / 48.0);
        double basin = CORE_FLOOR + 0.5 + 3.6 * relief.getValue(x / 85.0, z / 85.0)
                + 1.5 * medium + 0.4 * relief.getValue(x / 25.0, z / 25.0);
        // A separate smooth field selects occasional depressions without amplifying the whole basin.
        double pocket = Mth.smoothstep(Mth.clamp((pockets.getValue(x / 60.0, z / 60.0) - 0.55) / 0.39, 0.0, 1.0));
        double floor = Math.max(LOWEST_FLOOR, Mth.lerp(pocket, basin, LOWEST_FLOOR + 0.1 + 0.28 * medium));
        if (w < 1) {
            int k = lx / REFERENCE_STEP + REFERENCES * (lz / REFERENCE_STEP);
            double natural = Mth.lerp2((lx % REFERENCE_STEP) / (double) REFERENCE_STEP, (lz % REFERENCE_STEP) / (double) REFERENCE_STEP,
                    t.reference[k], t.reference[k + 1], t.reference[k + REFERENCES], t.reference[k + REFERENCES + 1]);
            // A high outer envelope intersects the actual irregular vanilla rock before the slope descends.
            floor = Mth.lerp(w, natural + 9 * (1 - w) * (1 - w), floor);
        }
        int bed = (int) Math.round(floor);
        if (w <= 0.75 || bed >= -2 || !inMidnightFootprint(x, z)) return new Column(w, bed, bed, false);
        return landforms.shape(x, z, w, bed);
    }

    private record Tile(double[] weights, int[] reference) {}

    boolean inMidnightFootprint(int x, int z) {
        return region.contains(QuartPos.fromBlock(x), QuartPos.fromBlock(z));
    }

    boolean depositsMud(int x, int z, double influence) {
        if (influence <= 0.90) return false;
        double field = 0.78 * sediment.getValue(x / 48.0, z / 48.0)
                + 0.22 * detail.getValue(x / 19.0, z / 19.0);
        double foot = Mth.smoothstep(Mth.clamp((influence - 0.90) / 0.10, 0.0, 1.0));
        return field > Mth.lerp(foot, 0.94, -0.28) && inMidnightFootprint(x, z);
    }

    public record Column(double influence, int floor, int basin, boolean ridge) {
        static final Column OUTSIDE = new Column(0, Integer.MAX_VALUE, Integer.MAX_VALUE, false);
    }

    public interface NoiseAccess {
        void aquaticExpansion$useTerrain(PelagicTerrain terrain, NoiseGeneratorSettings settings);
    }
}
