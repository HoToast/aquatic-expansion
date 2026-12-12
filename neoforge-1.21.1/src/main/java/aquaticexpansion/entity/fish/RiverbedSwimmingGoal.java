package aquaticexpansion.entity.fish;

import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class RiverbedSwimmingGoal extends RandomSwimmingGoal {
    private static final int PATROL_INTERVAL = 40;
    private static final float BOTTOM_PATROL_CHANCE = 0.70F;
    private static final int PATROL_RADIUS = 8;
    private static final int PATROL_DEPTH = 10;
    private static final int PATROL_SAMPLES = 8;

    private final AbstractMarineFish fish;
    private final BooleanSupplier canPatrol;

    RiverbedSwimmingGoal(AbstractMarineFish fish, double speed, BooleanSupplier canPatrol) {
        super(fish, speed, PATROL_INTERVAL);
        this.fish = fish;
        this.canPatrol = canPatrol;
    }

    @Override
    public boolean canUse() {
        return canPatrol.getAsBoolean() && super.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        return canPatrol.getAsBoolean() && super.canContinueToUse();
    }

    @Nullable
    @Override
    protected Vec3 getPosition() {
        RandomSource random = fish.getRandom();
        if (random.nextFloat() < BOTTOM_PATROL_CHANCE) {
            BlockPos origin = fish.blockPosition();
            for (int attempt = 0; attempt < PATROL_SAMPLES; attempt++) {
                BlockPos bed = riverbedBelow(fish.level(), sampleColumn(random, origin, PATROL_RADIUS), PATROL_DEPTH);
                if (bed == null) {
                    continue;
                }
                BlockPos target = bed.above(random.nextIntBetweenInclusive(1, 3));
                Vec3 destination = Vec3.atBottomCenterOf(target);
                if (destination.distanceToSqr(fish.position()) >= 1 && hasSwimSpace(fish, target)) {
                    return destination;
                }
            }
        }
        return super.getPosition();
    }

    static BlockPos sampleColumn(RandomSource random, BlockPos origin, int radius) {
        return origin.offset(random.nextIntBetweenInclusive(-radius, radius), random.nextIntBetweenInclusive(-2, 2),
                random.nextIntBetweenInclusive(-radius, radius));
    }

    @Nullable
    static BlockPos riverbedBelow(Level level, BlockPos start, int depth) {
        if (!level.hasChunkAt(start) || !level.getFluidState(start).is(FluidTags.WATER)) {
            return null;
        }
        BlockPos.MutableBlockPos below = start.mutable();
        for (int i = 0; i < depth; i++) {
            below.move(Direction.DOWN);
            if (!level.getFluidState(below).is(FluidTags.WATER)) {
                return level.getBlockState(below).getCollisionShape(level, below).isEmpty() ? null : below.immutable();
            }
        }
        return null;
    }

    static boolean hasSwimSpace(AbstractMarineFish fish, BlockPos pos) {
        Level level = fish.level();
        var fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) && fluid.getHeight(level, pos) >= fish.getBbHeight()
                && level.noCollision(fish, fish.getBoundingBox().move(Vec3.atBottomCenterOf(pos).subtract(fish.position())));
    }
}
