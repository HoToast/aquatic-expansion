package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import java.util.ArrayList;
import java.util.Comparator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

/** Seed-local horizontal footprint, shared by both layers. All distances except the contains arguments are blocks. */
public final class PelagicRegion {
    public static final int OFFSHORE_DISTANCE_BLOCKS = 256;
    private static final int REGION_PASS_PERCENT = 80;
    private static final int CELL = 192;
    private static final int MIN_RADIUS = 96;
    private static final int PROBE_STEP = 48;
    private static final int SURFACE_QUART_Y = QuartPos.fromBlock(64);
    private static final Disk EMPTY = new Disk(0, 0, 0);

    private final MultiNoiseBiomeSource source;
    private final Climate.Sampler sampler;
    private final PositionalRandomFactory random;
    private final CoastalIslands islands;
    private final LoadingCache<Long, Surface> surfaces = CacheBuilder.newBuilder().maximumSize(32768)
            .build(CacheLoader.from(this::classifySurface));
    private final LoadingCache<Long, Integer> shallowMasks = CacheBuilder.newBuilder().maximumSize(8192)
            .build(CacheLoader.from(this::shallowMask));
    private final LoadingCache<Long, Disk> candidates = CacheBuilder.newBuilder().maximumSize(2048)
            .build(CacheLoader.from(this::selectCandidate));
    private final LoadingCache<Long, Disk> disks = CacheBuilder.newBuilder().maximumSize(2048)
            .build(CacheLoader.from(this::selectDisk));
    private final ThreadLocal<Columns> columns = ThreadLocal.withInitial(Columns::new);
    private final PelagicTerrain terrain;

