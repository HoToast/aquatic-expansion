package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.atlantis.AtlantisCatalog.Lot;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;

/** A bounded survey local to one candidate start. Uses the generator, never requests a chunk. */
final class AtlantisSeabed {
    static final int MAX_FILL = 8, MAX_CUT = 3;
    private static final int GRID = 8;
    private int maxSamples = 700;
    static final TagKey<Biome> BIOMES = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "has_structure/atlantis_ruins"));
    private final GenerationContext context;
    private final Long2IntOpenHashMap heights = new Long2IntOpenHashMap();
    private final Long2ByteOpenHashMap biomes = new Long2ByteOpenHashMap();
    private final Long2ByteOpenHashMap water = new Long2ByteOpenHashMap();
    private record Fit(Lot lot, int tolerance) {}
    private final Map<Fit, Optional<Lot>> fits = new HashMap<>();
    final int sea;

    AtlantisSeabed(GenerationContext context) {
        this.context = context;
        sea = context.chunkGenerator().getSeaLevel();
        heights.defaultReturnValue(Integer.MIN_VALUE);
    }

    int samples() { return heights.size(); }

    void scale(AtlantisPlanner.Scale scale) {
        maxSamples = switch (scale) {
            case SMALL -> 700;
            case MEDIUM -> 1600;
            case LARGE -> 3400;
            case EXTRA_LARGE -> 6800;
        };
    }

    // Allocate only after the last building trial. Decorations never consume a street survey.
    void beginDecorations(int count) { maxSamples = samples() + 40 * count; }

    boolean surfaceBiome(int x, int z) {
        return allowed(QuartPos.fromBlock(x), QuartPos.fromBlock(sea - 1), QuartPos.fromBlock(z));
    }

    private boolean allowed(int qx, int qy, int qz) {
        long key = BlockPos.asLong(qx, qy, qz);
        byte value = biomes.get(key);
        if (value == 0) {
            var biome = context.biomeSource().getNoiseBiome(qx, qy, qz, context.randomState().sampler());
            value = (byte)(biome.is(BIOMES) ? 1 : -1);
            biomes.put(key, value);
        }
        return value > 0;
    }

    int bed(int x, int z) {
        long key = ColumnPos.asLong(x, z);
        int y = heights.get(key);
        if (y == Integer.MIN_VALUE && samples() < maxSamples) {
            y = context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                    context.heightAccessor(), context.randomState()) - 1;
            heights.put(key, y);
        }
        return y;
    }

    int nearbyBed(int x, int z) {
        return bed(Math.floorDiv(x + GRID / 2, GRID) * GRID, Math.floorDiv(z + GRID / 2, GRID) * GRID);
    }

    private boolean openWater(int x, int z, int bed) {
        long key = ColumnPos.asLong(x, z);
        byte known = water.get(key);
        if (known == 0) {
            var column = context.chunkGenerator().getBaseColumn(x, z, context.heightAccessor(), context.randomState());
            boolean open = true;
            for (int y = bed + 1; y < sea && open; y++) open = column.getBlock(y).getFluidState().is(FluidTags.WATER);
            known = (byte)(open ? 1 : -1);
            water.put(key, known);
        }
        return known > 0;
    }

    private boolean biomeVolume(BoundingBox box) {
        // The block biome zoom may use either neighbouring quart along each axis.
        int x0 = QuartPos.fromBlock(box.minX() - 2), x1 = QuartPos.fromBlock(box.maxX() - 2) + 1;
        int z0 = QuartPos.fromBlock(box.minZ() - 2), z1 = QuartPos.fromBlock(box.maxZ() - 2) + 1;
        int y0 = QuartPos.fromBlock(box.minY() - MAX_FILL - 2), y1 = QuartPos.fromBlock(sea - 3) + 1;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            for (int y = y1; y >= y0; y--) if (!allowed(x, y, z)) return false;
        }
        return true;
    }

    Lot fit(Lot proposed, int doorTolerance) {
        return fits.computeIfAbsent(new Fit(proposed, doorTolerance),
                key -> Optional.ofNullable(survey(key.lot(), key.tolerance()))).orElse(null);
    }

    private Lot survey(Lot proposed, int doorTolerance) {
        var box = proposed.box();
        int x = box.getCenter().getX(), z = box.getCenter().getZ();
        if (!surfaceBiome(x, z)) return null;
        int target = proposed.origin().getY();
        // Keep thresholds submerged; only the build ceiling limits the skyline.
        int roofLimit = context.heightAccessor().getMaxBuildHeight() - proposed.module().size().getY();
        for (var gate : proposed.module().entrances())
            roofLimit = Math.min(roofLimit, sea - 3 - gate.floor().getY());
        int low = Math.max(target - doorTolerance, context.heightAccessor().getMinBuildHeight() + MAX_FILL);
        int high = Math.min(target + doorTolerance, roofLimit);
        if (low > high) return null;
        int nearby = nearbyBed(x, z);
        if (!fits(nearby, low - 3, high + 3)) return null;
        int mid = bed(x, z);
        if (!fits(mid, low, high)) return null;
        int min = mid, max = mid, count = 1, sum = mid;
        var gate = proposed.gate(0).floor();
        int[] xs = {box.minX(), box.maxX(), box.minX(), box.maxX(), gate.getX()};
        int[] zs = {box.minZ(), box.minZ(), box.maxZ(), box.maxZ(), gate.getZ()};
        for (int i = 0; i < xs.length; i++) {
            // Narrow street segments share lattice samples while their thresholds and centres
            // remain exact. Larger buildings also get exact rotated corners.
            boolean exact = i == 4 || proposed.module().decorative() || proposed.module().category() != AtlantisCatalog.Category.INFRASTRUCTURE;
            int y = exact ? bed(xs[i], zs[i]) : nearbyBed(xs[i], zs[i]);
            if (!fits(y, low, high)) return null;
            min = Math.min(y, min); max = Math.max(y, max); sum += y; count++;
        }
        int firstX = Math.floorDiv(box.minX(), GRID) * GRID + GRID;
        int firstZ = Math.floorDiv(box.minZ(), GRID) * GRID + GRID;
        for (int sx = firstX; sx < box.maxX(); sx += GRID) for (int sz = firstZ; sz < box.maxZ(); sz += GRID) {
            int y = bed(sx, sz);
            if (!fits(y, low, high)) return null;
            min = Math.min(y, min); max = Math.max(y, max); sum += y; count++;
        }
        if (proposed.module().decorative()) {
            if (max - min > 5) return null;
            low = Math.max(low, max - 1);
            high = Math.min(high, min + 4);
        }
        low = Math.max(low, max - MAX_CUT);
        high = Math.min(high, min + MAX_FILL);
        if (low > high || !openWater(x, z, mid)) return null;
        var result = proposed.atY(Mth.clamp(Math.round((float)sum / count), low, high));
        return biomeVolume(result.box()) ? result : null;
    }

    private boolean fits(int y, int low, int high) {
        return y != Integer.MIN_VALUE && y < sea - 2 && y >= low - MAX_FILL && y <= high + MAX_CUT;
    }
}
