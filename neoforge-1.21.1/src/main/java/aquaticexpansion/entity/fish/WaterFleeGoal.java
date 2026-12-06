package aquaticexpansion.entity.fish;

import java.util.EnumSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.RandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.Vec3;

class WaterFleeGoal extends Goal {
    private static final int PATH_RETRY_TICKS = 10;
    private static final int PATH_ATTEMPTS = 4;

    private final AbstractMarineFish fish;
    private final double speedModifier;
    private final Supplier<Threat> activeThreat;
    private final Consumer<Boolean> onRunningChanged;
    @Nullable
    private Threat lastThreat;
    private long nextPathTick;

    WaterFleeGoal(AbstractMarineFish fish, double cruiseSpeedModifier, double fleeSpeedRatio,
                  Supplier<Threat> activeThreat,
                  Consumer<Boolean> onRunningChanged) {
        this.fish = fish;
        this.speedModifier = cruiseSpeedModifier * fleeSpeedRatio;
        this.activeThreat = activeThreat;
        this.onRunningChanged = onRunningChanged;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return fish.isInWater() && activeThreat.get() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        onRunningChanged.accept(true);
    }

    @Override
    public void tick() {
        Threat threat = activeThreat.get();
        if (threat == null) {
            return;
        }
        long gameTime = fish.level().getGameTime();
        if (threat != lastThreat || (fish.getNavigation().isDone() && gameTime >= nextPathTick)) {
            lastThreat = threat;
            nextPathTick = gameTime + PATH_RETRY_TICKS;
            fish.getNavigation().stop();
            findEscapePath(threat.source());
        }
    }

    @Override
    public void stop() {
        fish.getNavigation().stop();
        lastThreat = null;
        onRunningChanged.accept(false);
    }

    private void findEscapePath(Vec3 source) {
        double currentDistance = fish.distanceToSqr(source);
        Vec3 away = fish.position().subtract(source);
        Vec3 preferredHeading = preferredEscapeHeading(source);
        for (int attempt = 0; attempt < PATH_ATTEMPTS; attempt++) {
            boolean coordinated = preferredHeading != null && attempt < PATH_ATTEMPTS / 2;
            Vec3 direction = coordinated ? preferredHeading : away;
            double spread = coordinated ? Math.PI / 5 : Math.PI / 2;
            Vec3 target = RandomPos.generateRandomPos(() -> sampleWaterPosition(direction, spread),
                    pos -> Vec3.atBottomCenterOf(pos).distanceToSqr(source));
            if (target == null || target.distanceToSqr(source) <= currentDistance) {
                continue;
            }
            Path path = fish.getNavigation().createPath(BlockPos.containing(target), 0);
            if (path != null && path.canReach() && !path.isDone()
                    && fish.getNavigation().moveTo(path, speedModifier)) {
                return;
            }
        }

        // A short route can still work around the wall that blocked all of the longer samples.
        Vec3 heading = away.normalize();
        for (int distance = 5; distance >= 2; distance--) {
            BlockPos target = PelagicDepth.preferShallower(fish, BlockPos.containing(fish.position().add(heading.scale(distance))));
            if (target.equals(fish.blockPosition()) || !isWaterWaypoint(target)
                    || Vec3.atBottomCenterOf(target).distanceToSqr(source) <= currentDistance) continue;
            Path path = fish.getNavigation().createPath(target, 0);
            if (path != null && path.canReach() && !path.isDone()
                    && fish.getNavigation().moveTo(path, speedModifier)) return;
        }
    }

    @Nullable
    protected Vec3 preferredEscapeHeading(Vec3 source) {
        return null;
    }

    @Nullable
    private BlockPos sampleWaterPosition(Vec3 away, double spread) {
        BlockPos offset = RandomPos.generateRandomDirectionWithinRadians(fish.getRandom(), 10, 7, 0,
                away.x, away.z, spread);
        if (offset == null) {
            return null;
        }
        BlockPos pos = PelagicDepth.preferShallower(fish, fish.blockPosition().offset(offset));
        return isWaterWaypoint(pos) ? pos : null;
    }

    private boolean isWaterWaypoint(BlockPos pos) {
        return fish.level().hasChunkAt(pos) && fish.level().getFluidState(pos).is(FluidTags.WATER)
                && fish.level().getBlockState(pos).isPathfindable(PathComputationType.WATER);
    }

    record Threat(Vec3 source, long expiresAt) {
    }
}
