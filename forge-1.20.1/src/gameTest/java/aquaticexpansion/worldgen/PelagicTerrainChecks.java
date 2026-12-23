package aquaticexpansion.worldgen;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

final class PelagicTerrainChecks {
    static void verify(GameTestHelper helper, long seed, BlockPos origin, PelagicTerrain terrain, RandomState state,
            NoiseBasedChunkGenerator layered, NoiseBasedChunkGenerator vanilla) {
        var level = helper.getLevel();
        helper.assertTrue(layered.getSeaLevel() == 63 && layered.getMinY() == -64, "World height changed");
        var core = new ArrayList<ColumnPos>();
        int hills = 0, ridges = 0, fields = 0;
        int total = 0, min = 320, max = -64, checks = 0, withinBand = 0, sedimentCandidates = 0;
        long sumX = 0, sumZ = 0;
        for (int z = origin.getZ() - 320; z <= origin.getZ() + 320; z += 8) {
            for (int x = origin.getX() - 320; x <= origin.getX() + 320; x += 8) {
                var profile = terrain.column(x, z);
                if (profile.influence() < 0.995) continue;
                var column = layered.getBaseColumn(x, z, level, state);
                int bed = floor(column);
                helper.assertTrue(Math.abs(bed - profile.floor()) <= 1, "Core floor mismatch at " + new BlockPos(x, bed, z));
                helper.assertTrue(column.getBlock(63).isAir(), "Raised sea level");
                for (int y = 62; y > bed; y--) {
                    helper.assertTrue(column.getBlock(y).getFluidState().is(FluidTags.WATER), "Interrupted sea at " + new BlockPos(x, y, z));
                }
                if (core.size() % 13 == 0) {
                    var old = vanilla.getBaseColumn(x, z, level, state);
                    for (int y = -64; y < profile.basin() - 5; y++) {
                        helper.assertTrue(column.getBlock(y) == old.getBlock(y), "Changed underlying cave or rock at " + new BlockPos(x, y, z));
                        checks++;
                    }
                    helper.assertTrue(layered.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, state) == bed + 1,
                            "Structure height query disagrees with base column");
                }
                core.add(new ColumnPos(x, z));
                if (terrain.depositsMud(x, z, profile.influence())) sedimentCandidates++;
                int basin = profile.basin();
                int lift = bed - basin;
                helper.assertTrue(lift >= 0 && lift <= 44 && bed <= -2, "Relief out of range");
                for (int y = basin + 1; y <= bed; y++)
                    helper.assertTrue(column.getBlock(y).blocksMotion(), "Void inside uplift");
                if (profile.ridge() && lift >= 15) ridges++;
                if (!profile.ridge() && lift >= 8 && lift <= 20) hills++;
                if (terrain.landforms.surface(x, z, profile, 0) == net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                    fields++;
                if (basin >= -44 && basin <= -36) withinBand++;
                sumX += x; sumZ += z;
                total += basin; min = Math.min(min, basin); max = Math.max(max, basin);
            }
        }
        helper.assertTrue(core.size() >= 12, "Insufficient core samples for " + seed);
        helper.assertTrue(sedimentCandidates > 0.55 * core.size() && sedimentCandidates < 0.90 * core.size(),
                "Sediment field lost its mix of mud and exposed rock for seed " + seed);
        LogUtils.getLogger().info("Relief seed={} hills={} ridges={} potential vents={}", seed, hills, ridges, fields);
        helper.assertTrue(hills > 0 && ridges > 0 && fields > 0, "Missing relief for seed " + seed);
        double mean = (double) total / core.size();
        double midX = (double) sumX / core.size(), midZ = (double) sumZ / core.size();
        var center = core.stream().min(java.util.Comparator.comparingDouble(p -> Math.hypot(p.x() - midX, p.z() - midZ))).orElseThrow();
        LogUtils.getLogger().info("Basin seed={} x={} z={} samples={} mean={} min={} max={} unchangedDeep={}",
                seed, center.x(), center.z(), core.size(), mean, min, max, checks);
        helper.assertTrue(Math.abs(mean + 40) <= 2 && min >= -48 && min <= -45 && max - min >= 7
                && withinBand >= 0.80 * core.size(), "Core relief for seed " + seed);
        ColumnPos lowest = center;
        int lowestY = Integer.MAX_VALUE;
        for (var p : core) {
            if (terrain.column(p.x(), p.z()).basin() > min + 2) continue;
            for (int dz = -5; dz <= 5; dz++) {
                for (int dx = -5; dx <= 5; dx++) {
                    var profile = terrain.column(p.x() + dx, p.z() + dz);
                    if (profile.influence() >= 0.995 && profile.floor() < lowestY) {
                        lowest = new ColumnPos(p.x() + dx, p.z() + dz);
                        lowestY = profile.floor();
                    }
                }
            }
        }
        int observed = floor(layered.getBaseColumn(lowest.x(), lowest.z(), level, state));
        helper.assertTrue(observed == lowestY, "Deep pocket differs from generated terrain");
        helper.assertTrue(observed >= -48 && observed <= -46, "Missing deep pocket for " + seed);
        LogUtils.getLogger().info("Pocket seed={} x={} z={} floor={}", seed, lowest.x(), lowest.z(), observed);

        int firstRamp = -1, lastRamp = -1, jump = 0, seamJump = 0, midXOnSlope = center.x();
        double nearestMidpoint = 1;
        int previous = floor(layered.getBaseColumn(center.x(), center.z(), level, state));
        for (int dx = 1; dx <= 1024; dx++) {
            int x = center.x() + dx, z = center.z();
            var profile = terrain.column(x, z);
            double delta = Math.abs(profile.influence() - 0.5);
            if (delta < nearestMidpoint) {
                nearestMidpoint = delta;
                midXOnSlope = x;
            }
            int actual = floor(layered.getBaseColumn(x, z, level, state));
            if (profile.influence() < 0.95 && firstRamp < 0) firstRamp = dx;
            if (profile.influence() > 0.05 && firstRamp >= 0) lastRamp = dx;
            if (firstRamp >= 0) {
                jump = Math.max(jump, Math.abs(actual - previous));
                if (Math.floorMod(x, 16) == 0) seamJump = Math.max(seamJump, Math.abs(actual - previous));
            }
            previous = actual;
            if (profile.influence() == 0) {
                int old = floor(vanilla.getBaseColumn(x, z, level, state));
                helper.assertTrue(old == actual, "Outer slope missed original sea floor");
                // An eastward line can cross the shore obliquely. Measure the 5–95% width
                // in the local slope direction, keeping the original eastward seam check.
                int width = normalWidth(terrain, midXOnSlope, z);
                LogUtils.getLogger().info("Slope seed={} startX={} z={} endX={} baselineFloor={} normalWidth05to95={} eastSpan={} maxStep={} chunkSeam={}",
                        seed, center.x(), z, x, old, width, lastRamp - firstRamp + 1, jump, seamJump);
                helper.assertTrue(firstRamp >= 0 && width >= 48 && width <= 80 && seamJump <= 5,
                        "Unexpected shelf width or seam for seed " + seed);
                writeSurveyMask(seed, center, x, core, terrain);
                compareOrder(helper, seed, center, dx + 16, layered, state);
                break;
            }
            helper.assertTrue(dx < 1024, "No outer deep ocean on transect");
        }
        // Unchanged full-height columns in other locations, including original caves and fluids.
        int controls = 0;
        for (int i = 0; i < 48; i++) {
            int x = 613 * i - 7691, z = 997 * i - 1481;
            if (terrain.column(x, z).influence() != 0) continue;
            var a = layered.getBaseColumn(x, z, level, state);
            var b = vanilla.getBaseColumn(x, z, level, state);
            for (int y = -64; y < 320; y++) helper.assertTrue(a.getBlock(y) == b.getBlock(y), "Exterior terrain regression");
            controls++;
        }
        helper.assertTrue(controls >= 40, "Too few exterior controls");
        for (var tag : java.util.List.of(BiomeTags.IS_MOUNTAIN, BiomeTags.IS_FOREST, BiomeTags.IS_OCEAN)) {
            var hit = vanilla.getBiomeSource().findClosestBiome3d(new BlockPos(0, 96, 0), 16384, 96, 32,
                    h -> h.is(tag), state.sampler(), level);
            helper.assertTrue(hit != null, "Missing comparison biome " + tag.location());
            var position = hit.getFirst();
            int x = position.getX(), z = position.getZ();
            helper.assertTrue(terrain.column(x, z).influence() == 0, "Exterior control inside basin");
            var a = layered.getBaseColumn(x, z, level, state);
            var b = vanilla.getBaseColumn(x, z, level, state);
            for (int y = -64; y < 320; y++) helper.assertTrue(a.getBlock(y) == b.getBlock(y), "Changed " + tag.location());
            LogUtils.getLogger().info("Terrain control seed={} tag={} pos={}", seed, tag.location(), position);
        }
    }

