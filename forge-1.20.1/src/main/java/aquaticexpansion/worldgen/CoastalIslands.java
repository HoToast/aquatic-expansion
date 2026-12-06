package aquaticexpansion.worldgen;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ColumnPos;

/** All land sampling uses the original surface biome palette at native quart resolution. */
final class CoastalIslands {
    static final int MAX_ISLAND_SPAN = 512;
    private static final int ROOT_QUARTS = QuartPos.fromBlock(MAX_ISLAND_SPAN);
    private static final int LEAF_QUARTS = 8;
    private final Land land;
    private final Cache<Long, Boolean> components = CacheBuilder.newBuilder().maximumSize(65536).build();
    private final Cache<Long, Boolean> regions = CacheBuilder.newBuilder().maximumSize(8192).build();
    private final LoadingCache<Long, Boolean> samples = CacheBuilder.newBuilder().maximumSize(32768)
            .build(CacheLoader.from(k -> landAtKey(k)));

    @FunctionalInterface
    interface Land {
        boolean at(int quartX, int quartZ);
    }

    CoastalIslands(Land land) {
        this.land = land;
    }

    private boolean landAtKey(long key) {
        return land.at(ColumnPos.getX(key), ColumnPos.getZ(key));
    }

    boolean isMainland(int qx, int qz) {
        long origin = ColumnPos.asLong(qx, qz);
        if (!samples.getUnchecked(origin)) return false;
        Boolean known = components.getIfPresent(origin);
        if (known != null) return known;

        var visited = new LongOpenHashSet();
        var pending = new LongArrayList();
        visited.add(origin);
        pending.add(origin);
        int minX = qx, maxX = qx, minZ = qz, maxZ = qz;
        boolean mainland = false;
        while (!pending.isEmpty()) {
            long p = pending.removeLong(pending.size() - 1);
            int x = ColumnPos.getX(p), z = ColumnPos.getZ(p);
            minX = Math.min(x, minX);
            maxX = Math.max(x, maxX);
            minZ = Math.min(z, minZ);
            maxZ = Math.max(z, maxZ);
            if (maxX - minX + 1 > ROOT_QUARTS || maxZ - minZ + 1 > ROOT_QUARTS) {
                mainland = true;
                break;
            }
            known = components.getIfPresent(p);
            if (known != null) {
                mainland = known;
                break;
            }
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    long next = ColumnPos.asLong(x + dx, z + dz);
                    if (!visited.contains(next) && samples.getUnchecked(next)) {
                        visited.add(next);
                        pending.add(next);
                    }
                }
            }
        }
        for (var it = visited.iterator(); it.hasNext();) components.put(it.nextLong(), mainland);
        return mainland;
    }

    /** Tighten a surviving candidate disk against connected mainland, including narrow capes between coarse probes. */
    int limitRadius(int x, int z, int radius, int minimum, int clearance) {
        int reach = radius + clearance;
        int side = QuartPos.toBlock(ROOT_QUARTS);
        for (int j = Math.floorDiv(z - reach, side); j <= Math.floorDiv(z + reach, side); j++) {
            for (int i = Math.floorDiv(x - reach, side); i <= Math.floorDiv(x + reach, side); i++) {
                radius = limitTile(x, z, radius, minimum, clearance, i * ROOT_QUARTS, j * ROOT_QUARTS, ROOT_QUARTS);
                if (radius < minimum) return radius;
            }
        }
        return radius;
    }

    private int limitTile(int x, int z, int radius, int minimum, int clearance, int qx, int qz, int size) {
        int left = QuartPos.toBlock(qx), top = QuartPos.toBlock(qz);
        int width = QuartPos.toBlock(size);
        int dx = Math.max(0, Math.max(left - x, x - (left + width - 1)));
        int dz = Math.max(0, Math.max(top - z, z - (top + width - 1)));
        int distance = (int)Math.sqrt(dx * dx + dz * dz);
        if (distance >= radius + clearance || !containsMainland(qx, qz, size)) return radius;
        // At the last 32-block tile use its near edge, a conservative bound on the coastline.
        if (size == LEAF_QUARTS) return Math.min(radius, distance - clearance);
        int step = size / 4;
        for (int j = qz; j < qz + size; j += step) {
            for (int i = qx; i < qx + size; i += step) {
                radius = limitTile(x, z, radius, minimum, clearance, i, j, step);
                if (radius < minimum) return radius;
            }
        }
        return radius;
    }

    // A component wider than 512 in either axis cannot fit inside any inspected tile.
    // If it enters the tile, an eight-connected path crosses a perimeter quart, even for a one-quart isthmus.
    private boolean containsMainland(int x, int z, int size) {
        long key = ColumnPos.asLong(x + size / 2, z); // The lowest set X bit identifies the tile size.
        Boolean cached = regions.getIfPresent(key);
        if (cached != null) return cached;
        int last = size - 1;
        boolean found = false;
        for (int i = 0; i < size && !found; i++) {
            found = isMainland(x + i, z) || isMainland(x + i, z + last)
                    || isMainland(x, z + i) || isMainland(x + last, z + i);
        }
        regions.put(key, found);
        return found;
    }
}
