package aquaticexpansion.entity.fish;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.PelagicBiomes;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class PelagicDepth {
    static final int BUFFER_TOP = 12;
    private static final int SHALLOW_TURN_Y = 4;
    private static final double DESCENT_FRACTION = 0.6;

    private PelagicDepth() {}

    private static boolean participates(Entity mob) {
        return mob instanceof Mackerel || mob instanceof SkipjackTuna || mob instanceof Cuttlefish
                || mob instanceof Barracuda || mob instanceof Sailfish || mob instanceof ShortfinMakoShark
                || mob instanceof Tuna
                || mob.getType() == EntityType.COD || mob.getType() == EntityType.DOLPHIN;
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD
                && event.getEntity() instanceof PathfinderMob mob && participates(mob)
                && mob.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof PelagicReturnGoal)) {
            // Injury flight and retaliation can interrupt recovery; dolphins explicitly yield to breathing.
            int priority = mob.getType() == EntityType.DOLPHIN ? 0 : 1;
            mob.goalSelector.addGoal(priority, new PelagicReturnGoal(mob));
        }
    }

    static boolean pairedColumn(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server) || level.dimension() != Level.OVERWORLD) {
            return false;
        }
        int x = QuartPos.fromBlock(pos.getX());
        int z = QuartPos.fromBlock(pos.getZ());
        var chunk = server.getChunkSource().getChunkNow(QuartPos.toSection(x), QuartPos.toSection(z));
        return chunk != null && chunk.getNoiseBiome(x, QuartPos.fromBlock(0), z).is(PelagicBiomes.PELAGIC_OCEAN)
                && chunk.getNoiseBiome(x, QuartPos.fromBlock(-1), z).is(PelagicBiomes.MIDNIGHT_ZONE);
    }

    static boolean unsafeTarget(Entity mob, Entity target) {
        return participates(mob) && (inMidnight(target) || target instanceof FlashlightFish
                && target.getY() < 0 && target.level().getBiome(target.blockPosition()).is(PelagicBiomes.MIDNIGHT_ZONE));
    }

    static boolean allowsPursuitPath(Entity target, Path path) {
        if (!(target instanceof FlashlightFish)) {
            return true;
        }
        var level = target.level();
        boolean pelagic = pairedColumn(level, target.blockPosition());
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            BlockPos pos = path.getNode(i).asBlockPos();
            if (pos.getY() < 0 && (pelagic || pairedColumn(level, pos)
                    || (level.hasChunkAt(pos) && level.getBiome(pos).is(PelagicBiomes.MIDNIGHT_ZONE)))) {
                return false;
            }
        }
        return true;
    }

    static boolean canFollowLeader(Entity follower, Entity leader) {
        // A follower just below a stationary leader may already be within the school's stopping distance.
        return !participates(follower) || (!inMidnight(follower) && !inMidnight(leader));
    }

    private static boolean inMidnight(Entity entity) {
        return entity.getY() < 0 && pairedColumn(entity.level(), entity.blockPosition());
    }

    // Keep the horizontal escape/patrol heading. Gradually attenuate descent from Y=12 down to Y=4.
    static BlockPos preferShallower(PathfinderMob mob, BlockPos pos) {
        int y = mob.getBlockY();
        if (pos.getY() >= BUFFER_TOP || (y >= BUFFER_TOP && pos.getY() >= 0) || !participates(mob)
                || !pairedColumn(mob.level(), pos)) {
            return pos;
        }
        int floor = y < SHALLOW_TURN_Y ? y + 2 : y - (int) Math.ceil((y - SHALLOW_TURN_Y) * DESCENT_FRACTION);
        return pos.getY() < floor ? pos.atY(Math.min(BUFFER_TOP, floor)) : pos;
    }

    @Nullable
    public static Vec3 cruiseTarget(PathfinderMob mob, @Nullable Vec3 candidate) {
        if (candidate == null || candidate.y >= BUFFER_TOP || (mob.getY() >= BUFFER_TOP && candidate.y >= 0)) {
            return candidate;
        }
        BlockPos original = BlockPos.containing(candidate);
        BlockPos adjusted = preferShallower(mob, original);
        if (original.equals(adjusted)) {
            return candidate;
        }
        return mob.level().getFluidState(adjusted).is(FluidTags.WATER)
                ? new Vec3(candidate.x, adjusted.getY() + 0.5, candidate.z) : null;
    }

    static RandomSwimmingGoal cruise(PathfinderMob mob, double speed, int interval) {
        return new RandomSwimmingGoal(mob, speed, interval) {
            @Override
            protected Vec3 getPosition() {
                return cruiseTarget(mob, super.getPosition());
            }
        };
    }
}
