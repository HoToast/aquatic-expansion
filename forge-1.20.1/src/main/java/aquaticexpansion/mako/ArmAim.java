package aquaticexpansion.mako;

import aquaticexpansion.mako.MakoModule.Arm.Context;
import aquaticexpansion.mako.MakoModule.Mount;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Both rays are constructed on the server. The camera chooses, the mount must be able to reach. */
record ArmAim(Context ctx, Vec3 eye, Vec3 axis, Vec3 socket, Vec3 origin, HitResult hit, double range) {
    static ArmAim trace(Context c, double range, boolean cannon, boolean outline) {
        var hull = c.chassis();
        var level = c.pilot().serverLevel();
        Vec3 eye = hull.position().add(0, MakoEntity.EYES, 0);
        Vec3 axis = c.pilot().getLookAngle().normalize();
        Vec3 lateral = Vec3.directionFromRotation(0, hull.getYRot() - 90);
        int sign = c.side() == Mount.LEFT ? 1 : -1;
        // Socket at 14.11 x 41.8 px. Elbow, wrist and barrel pivots add 29.17 px plus the muzzle.
        Vec3 socket = hull.position().add(0, 41.8 / 16, 0).add(lateral.scale(sign * 14.11 / 16));
        Vec3 origin = socket.add(axis.scale(cannon ? 2.18 : .95));
        if (cannon) origin = origin.add(lateral.scale(sign * .053)).add(Vec3.directionFromRotation(c.pilot().getXRot()-90, c.pilot().getYRot()).scale(.212));
        Vec3 end = eye.add(axis.scale(range + 3));
        if (cannon) {
            for (int n = 1; n <= 131; n++) {
                Vec3 step = eye.add(axis.scale(n));
                if (!level.hasChunkAt(BlockPos.containing(step))) { end = eye.add(axis.scale(n-1)); break; }
            }
        }
        HitResult best = level.clip(new ClipContext(eye, end, outline ? ClipContext.Block.OUTLINE : ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, c.pilot()));
        double distance = eye.distanceToSqr(best.getLocation());
        for (var e : level.getEntities(hull, new AABB(eye, best.getLocation()).inflate(.25),
                e -> valid(hull, e) && e.isPickable())) {
            var box = e.getBoundingBox();
            Vec3 point = box.contains(eye) ? eye : box.clip(eye, best.getLocation()).orElse(null);
            if (point != null && eye.distanceToSqr(point) < distance) {
                best = new EntityHitResult(e, point);
                distance = eye.distanceToSqr(point);
            }
        }
        return new ArmAim(c, eye, axis, socket, origin, best, range);
    }

    static boolean valid(MakoEntity hull, Entity entity) {
        return entity != hull && entity.isAlive() && !entity.isSpectator() && !hull.isPassengerOfSameVehicle(entity);
    }

    boolean clear(Vec3 from, Vec3 to) {
        var level = ctx.pilot().serverLevel();
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, ctx.pilot())).getType() == HitResult.Type.MISS;
    }

    boolean unobstructed() {
        return clear(eye, socket) && clear(socket, origin) && clear(eye, origin);
    }

    boolean reaches(Vec3 point) {
        return origin.distanceToSqr(point) <= range * range && unobstructed()
                && clear(eye, point.lerp(eye, 1e-5)) && clear(origin, point.lerp(origin, 1e-5));
    }

    boolean direct() { return hit.getType() != HitResult.Type.MISS && reaches(hit.getLocation()); }

    boolean withinSweep(Vec3 point) {
        Vec3 delta = point.subtract(origin);
        Vec3 lateral = Vec3.directionFromRotation(0, ctx.pilot().getYRot() - 90);
        return inside(axis, lateral, delta) && reaches(point);
    }

    static boolean inside(Vec3 axis, Vec3 lateral, Vec3 delta) {
        double z = delta.dot(axis), x = delta.dot(lateral), y = delta.dot(axis.cross(lateral));
        return z >= 0 && x*x <= 3*z*z + 1e-7 && 3*y*y <= x*x + z*z + 1e-7;
    }
}
