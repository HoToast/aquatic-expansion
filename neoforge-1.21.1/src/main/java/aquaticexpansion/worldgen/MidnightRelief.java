package aquaticexpansion.worldgen;

import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/** Seed-local fields in block coordinates. No biome, chunk or heightmap queries. */
final class MidnightRelief {
    private static final double HILL_SCALE = 114, RIDGE_SCALE = 124;
    private static final double FIELD_SCALE = 84, FIELD_THRESHOLD = 0.64, FIELD_MARGIN = 0.14;
    private static final double FLOW_SCALE = 18, FLOW_THRESHOLD = -0.30;
    private final SimplexNoise hills, folds, faults, warp, strata, deposits, heat, flow;

    MidnightRelief(PositionalRandomFactory random) {
        hills = new SimplexNoise(random.fromHashOf("banks"));
        folds = new SimplexNoise(random.fromHashOf("folds"));
        faults = new SimplexNoise(random.fromHashOf("faults"));
        warp = new SimplexNoise(random.fromHashOf("warp"));
        strata = new SimplexNoise(random.fromHashOf("strata"));
        deposits = new SimplexNoise(random.fromHashOf("deposits"));
        heat = new SimplexNoise(random.fromHashOf("geothermal"));
        flow = new SimplexNoise(random.fromHashOf("flow"));
    }

    private static double ramp(double low, double high, double value) {
        return Mth.smoothstep(Mth.clamp((value - low) / (high - low), 0, 1));
    }

    PelagicTerrain.Column shape(int x, int z, double influence, int bed) {
        // Broad unbroken sediment plains leave suitable sites for benthic structures.
        double edge = ramp(0.75, 1, influence) * ramp(-0.54, -0.06, hills.getValue(x / 325.0, z / 325.0));
        double bend = warp.getValue(x / 52.0, z / 52.0);
        double local = folds.getValue(x / 37.0, z / 37.0);
        double bank = 0.81 * hills.getValue(x / HILL_SCALE, z / HILL_SCALE) + 0.19 * local;
        double hill = (15 + 5 * bend) * ramp(0.02, 0.68, bank);
        // A meandering zero contour exposes narrow fault faces. A second field breaks the crest.
        double fault = Math.abs(faults.getValue((x + 7 * bend) / RIDGE_SCALE, (z + 5 * local) / RIDGE_SCALE));
        double belt = folds.getValue(x / 168.0, z / 168.0);
        double ridge = (32 + 8 * local + 2 * bend) * ramp(-0.40, 0.48, belt)
                * (1 - ramp(0.05, 0.46, fault));
        if (ridge > 1) {
            double tier = ridge + 0.48 * Math.sin(ridge * 1.35);
            ridge = tier * (1 + 0.065 * warp.getValue(x / 13.0, z / 13.0));
        }
        double rise = edge * Math.max(hill, ridge);
        int top = Math.max(bed, Math.min(-2, bed + (int) Math.round(rise)));
        return new PelagicTerrain.Column(influence, top, bed, top > bed && ridge > hill);
    }

    // XZ-only bands keep basalt vertical even on the exposed sides of a cliff.
    Block ridgeRock(int x, int z) {
        double band = strata.getValue(x / 14.0, z / 14.0);
        if (band > 0.38) return Blocks.BASALT;
        if (band < -0.58) return Blocks.SMOOTH_BASALT;
        if (band < -0.33) return Blocks.TUFF;
        return Blocks.DEEPSLATE;
    }

    Block surface(int x, int z, PelagicTerrain.Column c, int grade) {
        int lift = c.floor() - c.basin();
        if (grade <= 1 && lift <= 5) {
            double fissure = flow.getValue(x / FLOW_SCALE, z / FLOW_SCALE);
            double field = 0.82 * heat.getValue(x / FIELD_SCALE, z / FIELD_SCALE)
                    + 0.18 * fissure - 0.04 * lift - 0.5 * (1 - ramp(0.84, 1, c.influence()));
            if (field > FIELD_THRESHOLD && fissure > FLOW_THRESHOLD) return Blocks.MAGMA_BLOCK;
            if (field > FIELD_THRESHOLD - FIELD_MARGIN)
                return fissure > 0.24 ? Blocks.BASALT : fissure < -0.24 ? Blocks.SMOOTH_BASALT : Blocks.DEEPSLATE;
        }
        if (lift == 0) return null;
        double patch = deposits.getValue(x / 21.0, z / 21.0);
        if (c.ridge()) {
            if (grade <= 1 && lift < 10 && patch > 0.23) return Blocks.GRAVEL;
            return ridgeRock(x, z);
        }
        double layer = strata.getValue(x / 25.0, z / 25.0);
        if (grade <= 1 && patch > 0.45 && layer > 0.00) return Blocks.CLAY;
        if (grade <= 2 && patch > -0.19 + 0.17 * grade) return Blocks.GRAVEL;
        if (layer < -0.40 && grade <= 2) return Blocks.ANDESITE;
        return layer > 0.14 ? Blocks.TUFF : Blocks.DEEPSLATE;
    }
}