    private static int normalWidth(PelagicTerrain terrain, int x, int z) {
        double dx = terrain.column(x + 4, z).influence() - terrain.column(x - 4, z).influence();
        double dz = terrain.column(x, z + 4).influence() - terrain.column(x, z - 4).influence();
        double length = Math.hypot(dx, dz);
        if (length == 0) return -1;
        int width = 0;
        for (int direction : new int[]{-1, 1}) {
            for (int step = 1; step <= 128; step++) {
                int px = x + (int)Math.round(direction * step * dx / length);
                int pz = z + (int)Math.round(direction * step * dz / length);
                double influence = terrain.column(px, pz).influence();
                if (direction < 0 ? influence <= 0.05 : influence >= 0.95) break;
                width++;
            }
        }
        return width + 1;
    }

    private static void compareOrder(GameTestHelper helper, long seed, ColumnPos center, int length,
            NoiseBasedChunkGenerator forward, RandomState state) {
        var level = helper.getLevel();
        var reverse = new NoiseBasedChunkGenerator(PelagicWorldgenGameTest.normalSource(level, seed, true), forward.generatorSettings());
        NoiseColumn[] columns = new NoiseColumn[length / 4 + 1];
        for (int i = columns.length - 1; i >= 0; i--) {
            columns[i] = reverse.getBaseColumn(center.x() + i * 4, center.z(), level, state);
        }
        for (int i = 0; i < columns.length; i++) {
            var other = forward.getBaseColumn(center.x() + i * 4, center.z(), level, state);
            for (int y = -64; y < 320; y++) helper.assertTrue(other.getBlock(y) == columns[i].getBlock(y), "Terrain generation order");
        }
    }

