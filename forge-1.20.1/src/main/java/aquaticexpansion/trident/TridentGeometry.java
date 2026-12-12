package aquaticexpansion.trident;

import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;

public final class TridentGeometry {
    private static final double SHOULDER_BELOW_EYES = 0.26;

    private TridentGeometry() {}

    public static BlockHitResult clip(Level level, Vec3 start, Vec3 end, Entity context) {
        return level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, context));
    }

    public static Vec3 outside(BlockHitResult hit) {
        return hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(TridentParameters.FACE_EPSILON));
    }

    public static Vec3 nearest(AABB box, Vec3 point) {
        return new Vec3(Mth.clamp(point.x, box.minX, box.maxX), Mth.clamp(point.y, box.minY, box.maxY),
                Mth.clamp(point.z, box.minZ, box.maxZ));
    }

    public static boolean canAffect(@Nullable Entity owner, @Nullable UUID ownerId, Entity target) {
        if (!target.isAlive() || target.isSpectator() || !target.isAttackable() || target.getUUID().equals(ownerId)) return false;
        if (target instanceof Player defender) {
            // An unloaded thrower cannot be used to evade a server's PvP or team restrictions.
            return ownerId == null || owner != null && (!(owner instanceof Player player) || player.canHarmPlayer(defender));
        }
        return true;
    }

    public static boolean exposed(Level level, Vec3 start, Vec3 end, Entity context) {
        return start.distanceToSqr(end) < 1.0E-10 || clip(level, start, end, context).getType() == HitResult.Type.MISS;
    }

    public static Vec3 shoulder(Player player, float partial) {
        return player.getPosition(partial).add(0, player.getEyeHeight() - SHOULDER_BELOW_EYES, 0);
    }

    public static Vec3 spiritSocket(Player player, Vec3 shoulder, Vec3 forward, float yaw, float elapsed, int slotIndex) {
        double bob = TridentParameters.spiritBob(elapsed, slotIndex);
        if (slotIndex == TridentParameters.SPIRIT_OVERHEAD_SLOT) {
            double headAboveShoulder = player.getBbHeight() - player.getEyeHeight() + SHOULDER_BELOW_EYES;
            return shoulder.add(0, headAboveShoulder + TridentParameters.SPIRIT_OVERHEAD_CLEARANCE + bob, 0);
        }
        Vec3 slot = TridentParameters.SPIRIT_SIDE_SLOTS.get(slotIndex);
        Vec3 right = new Vec3(0, 1, 0).cross(Vec3.directionFromRotation(0, yaw));
        Vec3 up = forward.cross(right).normalize();
        return shoulder.add(right.scale(slot.x)).add(up.scale(slot.y)).add(forward.scale(slot.z)).add(0, bob, 0);
    }

    static boolean loaded(Level level, Vec3 start, Vec3 end) {
        return level.hasChunksAt(BlockPos.containing(Math.min(start.x, end.x), Math.min(start.y, end.y), Math.min(start.z, end.z)),
                BlockPos.containing(Math.max(start.x, end.x), Math.max(start.y, end.y), Math.max(start.z, end.z)));
    }

    @Nullable
    static EntityHitResult firstEntity(Level level, Entity projectile, Vec3 start, Vec3 end, Predicate<Entity> canHit) {
        EntityHitResult hit = null;
        double distance = start.distanceToSqr(end);
        for (var target : level.getEntities(projectile, new AABB(start, end).inflate(0.4), canHit)) {
            var bounds = target.getBoundingBox();
            var padded = bounds.inflate(0.3);
            var location = padded.contains(start) ? start : padded.clip(start, end).orElse(null);
            if (location == null || start.distanceToSqr(location) >= distance) continue;
            Vec3 contact = bounds.contains(start) ? start : bounds.clip(start, end).orElseGet(() -> nearest(bounds, location));
            if (!exposed(level, location, contact, projectile)) continue;
            distance = start.distanceToSqr(location);
            hit = new EntityHitResult(target, contact);
        }
        return hit;
    }

    public static Vec3 bodyHit(Entity target, Vec3 start, Vec3 end) {
        var box = target.getBoundingBox();
        if (box.contains(start)) return start;
        return box.clip(start, end).orElseGet(() -> nearest(box, end));
    }
}
