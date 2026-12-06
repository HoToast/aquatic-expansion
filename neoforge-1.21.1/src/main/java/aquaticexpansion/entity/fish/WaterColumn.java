package aquaticexpansion.entity.fish;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;

final class WaterColumn {
    private static final int DEEP_WATER_DEPTH = 9;

    private WaterColumn() {
    }

    static boolean isDeep(BlockGetter level, BlockPos origin) {
        if (!level.getFluidState(origin).is(FluidTags.WATER)) {
            return false;
        }

        // Count just enough connected water to classify this column, regardless of ocean depth.
        BlockPos.MutableBlockPos cursor = origin.mutable();
        int depth = 1;
        while (depth < DEEP_WATER_DEPTH && level.getFluidState(cursor.move(Direction.UP)).is(FluidTags.WATER)) {
            depth++;
        }
        cursor.set(origin);
        while (depth < DEEP_WATER_DEPTH && level.getFluidState(cursor.move(Direction.DOWN)).is(FluidTags.WATER)) {
            depth++;
        }
        return depth == DEEP_WATER_DEPTH;
    }
}
