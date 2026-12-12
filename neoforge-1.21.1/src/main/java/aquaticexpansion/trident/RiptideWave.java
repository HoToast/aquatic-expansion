package aquaticexpansion.trident;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class RiptideWave {
    private static final Map<Player, Dash> ACTIVE = new WeakHashMap<>();

    private RiptideWave() {}

    static void begin(ServerLevel level, Player player, UUID batch, Vec3 aim, int waveLevel) {
        ACTIVE.put(player, new Dash(level, batch, aim, Vec3.directionFromRotation(0, player.getYRot()), waveLevel,
                level.getGameTime() + TridentParameters.RIPTIDE_DURATION));
        TridentBatches.get(level).retain(batch, player.getUUID(), level.getGameTime());
    }

    public static void end(Player player) {
        var dash = ACTIVE.remove(player);
        if (dash != null) TridentBatches.get(dash.level).release(dash.batch, player.getUUID());
    }

    public static void check(Player player, Vec3 requested, Vec3 actual) {
        var dash = ACTIVE.get(player);
        if (dash == null) return;
        if (!player.isAlive() || player.level() != dash.level || dash.level.getGameTime() > dash.expires) {
            end(player);
            return;
        }
        if (requested.lengthSqr() < 1.0E-8) return;
        AABB body = player.getBoundingBox();
        Contact contact = blockContact(player, dash, body.move(actual), requested, actual);
        Contact entity = entityContact(player, dash, body, actual);
        if (entity != null && (contact == null || entity.fraction < contact.fraction)) contact = entity;
        if (contact == null) return;
        Wavefront.spawn(dash.level, contact.center, contact.impactY, requested, dash.launchHeading, player.getUUID(), contact.target,
                dash.batch, dash.waveLevel, false);
        end(player);
    }

    @Nullable
    private static Contact entityContact(Player player, Dash dash, AABB body, Vec3 actual) {
        if (actual.lengthSqr() < 1.0E-8) return null;
        Vec3 center = body.getCenter();
        Vec3 end = center.add(actual);
        Contact nearest = null;
        for (var target : dash.level.getEntitiesOfClass(LivingEntity.class, body.expandTowards(actual).inflate(1.0E-4),
                entity -> TridentGeometry.canAffect(player, player.getUUID(), entity))) {
            var hitbox = target.getBoundingBox();
            var sweep = hitbox.inflate(body.getXsize() * 0.5, body.getYsize() * 0.5, body.getZsize() * 0.5);
            var at = sweep.contains(center) ? center : sweep.clip(center, end.add(actual.normalize().scale(1.0E-4))).orElse(null);
            if (at == null) continue;
            double fraction = at.distanceTo(center) / actual.length();
            Vec3 point = TridentGeometry.nearest(hitbox, at);
            if ((nearest == null || fraction < nearest.fraction) && TridentGeometry.exposed(dash.level, at, point, player)) {
                nearest = new Contact(point, point.y, target, fraction);
            }
        }
        return nearest;
    }

    @Nullable
    private static Contact blockContact(Player player, Dash dash, AABB reached, Vec3 requested, Vec3 actual) {
        for (var axis : Direction.Axis.values()) {
            double speed = component(requested, axis);
            if (Math.abs(speed - component(actual, axis)) < 1.0E-5) continue;
            // A horizontal swim skimming the floor also clips its ordinary downwards velocity.
            if (axis == Direction.Axis.Y && speed < 0 && speed * dash.aim.y <= 0.015) continue;
            Vec3 normal = axis == Direction.Axis.X ? new Vec3(Math.signum(speed), 0, 0)
                    : axis == Direction.Axis.Y ? new Vec3(0, Math.signum(speed), 0) : new Vec3(0, 0, Math.signum(speed));
            var box = reached.deflate(1.0E-5);
            AABB probe = box.move(normal.scale(0.002));
            for (var shape : dash.level.getBlockCollisions(player, probe)) {
                for (var block : shape.toAabbs()) {
                    if (!block.intersects(probe)) continue;
                    Vec3 surface = TridentGeometry.nearest(block, box.getCenter());
                    return new Contact(surface.subtract(normal.scale(TridentParameters.FACE_EPSILON)), surface.y, null, 1);
                }
            }
        }
        return null;
    }

    private static double component(Vec3 vector, Direction.Axis axis) {
        return axis.choose(vector.x, vector.y, vector.z);
    }

    private record Dash(ServerLevel level, UUID batch, Vec3 aim, Vec3 launchHeading, int waveLevel, long expires) {}
    private record Contact(Vec3 center, double impactY, @Nullable Entity target, double fraction) {}
}
