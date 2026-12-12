package aquaticexpansion.entity.fish;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class SeaDrakeTailSweep {
    public static final int WINDUP_TICKS = 6;
    public static final int SWEEP_END_TICK = 13;
    public static final int DURATION_TICKS = 22;
    private static final Joint[] JOINTS = Joint.values();
    private static final float TIP_Y = 6.0F;
    private static final float TIP_Z = 11.85F;

    private SeaDrakeTailSweep() {}

    public static float swing(float ticks) {
        if (ticks <= WINDUP_TICKS) {
            return -smooth(ticks / WINDUP_TICKS);
        }
        if (ticks <= SWEEP_END_TICK) {
            return -1.0F + 2.0F * smooth((ticks - WINDUP_TICKS) / (SWEEP_END_TICK - WINDUP_TICKS));
        }
        return 1.0F - smooth((ticks - SWEEP_END_TICK) / (DURATION_TICKS - SWEEP_END_TICK));
    }

    private static float smooth(float amount) {
        float t = Mth.clamp(amount, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    // The pivot offsets come from the delivered default mesh. The client uses the same joint rotations.
    static Vec3[] strikingSegments(Vec3 origin, float yaw, float pitch, float elapsed) {
        float swing = swing(elapsed);
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = Vec3.directionFromRotation(0.0F, yaw - 90.0F);
        Vec3 up = forward.cross(right);
        int first = Joint.TAIL_2.ordinal();
        Vec3[] points = new Vec3[JOINTS.length - first + 1];
        float heading = 0.0F;
        for (Joint joint : JOINTS) {
            origin = advance(origin, forward, right, up, heading, joint.y, joint.z);
            heading += joint.rotation(swing);
            if (joint.ordinal() >= first) {
                points[joint.ordinal() - first] = origin;
            }
        }
        points[points.length - 1] = advance(origin, forward, right, up, heading, TIP_Y, TIP_Z);
        return points;
    }

    private static Vec3 advance(Vec3 origin, Vec3 forward, Vec3 right, Vec3 up, float heading, float y, float z) {
        return origin.add(right.scale(Mth.sin(heading) * z / 16.0F))
                .add(up.scale(-y / 16.0F)).subtract(forward.scale(Mth.cos(heading) * z / 16.0F));
    }

    public enum Joint {
        CHEST(-0.5F, -7.0F, -4.0F),
        TRUNK_MID(0, 2.0F, 8.0F),
        TRUNK_REAR(0.4F, 7.5F, 11.0F),
        TAIL_1(0.1F, 6.0F, 16.0F),
        TAIL_2(0, 6.75F, 18.0F),
        TAIL_3(0.25F, 6.95F, 16.0F),
        TAIL_4(0.75F, 7.2F, 13.0F),
        TAIL_5(0.75F, 5.95F, 8.0F);

        private final float y;
        private final float z;
        private final float degrees;

        Joint(float y, float z, float degrees) {
            this.y = y;
            this.z = z;
            this.degrees = degrees;
        }

        public float rotation(float swing) {
            return swing * degrees * Mth.DEG_TO_RAD;
        }
    }
}