    PelagicRegion(MultiNoiseBiomeSource source, RandomState state, Holder<NoiseGeneratorSettings> settings, Holder<Biome> ocean) {
        this.source = source;
        this.sampler = state.sampler();
        this.random = state.getOrCreateRandomFactory(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "pelagic_region"));
        this.islands = new CoastalIslands((qx, qz) -> !PelagicBiomes.isVanillaOcean(source.getNoiseBiome(qx, SURFACE_QUART_Y, qz, sampler)));
        this.terrain = new PelagicTerrain(this, state, settings, ocean);
    }

    public PelagicTerrain terrain() {
        return terrain;
    }

    public boolean overlapsBiome(int minX, int minZ, int maxX, int maxZ) {
        int firstX = QuartPos.fromBlock(minX);
        int firstZ = QuartPos.fromBlock(minZ);
        int lastX = QuartPos.fromBlock(maxX);
        int lastZ = QuartPos.fromBlock(maxZ);
        if (!overlapsCandidate(QuartPos.toBlock(firstX), QuartPos.toBlock(firstZ),
                QuartPos.toBlock(lastX), QuartPos.toBlock(lastZ))) {
            return false;
        }
        for (int z = firstZ; z <= lastZ; z++) {
            for (int x = firstX; x <= lastX; x++) {
                if (contains(x, z)) {
                    return true;
                }
            }
        }
        return false;
    }

    boolean deepAt(int x, int z) {
        return surface(QuartPos.fromBlock(x), QuartPos.fromBlock(z)) == Surface.DEEP;
    }

    /** Cheap rejection before sampling a terrain tile. Use the very same disks selected for the biomes. */
    boolean overlapsCandidate(int left, int top, int right, int bottom) {
        for (int i = Math.floorDiv(left, CELL) - 1; i <= Math.floorDiv(right, CELL) + 1; i++) {
            for (int j = Math.floorDiv(top, CELL) - 1; j <= Math.floorDiv(bottom, CELL) + 1; j++) {
                long key = ColumnPos.asLong(i, j);
                Disk disk = candidates.getUnchecked(key);
                if (disk != EMPTY && disk.covers(Math.max(left, Math.min(right, disk.x)), Math.max(top, Math.min(bottom, disk.z)))) {
                    disk = disks.getUnchecked(key);
                    if (disk != EMPTY && disk.covers(Math.max(left, Math.min(right, disk.x)), Math.max(top, Math.min(bottom, disk.z)))) return true;
                }
            }
        }
        return false;
    }

    /** This also serves terrain consumers that need the same footprint before biome palettes exist. */
    public boolean contains(int quartX, int quartZ) {
        // A section has 16 distinct horizontal quart columns, visited repeatedly at successive heights.
        Columns cache = columns.get();
        int chunkX = QuartPos.toSection(quartX);
        int chunkZ = QuartPos.toSection(quartZ);
        if (chunkX != cache.chunkX || chunkZ != cache.chunkZ) {
            cache.chunkX = chunkX;
            cache.chunkZ = chunkZ;
            cache.known = cache.inside = 0;
        }
        int bit = 1 << ((quartX & 3) + 4 * (quartZ & 3));
        if ((cache.known & bit) == 0) {
            if (inFootprint(quartX, quartZ)) {
                cache.inside |= bit;
            }
            cache.known |= bit;
        }
        return (cache.inside & bit) != 0;
    }

    /** Nearest block column in the shared footprint, within the requested radius and world border.
     *  Uses only seeded noise and the existing region caches. Call from a generation/search worker.
     */
    @Nullable
    public ColumnPos closestColumn(BlockPos origin, int radius, int minX, int minZ, int maxX, int maxZ) {
        int ox = origin.getX(), oz = origin.getZ();
        if (ox >= minX && ox <= maxX && oz >= minZ && oz <= maxZ
                && contains(QuartPos.fromBlock(ox), QuartPos.fromBlock(oz))) {
            return new ColumnPos(ox, oz);
        }
        minX = Math.max(minX, ox - radius);
        minZ = Math.max(minZ, oz - radius);
        maxX = Math.min(maxX, ox + radius);
        maxZ = Math.min(maxZ, oz + radius);
        if (minX > maxX || minZ > maxZ) return null;
        var options = new ArrayList<NearbyDisk>();
        for (int cx = Math.floorDiv(minX - 3, CELL) - 1; cx <= Math.floorDiv(maxX, CELL) + 1; cx++) {
            if (Thread.currentThread().isInterrupted()) return null;
            for (int cz = Math.floorDiv(minZ - 3, CELL) - 1; cz <= Math.floorDiv(maxZ, CELL) + 1; cz++) {
                long key = ColumnPos.asLong(cx, cz);
                var disk = candidates.getUnchecked(key);
                if (disk == EMPTY) continue;
                int left = Math.max(minX, disk.x - disk.radius), right = Math.min(maxX, disk.x + disk.radius + 3);
                int top = Math.max(minZ, disk.z - disk.radius), bottom = Math.min(maxZ, disk.z + disk.radius + 3);
                if (left > right || top > bottom) continue;
                int bound = squaredDistance(ox, oz, Mth.clamp(ox, left, right), Mth.clamp(oz, top, bottom));
                if (bound <= radius * radius) options.add(new NearbyDisk(key, bound));
            }
        }

        options.sort(Comparator.comparingInt(NearbyDisk::distance));
        var nearest = new NearestColumn(radius * radius + 1);
        for (var option : options) {
            if (Thread.currentThread().isInterrupted()) return null;
            if (option.distance >= nearest.distance) break;
            var disk = disks.getUnchecked(option.key);
            if (disk != EMPTY) searchDisk(disk, nearest, ox, oz, minX, minZ, maxX, maxZ);
        }
        return nearest.column;
    }

    private void searchDisk(Disk disk, NearestColumn nearest, int ox, int oz,
                            int minX, int minZ, int maxX, int maxZ) {
        int x0 = QuartPos.fromBlock(minX), x1 = QuartPos.fromBlock(maxX);
        int z0 = Math.max(QuartPos.fromBlock(minZ), ceilQuart(disk.z - disk.radius));
        int z1 = Math.min(QuartPos.fromBlock(maxZ), QuartPos.fromBlock(disk.z + disk.radius));
        if (z0 > z1) return;
        int start = Mth.clamp(QuartPos.fromBlock(oz), z0, z1);
        for (int i = 0; i <= Math.max(start - z0, z1 - start); i++) {
            if (Thread.currentThread().isInterrupted()) return;
            for (int offset = i; offset >= -i; offset -= Math.max(1, i * 2)) {
                int qz = start + offset;
                if (qz < z0 || qz > z1) continue;
                int firstBlockZ = QuartPos.toBlock(qz);
                int z = Mth.clamp(oz, Math.max(minZ, firstBlockZ), Math.min(maxZ, firstBlockZ + 3));
                int dz = firstBlockZ - disk.z;
                int reach = Mth.floor(Math.sqrt(disk.radius * disk.radius - dz * dz));
                int first = Math.max(x0, ceilQuart(disk.x - reach));
                int last = Math.min(x1, QuartPos.fromBlock(disk.x + reach));
                if (first > last) continue;
                int closest = Mth.clamp(QuartPos.fromBlock(ox), first, last);
                scanRow(nearest, ox, oz, minX, maxX, qz, z, closest, first, -1);
                scanRow(nearest, ox, oz, minX, maxX, qz, z, closest + 1, last, 1);
            }
        }
    }

    private void scanRow(NearestColumn nearest, int ox, int oz, int minX, int maxX, int qz, int z,
                         int from, int end, int step) {
        for (int qx = from; step * (end - qx) >= 0; qx += step) {
            int firstBlockX = QuartPos.toBlock(qx);
            int x = Mth.clamp(ox, Math.max(minX, firstBlockX), Math.min(maxX, firstBlockX + 3));
            int distance = squaredDistance(ox, oz, x, z);
            if (distance >= nearest.distance) break;
            if (hasSlopeRoom(qx, qz)) {
                nearest.column = new ColumnPos(x, z);
                nearest.distance = distance;
                break;
            }
        }
    }

    private static int ceilQuart(int block) {
        return QuartPos.fromBlock(block + 3);
    }

    private record NearbyDisk(long key, int distance) {}

    private static final class NearestColumn {
        ColumnPos column;
        int distance;

        NearestColumn(int distance) {
            this.distance = distance;
        }
    }

    /** Only our private probe sampler bypasses the overlay and reaches the original positional resolver. */
    public boolean replaces(int quartX, int quartZ, Climate.Sampler querySampler) {
        return querySampler != sampler && contains(quartX, quartZ);
    }

    private boolean inFootprint(int quartX, int quartZ) {
        int x = QuartPos.toBlock(quartX);
        int z = QuartPos.toBlock(quartZ);
        int cellX = Math.floorDiv(x, CELL);
        int cellZ = Math.floorDiv(z, CELL);
        for (int i = cellX - 1; i <= cellX + 1; i++) {
            for (int j = cellZ - 1; j <= cellZ + 1; j++) {
                long key = ColumnPos.asLong(i, j);
                Disk disk = candidates.getUnchecked(key);
                if (disk != EMPTY && disk.covers(x, z)) {
                    disk = disks.getUnchecked(key);
                    if (disk == EMPTY || !disk.covers(x, z)) continue;
                    return hasSlopeRoom(quartX, quartZ);
                }
            }
        }
        return false;
    }

    private Disk selectDisk(long cell) {
        Disk candidate = candidates.getUnchecked(cell);
        // Keep the existing one-probe safety margin between the sampled biome coast and the physical shore.
        int radius = islands.limitRadius(candidate.x, candidate.z, candidate.radius, MIN_RADIUS, OFFSHORE_DISTANCE_BLOCKS + PROBE_STEP);
        if (radius < MIN_RADIUS) {
            return EMPTY;
        }
        // Use a separate positional draw, shared by both biome layers and terrain, after the geographic checks.
        if (!passesRegionRoll(ColumnPos.getX(cell), ColumnPos.getZ(cell))) {
            return EMPTY;
        }
        return new Disk(candidate.x, candidate.z, radius);
    }

    boolean passesRegionRoll(int cellX, int cellZ) {
        return random.at(cellX, 1, cellZ).nextInt(100) < REGION_PASS_PERCENT;
    }

    private int shallowMask(long chunk) {
        int x = ColumnPos.getX(chunk) * 4, z = ColumnPos.getZ(chunk) * 4, bits = 0;
        for (int dz = 0; dz < 4; dz++) {
            for (int dx = 0; dx < 4; dx++) {
                if (surface(x + dx, z + dz) != Surface.DEEP) bits |= 1 << (dz * 4 + dx);
            }
        }
        return bits;
    }

    // Keep a native deep-ocean shoulder around shallows. The existing slope kernel then
    // has its full horizontal run before reaching the unmodified island terrain.
    private boolean hasSlopeRoom(int x, int z) {
        int radius = QuartPos.fromBlock(PelagicTerrain.SLOPE_RADIUS);
        for (int j = Math.floorDiv(z - radius, 4); j <= Math.floorDiv(z + radius, 4); j++) {
            for (int i = Math.floorDiv(x - radius, 4); i <= Math.floorDiv(x + radius, 4); i++) {
                int mask = shallowMasks.getUnchecked(ColumnPos.asLong(i, j));
                while (mask != 0) {
                    int bit = Integer.numberOfTrailingZeros(mask);
                    int dx = i * 4 + bit % 4 - x, dz = j * 4 + bit / 4 - z;
                    if (dx * dx + dz * dz <= radius * radius) return false;
                    mask &= mask - 1;
                }
            }
        }
        return true;
    }

    private Disk selectCandidate(long cell) {
        int cellX = ColumnPos.getX(cell);
        int cellZ = ColumnPos.getZ(cell);
        var rng = random.at(cellX, 0, cellZ);
        int x = cellX * CELL + CELL / 4 + rng.nextInt(CELL / 2);
        int z = cellZ * CELL + CELL / 4 + rng.nextInt(CELL / 2);
        int radius = 128 + rng.nextInt(CELL - 128 + 1);
        if (surface(QuartPos.fromBlock(x), QuartPos.fromBlock(z)) != Surface.DEEP) {
            return EMPTY;
        }

        // The original disk shape and shallow-ocean probes are shared by biomes and terrain.
        int reach = radius + PROBE_STEP;
        int firstX = Math.floorDiv(x - reach, PROBE_STEP) * PROBE_STEP;
        int firstZ = Math.floorDiv(z - reach, PROBE_STEP) * PROBE_STEP;
        for (int px = firstX; px <= x + reach; px += PROBE_STEP) {
            for (int pz = firstZ; pz <= z + reach; pz += PROBE_STEP) {
                int distance = (int) Math.sqrt(squaredDistance(x, z, px, pz));
                if (distance >= radius + PROBE_STEP) continue;
                Surface probe = surface(QuartPos.fromBlock(px), QuartPos.fromBlock(pz));
                if (probe == Surface.DEEP) continue;
                // Leave a local shelf for the existing 40-block slope kernel beside land.
                // This applies to islands too, independently of the continental distance exclusion.
                if (probe == Surface.OTHER) distance -= PROBE_STEP;
                radius = Math.min(radius, distance);
                if (radius < MIN_RADIUS) return EMPTY;
            }
        }
        return new Disk(x, z, radius);
    }

    private Surface surface(int quartX, int quartZ) {
        return surfaces.getUnchecked(ColumnPos.asLong(quartX, quartZ));
    }

    private Surface classifySurface(long column) {
        int x = ColumnPos.getX(column);
        int z = ColumnPos.getZ(column);
        var climate = sampler.sample(x, SURFACE_QUART_Y, z);
        // Stay inside the vanilla ocean intervals, away from ties at coasts and mushroom islands.
        long continents = climate.continentalness();
        if (continents <= Climate.quantizeCoord(-1.04F) || continents >= Climate.quantizeCoord(-0.20F)) {
            return Surface.OTHER;
        }
        var biome = source.getNoiseBiome(x, SURFACE_QUART_Y, z, sampler);
        if (!PelagicBiomes.isVanillaDeepOcean(biome)) {
            // Use fixed vanilla keys so a tag reload cannot invalidate previously sampled coastlines.
            return PelagicBiomes.isVanillaOcean(biome) ? Surface.OCEAN : Surface.OTHER;
        }
        return continents < Climate.quantizeCoord(-0.47F) && climate.temperature() < Climate.quantizeCoord(0.54F)
                && climate.depth() < Climate.quantizeCoord(0.09F) ? Surface.DEEP : Surface.OCEAN;
    }

    private static int squaredDistance(int x, int z, int otherX, int otherZ) {
        int dx = x - otherX;
        int dz = z - otherZ;
        return dx * dx + dz * dz;
    }

    private record Disk(int x, int z, int radius) {
        boolean covers(int blockX, int blockZ) {
            return squaredDistance(x, z, blockX, blockZ) <= radius * radius;
        }
    }

    private enum Surface { OTHER, OCEAN, DEEP }

    private static final class Columns {
        int chunkX, chunkZ;
        int known, inside;
    }
}