    // Optional companion for independently decoding FULL region files. Keep slope columns out of the core statistics.
    private static void writeSurveyMask(long seed, ColumnPos center, int endX, java.util.List<ColumnPos> core, PelagicTerrain terrain) {
        String directory = System.getProperty("aquatic_expansion.terrainSurvey");
        if (directory == null) return;
        int left = Math.floorDiv(center.x() - 24, 16) * 16, top = Math.floorDiv(center.z() - 24, 16) * 16;
        try (var area = Files.newBufferedWriter(Path.of(directory).resolve("core-area-" + seed + ".csv"));
                var slope = Files.newBufferedWriter(Path.of(directory).resolve("slope-area-" + seed + ".csv"));
                var grid = Files.newBufferedWriter(Path.of(directory).resolve("core-grid-" + seed + ".csv"));
                var out = Files.newBufferedWriter(Path.of(directory).resolve("mask-" + seed + ".csv"))) {
            grid.write("x,z,base_floor\n");
            area.write("x,z,base_floor\n");
            slope.write("x,z,influence,base_floor\n");
            int north = Math.floorDiv(center.z() - 8, 16) * 16;
            for (int z = north; z < north + 32; z++) {
                for (int x = center.x(); x <= endX + 24; x++) {
                    var c = terrain.column(x, z);
                    slope.write(x + "," + z + "," + c.influence() + "," + c.floor() + "\n");
                }
            }
            for (var p : core) {
                grid.write(p.x() + "," + p.z() + "," + terrain.column(p.x(), p.z()).floor() + "\n");
                for (int z = p.z(); z < p.z() + 8; z++) {
                    for (int x = p.x(); x < p.x() + 8; x++) {
                        var c = terrain.column(x, z);
                        if (c.influence() >= 0.995) area.write(x + "," + z + "," + c.floor() + "\n");
                    }
                }
            }
            out.write("x,z,influence,base_floor\n");
            for (int z = top; z < top + 64; z++) {
                for (int x = left; x < left + 64 || (z == center.z() && x <= endX + 32); x++) {
                    var c = terrain.column(x, z);
                    out.write(x + "," + z + "," + c.influence() + "," + c.floor() + "\n");
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not write terrain survey", e);
        }
    }

    private static int floor(NoiseColumn column) {
        for (int y = 62; y >= -64; y--) {
            if (Heightmap.Types.OCEAN_FLOOR_WG.isOpaque().test(column.getBlock(y))) return y;
        }
        return -64;
    }
}
