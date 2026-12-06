package aquaticexpansion.entity.projectile;

import aquaticexpansion.entity.monster.DrownedCaptain;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class FlintlockHeadshots {
    private FlintlockHeadshots() {}

    static boolean hitsHead(Entity target, Vec3 start, Vec3 end) {
        if (target instanceof EnderDragonPart part) {
            return part == part.parentMob.head && firstContact(part.getBoundingBox(), start, end) != null;
        }
        if (!(target instanceof LivingEntity living) || living.isBaby() || living.isSleeping()) {
            return false;
        }
        Pose pose = living.getPose();
        float scale;
        if (living instanceof Player && (pose == Pose.STANDING || pose == Pose.CROUCHING)) {
            scale = 1;
        } else if (pose == Pose.STANDING && hasUprightZombieHead(living.getType())) {
            scale = living instanceof DrownedCaptain ? DrownedCaptain.SIZE_SCALE : 1;
        } else {
            return false;
        }
        // The supported 8-unit humanoid heads share this server-side region around the eye line.
        AABB body = living.getBoundingBox();
        double halfWidth = 0.25 * scale;
        double top = Math.min(body.maxY, living.getEyeY() + 0.18 * scale);
        double bottom = top - 0.5 * scale;
        AABB head = new AABB(living.getX() - halfWidth, bottom, living.getZ() - halfWidth,
                living.getX() + halfWidth, top, living.getZ() + halfWidth).intersect(body);
        Vec3 headEntry = firstContact(head, start, end);
        if (headEntry == null) {
            return false;
        }
        var torso = new AABB(body.minX, body.minY, body.minZ, body.maxX, bottom, body.maxZ);
        Vec3 torsoEntry = firstContact(torso, start, end);
        return torsoEntry == null || start.distanceToSqr(headEntry) <= start.distanceToSqr(torsoEntry);
    }

    private static boolean hasUprightZombieHead(EntityType<?> type) {
        return type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED
                || type == EntityType.ZOMBIE_VILLAGER || type == ModEntityTypes.DROWNED_FISHERMAN.get()
                || type == ModEntityTypes.DROWNED_SAILOR.get() || type == ModEntityTypes.DROWNED_CAPTAIN.get();
    }

    private static Vec3 firstContact(AABB box, Vec3 start, Vec3 end) {
        return box.contains(start) ? start : box.clip(start, end).orElse(null);
    }
}
