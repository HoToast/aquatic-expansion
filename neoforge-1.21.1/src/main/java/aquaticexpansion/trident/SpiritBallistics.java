package aquaticexpansion.trident;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static aquaticexpansion.trident.TridentParameters.SPIRIT_DRAG;
import static aquaticexpansion.trident.TridentParameters.SPIRIT_GRAVITY;

final class SpiritBallistics {
    private SpiritBallistics() {}

    static Vec3 advanceVelocity(Vec3 velocity) {
        // Both the air and water inertia of ThrownTrident are 0.99 in Forge 1.20.1.
        return velocity.scale(SPIRIT_DRAG).add(0, -SPIRIT_GRAVITY, 0);
    }

    static Aim forecast(ServerLevel level, Player owner, Entity context, Vec3 origin, Vec3 velocity) {
        Vec3 start = origin;
        Vec3 initial = velocity;
        double traveled = 0;
        Aim fallback = null;
        boolean trace = true;
        for (int tick = 0; tick < TridentParameters.MAX_PREDICTION_TICKS; tick++) {
            double length = velocity.length();
            if (length < 1.0E-6 || traveled >= TridentParameters.MAX_PREDICTION_DISTANCE) break;
            double step = Math.min(length, TridentParameters.MAX_PREDICTION_DISTANCE - traveled);
            Vec3 end = start.add(velocity.scale(step / length));
            if (fallback == null && traveled + step >= TridentParameters.DEFAULT_CONVERGENCE_DISTANCE) {
                double fraction = (TridentParameters.DEFAULT_CONVERGENCE_DISTANCE - traveled) / length;
                fallback = new Aim(start.add(velocity.scale(fraction)), tick + fraction);
            }
            trace &= TridentGeometry.loaded(level, start, end);
            if (trace) {
                var block = TridentGeometry.clip(level, start, end, context);
                var entity = TridentGeometry.firstEntity(level, context, start, block.getLocation(),
                        target -> target.canBeHitByProjectile() && TridentGeometry.canAffect(owner, owner.getUUID(), target));
                if (entity != null || block.getType() == HitResult.Type.BLOCK) {
                    Vec3 point = entity == null ? block.getLocation() : entity.getLocation();
                    return new Aim(point, tick + start.distanceTo(point) / length);
                }
            } else if (fallback != null) {
                break;
            }
            traveled += step;
            start = end;
            velocity = advanceVelocity(velocity);
        }
        if (fallback != null) return fallback;
        // Predict the remaining portion in unloaded space without making world generation part of a shot.
        double time = Math.max(1, TridentParameters.DEFAULT_CONVERGENCE_DISTANCE / Math.max(0.01, initial.length()));
        return new Aim(positionAfter(origin, initial, time), time);
    }

    static Vec3 velocityTo(Vec3 from, Aim aim, double speed) {
        Vec3 delta = aim.point.subtract(from);
        double lower = 0;
        double upper = 0;
        for (double t = 0.5; t <= TridentParameters.MAX_PREDICTION_TICKS; t += 0.5) {
            if (velocityFor(delta, t).lengthSqr() <= speed * speed) {
                lower = Math.max(0.0001, t - 0.5);
                upper = t;
                break;
            }
        }
        if (upper == 0) return velocityFor(delta, Math.max(1, aim.time)).normalize().scale(speed);
        for (int i = 0; i < 18; i++) {
            double middle = (lower + upper) * 0.5;
            if (velocityFor(delta, middle).lengthSqr() > speed * speed) lower = middle;
            else upper = middle;
        }
        return velocityFor(delta, upper).normalize().scale(speed);
    }

    static Vec3 withLaunchDeviation(Vec3 idealVelocity, RandomSource random) {
        double speed = idealVelocity.length();
        if (speed == 0) return idealVelocity;

        Vec3 axis = idealVelocity.scale(1 / speed);
        Vec3 reference = Math.abs(axis.y) < 0.999 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 right = reference.cross(axis).normalize();
        Vec3 up = axis.cross(right);

        double min = TridentParameters.SPIRIT_MIN_DEVIATION_DEGREES;
        double max = TridentParameters.SPIRIT_MAX_DEVIATION_DEGREES;
        double angle = Math.toRadians(min + (max - min) * random.nextDouble());
        double azimuth = 2 * Math.PI * random.nextDouble();
        Vec3 tangent = right.scale(Math.cos(azimuth)).add(up.scale(Math.sin(azimuth)));
        return axis.scale(speed * Math.cos(angle)).add(tangent.scale(speed * Math.sin(angle)));
    }

    private static Vec3 velocityFor(Vec3 displacement, double ticks) {
        double sum = dragSum(ticks);
        return displacement.add(0, SPIRIT_GRAVITY * (ticks - sum) / (1 - SPIRIT_DRAG), 0).scale(1 / sum);
    }

    private static Vec3 positionAfter(Vec3 origin, Vec3 velocity, double ticks) {
        double sum = dragSum(ticks);
        return origin.add(velocity.scale(sum)).add(0, -SPIRIT_GRAVITY * (ticks - sum) / (1 - SPIRIT_DRAG), 0);
    }

    // A fractional last tick follows a straight segment, matching the collision checks in tick().
    private static double dragSum(double ticks) {
        double whole = Math.floor(ticks);
        double drag = Math.pow(SPIRIT_DRAG, whole);
        return (1 - drag) / (1 - SPIRIT_DRAG) + (ticks - whole) * drag;
    }

    record Aim(Vec3 point, double time) {}
}
