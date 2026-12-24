package aquaticexpansion.entity.fish;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class SchoolingBehavior {
    private static final double NEAR = 1.5;
    private static final double CLOSE_IN = 4.0;
    private static final double CATCH_UP = 7.0;
    private static final double EMERGENCY = 12.0;
    private static final double LOADED_RANGE = 24.0;
    private static final int ELECTION_INTERVAL = 16;
    private static final int SNAPSHOT_INTERVAL = 10;
    private static final int STEERING_INTERVAL = 3;
    private static final int PATH_INTERVAL = 8;
    private static final int BLOCKED_PATH_INTERVAL = 16;

    private final AbstractSchoolingMarineFish fish;
    private final Tuning tuning;
    @Nullable private UUID replacementId;
    @Nullable private Snapshot snapshot;
    @Nullable private WaterFleeGoal.Threat sighting;
    private long nextElection;
    private long nextSnapshot;

    SchoolingBehavior(AbstractSchoolingMarineFish fish, Tuning tuning) {
        this.fish = fish;
        this.tuning = tuning;
    }

    AbstractSchoolingMarineFish leader() {
        UUID school = fish.schoolId();
        if (fish.getUUID().equals(school) || !(fish.level() instanceof ServerLevel server)) {
            return fish;
        }
        if (server.getEntity(school) instanceof AbstractSchoolingMarineFish original && eligible(original)) {
            return original;
        }
        var replacement = replacementId != null
                && server.getEntity(replacementId) instanceof AbstractSchoolingMarineFish candidate && eligible(candidate)
                ? candidate : null;
        if (replacement != null) {
            var elected = replacement.schooling().replacementId;
            if (elected != null && server.getEntity(elected) instanceof AbstractSchoolingMarineFish candidate
                    && eligible(candidate)) {
                replacementId = elected;
                return candidate;
            }
            return replacement;
        }
        long now = server.getGameTime();
        if (now >= nextElection) {
            nextElection = now + ELECTION_INTERVAL;
            // Every fallback points to a lower UUID, so partial groups cannot form a follow cycle.
            replacement = nearbySchoolmates().stream().filter(member -> member.getUUID().compareTo(fish.getUUID()) < 0)
                    .min(Comparator.comparing(AbstractSchoolingMarineFish::getUUID)).orElse(null);
            replacementId = replacement == null ? null : replacement.getUUID();
        }
        return replacement != null ? replacement : fish;
    }

    @Nullable
    WaterFleeGoal.Threat shareSighting(@Nullable WaterFleeGoal.Threat local) {
        var leader = leader();
        var school = leader.schooling();
        if (school == null || fish.distanceToSqr(leader) > EMERGENCY * EMERGENCY) {
            return local;
        }
        long now = fish.level().getGameTime();
        var shared = school.sighting;
        if (local != null && (shared == null || local.expiresAt() > shared.expiresAt())) {
            school.sighting = local;
        }
        if (local != null) {
            return local;
        }
        return shared != null && shared.expiresAt() > now ? shared : null;
    }

    @Nullable
    Vec3 escapeHeading(Vec3 source) {
        var leader = leader();
        if (fish.distanceToSqr(leader) > EMERGENCY * EMERGENCY) {
            return null;
        }
        Vec3 common = horizontal(leader.position().subtract(source)).normalize();
        Vec3 local = horizontal(fish.position().subtract(source)).normalize();
        // On the other side of the predator, choose local safety rather than crossing it.
        return common.dot(local) > 0.25 ? common : null;
    }

    private boolean eligible(AbstractSchoolingMarineFish other) {
        return other.getType() == fish.getType() && other != fish
                && other.isAlive() && other.isInWater() && fish.schoolId().equals(other.schoolId())
                && fish.distanceToSqr(other) <= LOADED_RANGE * LOADED_RANGE;
    }

    private List<AbstractSchoolingMarineFish> nearbySchoolmates() {
        return fish.level().getEntitiesOfClass(AbstractSchoolingMarineFish.class,
                fish.getBoundingBox().inflate(LOADED_RANGE), this::eligible);
    }

    private Snapshot snapshot() {
        long now = fish.level().getGameTime();
        if (snapshot != null && now < nextSnapshot) {
            return snapshot;
        }
        nextSnapshot = now + SNAPSHOT_INTERVAL;
        Vec3 heading = horizontal(fish.getDeltaMovement());
        heading = heading.lengthSqr() > 0.0025 ? heading.normalize() : Vec3.directionFromRotation(0, fish.getYRot());
        if (snapshot != null && snapshot.heading().dot(heading) > -0.25) {
            heading = snapshot.heading().lerp(heading, tuning.headingResponse()).normalize();
        }
        List<AbstractSchoolingMarineFish> members = fish.hasSchoolIdentity() ? nearbySchoolmates() : List.of();
        members = members.stream().sorted(Comparator.comparing(AbstractSchoolingMarineFish::getUUID))
                .limit(fish.getMaxSpawnClusterSize() - 1).toList();
        long behind = members.stream().filter(member -> fish.distanceToSqr(member) > CLOSE_IN * CLOSE_IN).count();
        snapshot = new Snapshot(heading, members.stream().map(AbstractSchoolingMarineFish::getUUID).toList(),
                behind * 2 > members.size() ? 0.72 : 1.0);
        return snapshot;
    }

    private Vec3 formationSlot(AbstractSchoolingMarineFish leader, Snapshot group, Vec3 forward) {
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        int slot = group.members().indexOf(fish.getUUID());
        if (slot < 0) {
            slot = Math.floorMod(fish.getUUID().hashCode(), Math.max(1, fish.getMaxSpawnClusterSize() - 1));
        }
        int row = slot / 3;
        int lane = slot % 3 - 1;
        double spacing = tuning.spacing();
        return leader.position().subtract(forward.scale(spacing * (row + 1)))
                .add(right.scale(lane * spacing)).add(0, row == 1 ? 0.45 : 0, 0);
    }

    private Vec3 followTarget(AbstractSchoolingMarineFish leader, Snapshot group, Vec3 slot, Vec3 heading, double gap) {
        Vec3 velocity = leader.getDeltaMovement();
        boolean moving = velocity.horizontalDistanceSqr() >= 0.0025;
        // A trailing fish needs to intercept a moving slot during the interval before its next path update.
        // Recover close to the leader before trying to occupy a distant row again.
        Vec3 target = gap > CLOSE_IN ? leader.position().lerp(slot, 0.30) : slot;
        if (moving) {
            target = target.add(velocity.scale(tuning.lookAhead()));
        }
        if (moving && gap <= CLOSE_IN) {
            // Turn with the leader even when rotating the formation puts a slot behind this fish.
            Vec3 correction = slot.subtract(fish.position()).scale(0.38);
            double ahead = 0.9 + velocity.horizontalDistance() * tuning.lookAhead();
            double along = correction.dot(heading);
            double forwardStep = Math.max(0.65, ahead + along);
            target = fish.position().add(correction.subtract(heading.scale(along)))
                    .add(heading.scale(forwardStep)).add(0, velocity.y * 6, 0);
        }
        Vec3 separation = Vec3.ZERO;
        if (gap <= CATCH_UP && fish.level() instanceof ServerLevel server) {
            double spacing = tuning.spacing();
            for (UUID member : group.members()) {
                if (server.getEntity(member) instanceof AbstractSchoolingMarineFish other && eligible(other)) {
                    separation = separation.add(repulsion(other, spacing));
                }
            }
            separation = separation.add(repulsion(leader, spacing));
        }
        return target.add(separation.scale(0.55));
    }

    private Vec3 repulsion(AbstractSchoolingMarineFish other, double spacing) {
        Vec3 away = fish.position().subtract(other.position());
        double distance = away.length();
        return distance > 0.01 && distance < spacing ? away.scale((spacing - distance) / distance) : Vec3.ZERO;
    }

    private static Vec3 horizontal(Vec3 vector) {
        return new Vec3(vector.x, 0.0, vector.z);
    }

    Goal leaderGoal(Goal cruise) {
        return new Goal() {
            {
                setFlags(EnumSet.of(Flag.MOVE));
            }

            @Override
            public boolean canUse() {
                return fish.isInWater() && leader() == fish && cruise.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return fish.isInWater() && leader() == fish && cruise.canContinueToUse();
            }

            @Override
            public void start() {
                cruise.start();
                tick();
            }

            @Override
            public void tick() {
                fish.getNavigation().setSpeedModifier(snapshot().cruisePace());
            }

            @Override
            public void stop() {
                cruise.stop();
            }
        };
    }

    Goal followGoal() {
        return new FollowGoal();
    }

    private final class FollowGoal extends Goal {
        private long nextPath;
        private long nextSteering;
        @Nullable private BlockPos destination;
        private boolean blocked;

        private FollowGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Nullable
        private AbstractSchoolingMarineFish followableLeader() {
            var leader = leader();
            return fish.isInWater() && leader != fish && leader.schooling() != null
                    && PelagicDepth.canFollowLeader(fish, leader) ? leader : null;
        }

        @Override
        public boolean canUse() {
            return followableLeader() != null;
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
            // Stagger path work when an entire pack spawns or regroups on the same tick.
            nextPath = fish.level().getGameTime() + Math.floorMod(fish.getUUID().hashCode(), PATH_INTERVAL);
        }

        @Override
        public void tick() {
            var leader = followableLeader();
            if (leader == null) {
                return;
            }
            long now = fish.level().getGameTime();
            var navigation = (SchoolNavigation) fish.getNavigation();
            boolean pathDue = now >= nextPath;
            double gapSquared = fish.distanceToSqr(leader);
            // Close followers can refresh a clear steering target without restarting pathfinding.
            if (!pathDue && (!navigation.isSteeringDirectly() || now < nextSteering
                    || gapSquared > CLOSE_IN * CLOSE_IN)) {
                return;
            }
            if (pathDue) {
                nextPath = now + PATH_INTERVAL;
            }
            nextSteering = now + STEERING_INTERVAL;
            var group = leader.schooling().snapshot();
            double gap = Math.sqrt(gapSquared);
            Vec3 velocity = leader.getDeltaMovement();
            boolean moving = velocity.horizontalDistanceSqr() >= 0.0025;
            // Membership is cached for ten ticks. Steering uses the current direction on a turn.
            Vec3 heading = moving ? horizontal(velocity).normalize() : group.heading();
            Vec3 slot = formationSlot(leader, group, heading);
            var aim = blocked ? leader.position() : followTarget(leader, group, slot, heading, gap);
            var target = PelagicDepth.cruiseTarget(fish, aim);
            double slotError = slot.subtract(fish.position()).dot(heading);
            double speed = followSpeed(gap, group.cruisePace(), slotError, moving);
            if (target == null || (gap <= CLOSE_IN && !moving && fish.distanceToSqr(target) < 0.65 * 0.65)) {
                navigation.stop();
                return;
            }
            if (canSwimDirectly(navigation, target)) {
                navigation.steerTo(target, speed);
                destination = null;
                blocked = false;
                return;
            }
            if (navigation.isSteeringDirectly()) {
                navigation.stop();
            }
            if (!pathDue) {
                return;
            }
            BlockPos waypoint = BlockPos.containing(target);
            // A rotating formation can put the slot inside a wall or above the surface.
            // Use this path budget to follow the leader through water instead of idling until the retry.
            if (!isWaterWaypoint(waypoint)) {
                waypoint = leader.blockPosition();
            }
            Path current = navigation.getPath();
            navigation.setSpeedModifier(followSpeed(detourGap(leader, gap, current), group.cruisePace(), slotError, moving));
            if (!navigation.isDone() && destination != null && destination.distSqr(waypoint) <= 1.0) {
                return;
            }
            if (isWaterWaypoint(waypoint)) {
                Path path = navigation.createPath(waypoint, 0);
                if (safeRoute(path, waypoint) && navigation.moveToFormation(path,
                        followSpeed(detourGap(leader, gap, path), group.cruisePace(), slotError, moving))) {
                    destination = waypoint;
                    blocked = false;
                    return;
                }
            }
            // Alternate with the leader's position if a slot falls in a wall or above the water.
            blocked = !blocked;
            nextPath = now + BLOCKED_PATH_INTERVAL;
        }

        private boolean isWaterWaypoint(BlockPos pos) {
            return fish.level().hasChunkAt(pos) && fish.level().getFluidState(pos).is(FluidTags.WATER);
        }

        private double detourGap(AbstractSchoolingMarineFish leader, double gap, @Nullable Path path) {
            if (gap <= CLOSE_IN || path == null || path.isDone()) {
                return gap;
            }
            // A fish around a corner has farther to go than its direct distance to the leader.
            Vec3 next = path.getNextEntityPos(fish);
            Vec3 end = path.getEntityPosAtNode(fish, path.getNodeCount() - 1);
            double length = path.getEndNode().walkedDistance - path.getNextNode().walkedDistance;
            return Math.max(gap, fish.position().distanceTo(next) + length + end.distanceTo(leader.position()));
        }

        private boolean canSwimDirectly(SchoolNavigation navigation, Vec3 target) {
            Vec3 delta = target.subtract(fish.position());
            if (delta.lengthSqr() > CATCH_UP * CATCH_UP || delta.lengthSqr() < 0.04) {
                return false;
            }
            if (!navigation.hasClearance(target)) {
                return false;
            }
            int samples = (int) Math.ceil(delta.length());
            for (int sample = 1; sample <= samples; sample++) {
                BlockPos pos = BlockPos.containing(fish.position().add(delta.scale((double) sample / samples)));
                if (!fish.level().getFluidState(pos).is(FluidTags.WATER)
                        || !fish.allowsSchoolWaypoint(pos)) {
                    return false;
                }
            }
            return true;
        }

        private boolean safeRoute(@Nullable Path path, BlockPos waypoint) {
            if (path == null || path.getEndNode() == null || (!path.canReach()
                    && path.getEndNode().asBlockPos().distSqr(waypoint) + 4 >= fish.blockPosition().distSqr(waypoint))) {
                return false;
            }
            for (int index = path.getNextNodeIndex(); index < path.getNodeCount(); index++) {
                var node = path.getNode(index);
                if (!fish.allowsSchoolWaypoint(node.asBlockPos())) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public void stop() {
            fish.getNavigation().stop();
            destination = null;
            blocked = false;
        }
    }

    private static double followSpeed(double gap, double leaderPace, double slotError, boolean moving) {
        if (gap <= CLOSE_IN) {
            double cap = gap <= NEAR ? 1.04 : 1.18;
            return moving ? Mth.clamp(leaderPace + slotError * 0.16, 0.48, cap) : 0.82;
        }
        if (gap <= CATCH_UP) {
            return 1.22;
        }
        return gap <= EMERGENCY ? 1.38 : 1.55;
    }

    record Tuning(double spacing, double lookAhead, double headingResponse) { }

    private record Snapshot(Vec3 heading, List<UUID> members, double cruisePace) { }

    // In clear water keep fractional waypoints, with the same MoveControl and propulsion as water paths.
    static final class SchoolNavigation extends WaterBoundPathNavigation {
        @Nullable private Vec3 directTarget;
        private double directSpeed;
        private boolean formationPath;

        SchoolNavigation(AbstractSchoolingMarineFish fish, Level level) {
            super(fish, level);
        }

        void steerTo(Vec3 target, double speed) {
            if (directTarget == null) {
                super.stop();
            }
            formationPath = false;
            directTarget = target;
            directSpeed = speed;
        }

        boolean isSteeringDirectly() {
            return directTarget != null;
        }

        private boolean hasClearance(Vec3 target) {
            AABB corridor = mob.getBoundingBox().expandTowards(target.subtract(mob.position())).deflate(1.0E-4);
            return level.hasChunksAt(BlockPos.containing(corridor.minX, corridor.minY, corridor.minZ),
                    BlockPos.containing(corridor.maxX, corridor.maxY, corridor.maxZ))
                    && !level.getBlockCollisions(mob, corridor).iterator().hasNext();
        }

        @Override
        protected void followThePath() {
            if (!formationPath) {
                super.followThePath();
                return;
            }
            Path following = path;
            int previous = following.getNextNodeIndex();
            super.followThePath();
            // Vanilla can advance within a full block vertically. Finish climbing before cutting a submerged corner.
            if (following == path && !following.isDone() && following.getNextNodeIndex() != previous
                    && !hasClearance(following.getNextEntityPos(mob))) {
                following.setNextNodeIndex(previous);
            }
        }

        @Override
        public void tick() {
            if (directTarget == null) {
                super.tick();
            } else {
                mob.getMoveControl().setWantedPosition(directTarget.x, directTarget.y, directTarget.z, directSpeed);
            }
        }

        @Override
        public boolean isDone() {
            return directTarget == null && super.isDone();
        }

        @Nullable
        @Override
        public BlockPos getTargetPos() {
            return directTarget == null ? super.getTargetPos() : BlockPos.containing(directTarget);
        }

        @Override
        public boolean moveTo(@Nullable Path path, double speed) {
            directTarget = null;
            formationPath = false;
            return super.moveTo(path, speed);
        }

        boolean moveToFormation(Path path, double speed) {
            formationPath = moveTo(path, speed);
            return formationPath;
        }

        @Override
        public void stop() {
            directTarget = null;
            formationPath = false;
            super.stop();
        }
    }
}
