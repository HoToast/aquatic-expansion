package aquaticexpansion.worldgen;

import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/** Material selection during the original noise pass and subsequent vanilla carving. */
public final class PelagicAquifer implements Aquifer {
    private final Aquifer original;
    private final PelagicTerrain terrain;
    private final int left, top, width, seaLevel;
    private final BlockState water;
    private final PelagicTerrain.Column[] columns;
    private final BlockState[] ridgeRocks;
    private boolean schedule;

    public PelagicAquifer(Aquifer original, PelagicTerrain terrain, int left, int top, int width, NoiseGeneratorSettings settings) {
        this.original = original;
        this.terrain = terrain;
        this.left = left;
        this.top = top;
        this.width = width;
        this.seaLevel = settings.seaLevel();
        this.water = settings.defaultFluid();
        this.columns = new PelagicTerrain.Column[width * width];
        this.ridgeRocks = new BlockState[columns.length];
    }

    private PelagicTerrain.Column column(int x, int z) {
        int dx = x - left, dz = z - top;
        if (dx < 0 || dz < 0 || dx >= width || dz >= width) return terrain.column(x, z);
        int index = dz * width + dx;
        if (columns[index] == null) columns[index] = terrain.column(x, z);
        return columns[index];
    }

    private BlockState ridgeRock(int x, int z) {
        int dx = x - left, dz = z - top;
        if (dx < 0 || dz < 0 || dx >= width || dz >= width) return terrain.landforms.ridgeRock(x, z).defaultBlockState();
        int index = dz * width + dx;
        if (ridgeRocks[index] == null) ridgeRocks[index] = terrain.landforms.ridgeRock(x, z).defaultBlockState();
        return ridgeRocks[index];
    }

    public int surfaceRuleEstimate(int x, int z, int originalEstimate) {
        var c = column(x, z);
        return c.influence() == 0 ? originalEstimate : Math.min(originalEstimate, c.floor() - 4);
    }

    public int sedimentStartY(int x, int z, int originalStart) {
        var c = column(x, z);
        if (c.influence() < 0.34 || !terrain.inMidnightFootprint(x, z)) return originalStart;
        // Raise only the sediment branch of the Overworld surface rules. Its native deepslate rule
        // then supplies the exposed rock. Deeper material, carvers and later ore features run normally.
        double transition = Mth.clamp((c.influence() - 0.34) / 0.20, 0.0, 1.0);
        int exposed = Math.max(originalStart, c.floor() + 1);
        return (int) Math.round(Mth.lerp(transition, originalStart, exposed));
    }

    @Override
    @Nullable
    public BlockState computeSubstance(DensityFunction.FunctionContext context, double density) {
        int y = context.blockY();
        if (y >= PelagicTerrain.LOWEST_FLOOR - 5 && (y < seaLevel || density > 0)) {
            var c = column(context.blockX(), context.blockZ());
            if (c.influence() > 0) {
                int depth = c.floor() - y;
                if (depth < 0) {
                    // Where the slope only trims the vanilla surface, its lowest water can meet an open cave.
                    // The mature basin already has a rock contact; a later carver schedules any opening itself.
                    schedule = depth == -1 && c.influence() <= 0.4;
                    return y < seaLevel ? water : Blocks.AIR.defaultBlockState();
                }
                // Fill the entire new relief above the original basin, including where the
                // vanilla density would leave caves. Preserve the old rock contact below it.
                if (y > c.basin()) {
                    schedule = false;
                    return c.ridge() ? ridgeRock(context.blockX(), context.blockZ())
                            : Blocks.DEEPSLATE.defaultBlockState();
                }
                depth = c.basin() - y;
                // A thin rock roof where the mature basin intersects a noise cave. Deeper rock, ores and voids
                // retain their original density. Configured carvers can still open and flood a cave mouth.
                if (depth < 4 && c.influence() > 0.4 && context instanceof NoiseChunk
                        && (depth < (c.influence() - 0.4) * 7
                            || (c.basin() < 0 && terrain.inMidnightFootprint(context.blockX(), context.blockZ())))) {
                    schedule = false;
                    return null;
                }
                if (!(context instanceof NoiseChunk) && depth <= 4 && c.influence() > 0.4 && density <= 0 && y < seaLevel) {
                    // Preserve two layers of rock under shallow flooded notches. A carver
                    // cutting through the whole roof otherwise strands air under source water.
                    if (depth >= 2 && y < 0 && terrain.inMidnightFootprint(context.blockX(), context.blockZ())) {
                        schedule = false;
                        return Blocks.DEEPSLATE.defaultBlockState();
                    }
                    schedule = true;
                    return water;
                }
            }
        }
        BlockState material = original.computeSubstance(context, density);
        schedule = original.shouldScheduleFluidUpdate();
        return material;
    }

    @Override
    public boolean shouldScheduleFluidUpdate() {
        return schedule;
    }
}
