package aquaticexpansion.mako;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import javax.annotation.Nullable;

/** Contact geometry only. The pilot remains the target for acquisition, pursuit, cooldowns and damage. */
public final class MakoMelee {
    private MakoMelee() {}

    @Nullable
    public static MakoEntity hull(Entity target) {
        if (target instanceof Player player && player.getVehicle() instanceof MakoEntity hull
                && !player.level().isClientSide && hull.pilot() == player && hull.isAlive() && hull.hp() > 0
                && player.isAlive() && !player.isCreative() && !player.isSpectator()) return hull;
        return null;
    }

    public static AABB box(Entity target) {
        MakoEntity hull = hull(target);
        return hull == null ? target.getBoundingBox() : hull.getBoundingBox();
    }

    public static double distanceSqr(Mob attacker, Entity target) {
        MakoEntity hull = hull(target);
        return hull == null ? attacker.distanceToSqr(target) : hull.getBoundingBox().distanceToSqr(attacker.position());
    }

    /** A visible canopy above a wall does not let a bite pass through the wall below. */
    public static boolean clearContact(Mob attacker, Entity target) {
        MakoEntity hull = hull(target);
        if (hull == null) return true;
        AABB box = hull.getBoundingBox();
        Vec3 eye = attacker.getEyePosition();
        Vec3 contact = new Vec3(Mth.clamp(eye.x, box.minX, box.maxX),
                Mth.clamp(eye.y, box.minY, box.maxY), Mth.clamp(eye.z, box.minZ, box.maxZ));
        return attacker.level().clip(new ClipContext(eye, contact, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, attacker)).getType() == HitResult.Type.MISS;
    }
}
