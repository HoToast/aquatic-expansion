package aquaticexpansion.entity.fish;

import net.minecraft.world.level.pathfinder.PathfindingContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.Target;
import net.minecraft.world.phys.Vec3;

final class SeabedNavigation extends PathNavigation {
    private static final double WAYPOINT_TOLERANCE = 0.025;

    private final boolean allowLand;

    SeabedNavigation(Mob mob, Level level) {
        this(mob, level, false);
    }

    SeabedNavigation(Mob mob, Level level, boolean allowLand) {
        super(mob, level);
        this.allowLand = allowLand;
    }

    static boolean hasSeabed(BlockGetter level, BlockPos pos) {
        return hasCrawlSurface(level, pos, false);
    }

    static boolean hasCrawlSurface(BlockGetter level, BlockPos pos, boolean allowLand) {
        BlockPos floor = pos.below();
        return hasCrawlSpace(level, pos, allowLand)
                && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP);
    }

    private static boolean hasCrawlSpace(BlockGetter level, BlockPos pos, boolean allowLand) {
        var fluid = level.getFluidState(pos);
        return (fluid.is(FluidTags.WATER) || (allowLand && fluid.isEmpty()))
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator = new SeabedNodes();
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }

    @Override
    protected Vec3 getTempMobPos() {
        return mob.position();
    }

    @Override
    protected boolean canUpdatePath() {
        return mob.isInWater() || (allowLand && mob.onGround());
    }

    @Override
    protected void followThePath() {
        Vec3 position = mob.position();
        Vec3 next = path.getNextEntityPos(mob);
        // Center the crab in narrow cells before turning or stepping down.
        if (mob instanceof BurrowingCrab && level.getBlockState(BlockPos.containing(next).below()).is(net.minecraft.world.level.block.Blocks.MUD)) {
            next = next.add(0, -0.125, 0);
        }
        if (position.distanceToSqr(next) < WAYPOINT_TOLERANCE * WAYPOINT_TOLERANCE) {
            path.advance();
        }
        doStuckDetection(position);
    }

    private final class SeabedNodes extends NodeEvaluator {
        @Override
        public Node getStart() {
            return walkableNode(mob instanceof BurrowingCrab && mob.onGround() ? mob.getOnPos().above() : mob.blockPosition());
        }

        @Override
        public Target getTarget(double x, double y, double z) {
            return getTargetNodeAt(x, y, z);
        }

        @Override
        public int getNeighbors(Node[] neighbors, Node current) {
            BlockPos origin = new BlockPos(current.x, current.y, current.z);
            int count = 0;
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos adjacent = origin.relative(direction);
                Node neighbor = walkableNode(adjacent);
                if (neighbor == null && level.getBlockState(origin.above())
                        .getCollisionShape(level, origin.above()).isEmpty()) {
                    neighbor = walkableNode(adjacent.above());
                }
                if (neighbor == null && hasCrawlSpace(level, adjacent, allowLand)) {
                    neighbor = walkableNode(adjacent.below());
                }
                if (neighbor != null && !neighbor.closed) {
                    neighbors[count++] = neighbor;
                }
            }
            return count;
        }

        private Node walkableNode(BlockPos pos) {
            if (!supports(level, pos)) {
                return null;
            }
            Node node = getNode(pos);
            node.type = PathType.WALKABLE;
            return node;
        }

        @Override
        public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
            return getPathType(context, x, y, z);
        }

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            return supports(level, new BlockPos(x, y, z))
                    ? PathType.WALKABLE : PathType.BLOCKED;
        }

        private boolean supports(BlockGetter blocks, BlockPos pos) {
            return SeabedNavigation.this.mob instanceof BurrowingCrab
                    ? BurrowingCrab.crawlCell(blocks, pos, allowLand)
                    : hasCrawlSurface(blocks, pos, allowLand);
        }
    }
}
