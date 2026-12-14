package aquaticexpansion.entity.projectile;

import java.util.NavigableSet;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class CoralWater {
    private CoralWater() {}

    public static boolean isSubmerged(Level level, Vec3 point) {
        var block = BlockPos.containing(point);
        return point.y < surface(level, block);
    }

    public static boolean isWet(Level level, Vec3 point) {
        return isSubmerged(level, point) || level.isRainingAt(BlockPos.containing(point));
    }

    private static double surface(Level level, BlockPos block) {
        var fluid = level.getFluidState(block);
        return fluid.is(FluidTags.WATER) ? block.getY() + fluid.getHeight(level, block) : Double.NEGATIVE_INFINITY;
    }

    // Split the ray at every voxel face and test the continuous water surface in each voxel.
    static double wetFraction(Level level, Vec3 start, Vec3 end) {
        if (!isWet(level, start)) return 0;
        var cuts = new TreeSet<Double>();
        cuts.add(0.0);
        cuts.add(1.0);
        addFaces(cuts, start.x, end.x);
        addFaces(cuts, start.y, end.y);
        addFaces(cuts, start.z, end.z);
        double previous = 0;
        for (double next : cuts.tailSet(0.0, false)) {
            var cell = BlockPos.containing(start.lerp(end, (previous + next) * 0.5));
            if (!level.isRainingAt(cell)) {
                double surface = surface(level, cell);
                double rise = end.y - start.y;
                double fromY = start.y + rise * previous;
                if (fromY > surface || fromY == surface && rise >= 0) return previous;
                // A full cell ends at the next voxel face. The next interval checks the water above it.
                if (rise > 0 && surface < cell.getY() + 1.0 && start.y + rise * next >= surface) {
                    return Math.max(previous, (surface - start.y) / rise);
                }
            }
            previous = next;
        }
        return 1;
    }

    private static void addFaces(NavigableSet<Double> cuts, double from, double to) {
        for (double face = Math.floor(Math.min(from, to)) + 1; face < Math.max(from, to); face++) {
            cuts.add((face - from) / (to - from));
        }
    }
}
