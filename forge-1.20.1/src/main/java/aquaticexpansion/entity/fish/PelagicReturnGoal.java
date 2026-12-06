package aquaticexpansion.entity.fish;

import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.level.pathfinder.Path;

final class PelagicReturnGoal extends Goal {
    private static final int DOLPHIN_BREATH_AIR = 140;
    private final PathfinderMob mob;
    private final int safeY;
    @Nullable private Path path;
    private int releaseY;
    private long nextCheck;
    private long replanAt;

    PelagicReturnGoal(PathfinderMob mob) {
        this.mob = mob;
        safeY = 8 + Math.floorMod(mob.getUUID().hashCode(), 4);
        setFlags(EnumSet.of(Flag.MOVE));
    }

    private boolean canSteer() {
        return mob.isInWater() && (!(mob instanceof Dolphin) || mob.getAirSupply() >= DOLPHIN_BREATH_AIR);
    }

    @Override
    public boolean canUse() {
        int y = mob.getBlockY();
        long now = mob.level().getGameTime();
        if (y >= PelagicDepth.BUFFER_TOP || !canSteer() || now < nextCheck) {
            return false;
        }
        nextCheck = now + 5;
        BlockPos destination = mob.getNavigation().isDone() ? null : mob.getNavigation().getTargetPos();
        boolean descending = mob.getDeltaMovement().y < -0.02;
        if (y >= 0 && !(y <= safeY - 6 && descending)
                && !(destination != null && destination.getY() < y
                && PelagicDepth.preferShallower(mob, destination).getY() > destination.getY())) {
            return false;
        }
        if (!PelagicDepth.pairedColumn(mob.level(), mob.blockPosition())) {
            return false;
        }
        releaseY = Math.max(safeY, y + 2);
        path = findPath();
        if (path == null) {
            nextCheck = now + 20;
        }
        return path != null;
    }

    @Override
    public void start() {
        if (mob.getTarget() != null && PelagicDepth.unsafeTarget(mob, mob.getTarget())) {
            mob.setTarget(null);
        }
        mob.getNavigation().moveTo(path, 1.0);
        replanAt = mob.level().getGameTime() + 60;
    }

    @Override
    public boolean canContinueToUse() {
        return path != null && canSteer() && mob.getY() < releaseY
                && PelagicDepth.pairedColumn(mob.level(), mob.blockPosition());
    }

    @Override
    public void tick() {
        if (mob.getNavigation().isDone() || mob.level().getGameTime() >= replanAt) {
            path = findPath();
            if (path != null) {
                mob.getNavigation().moveTo(path, 1.0);
            }
            replanAt = mob.level().getGameTime() + 60;
        }
    }

    @Nullable
    private Path findPath() {
        var origin = mob.blockPosition();
        var random = mob.getRandom();
        double angle = random.nextDouble() * 2 * Math.PI;
        for (int i = 0; i < 5; i++) {
            // Lower, lateral alternatives let a fish navigate around an overhang.
            int rise = i < 3 ? Math.min(8, Math.max(2, releaseY + 1 - origin.getY())) : 1;
            int radius = 4 + random.nextInt(4);
            BlockPos to = origin.offset((int) Math.round(radius * Math.cos(angle)), rise,
                    (int) Math.round(radius * Math.sin(angle)));
            angle += 2.4;
            if (mob.level().hasChunkAt(to) && mob.level().getFluidState(to).is(FluidTags.WATER)) {
                Path route = mob.getNavigation().createPath(to, 0);
                if (route != null && route.canReach()) {
                    return route;
                }
            }
        }
        return null;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        path = null;
        nextCheck = mob.level().getGameTime() + 8;
    }
}
