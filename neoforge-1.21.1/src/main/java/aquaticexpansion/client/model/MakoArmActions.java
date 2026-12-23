package aquaticexpansion.client.model;

import aquaticexpansion.mako.MakoArmAction;
import aquaticexpansion.mako.MakoModule.Mount;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Rigid, parent-local tracks sampled after locomotion. All times come from the mounted stack. */
final class MakoArmActions {
    private record Library(Map<String, Clip> clips) {}
    private record Clip(String model, float[][] weight, float[][] tool, float[][] slide, Pose exterior, Pose cockpit) {}
    private record Pose(float[][] arm, float[][] elbow, float[][] wrist, float[][] offset) {}
    private static final Library LIBRARY = ReefFishArt.read(
            "modelpart_animations/entity/mako_01/arm_actions.animations.json", Library.class);

    private MakoArmActions() {}

    static void install(MakoArmModel renderer, ResourceLocation model) {
        for (var action : MakoArmAction.values()) {
            Clip clip = LIBRARY.clips.get(action.key);
            if (clip == null || !clip.model.equals(model.getPath())) continue;
            renderer.registerAction(ResourceLocation.fromNamespaceAndPath(model.getNamespace(),
                    clip.model + "/" + action.key), (arm, frame, cockpit) -> apply(action, clip, arm, frame, cockpit));
        }
    }

    private static void apply(MakoArmAction action, Clip clip, ModelPart arm,
                              MakoArmVisuals.Frame frame, boolean cockpit) {
        float t = frame.state().animationTick();
        int sign = frame.side() == Mount.LEFT ? -1 : 1;
        String suffix = sign < 0 ? "_left" : "_right";
        ModelPart elbow = arm.getChild("elbow" + suffix);
        ModelPart wrist = elbow.getChild("wrist" + suffix);
        Pose pose = cockpit ? clip.cockpit : clip.exterior;
        float weight = at(clip.weight, t, 1);
        // Suppress the stride only on the working joints. Preserve the moving shoulder socket,
        // torso, cockpit motion and the wrist's fitted resting angle.
        arm.xRot *= 1 - weight;
        arm.yRot *= 1 - weight;
        arm.zRot *= 1 - weight;
        float rest = !cockpit && action == MakoArmAction.FIRE_RECOIL ? -.31F : 0;
        elbow.xRot = Mth.lerp(weight, elbow.xRot, rest);
        rotate(arm, pose.arm, t, sign);
        rotate(elbow, pose.elbow, t, sign);
        rotate(wrist, pose.wrist, t, sign);
        if (cockpit && pose.offset != null) {
            arm.x += sign * at(pose.offset, t, 1);
            arm.y += at(pose.offset, t, 2);
            arm.z += at(pose.offset, t, 3);
        }
        wrist.y += at(clip.slide, t, 1);
        if (action == MakoArmAction.DRILL_STOP && t < 1.5F) {
            Clip loop = LIBRARY.clips.get("drill_loop");
            float phase = (frame.state().brakePhase() + 2) % 5;
            float residual = 1 - t / 1.5F;
            wrist.y += residual * (at(loop.slide, phase, 1) - at(loop.slide, 0, 1));
            if (cockpit) {
                var offset = loop.cockpit.offset;
                arm.x += sign * residual * (at(offset, phase, 1) - at(offset, 0, 1));
                arm.y += residual * (at(offset, phase, 2) - at(offset, 0, 2));
                arm.z += residual * (at(offset, phase, 3) - at(offset, 0, 3));
            } else {
                var tilt = loop.exterior.elbow;
                elbow.xRot += residual * (at(tilt, phase, 1) - at(tilt, 0, 1)) * Mth.DEG_TO_RAD;
            }
        }
        float tool = at(clip.tool, t, 1);
        switch (action) {
            case PUNCH -> {
                wrist.getChild("thumb" + suffix).zRot -= sign * tool * Mth.DEG_TO_RAD;
                wrist.getChild("finger" + suffix).zRot += sign * tool * Mth.DEG_TO_RAD;
            }
            case INTERACT -> {
                wrist.getChild("jaw_outer" + suffix).zRot += sign * tool * Mth.DEG_TO_RAD;
                wrist.getChild("jaw_inner" + suffix).zRot -= sign * tool * Mth.DEG_TO_RAD;
            }
            case FIRE_RECOIL -> wrist.getChild("barrel" + suffix).y -= tool;
            case DRILL_START, DRILL_LOOP, DRILL_STOP ->
                    wrist.getChild("bit" + suffix).yRot += sign * drillAngle(action, t, frame.state().brakePhase());
            case SLASH -> { /* The edge is fixed to the rotating wrist. */ }
        }
    }

    private static void rotate(ModelPart joint, float[][] keys, float tick, int sign) {
        if (keys == null) return;
        joint.xRot += at(keys, tick, 1) * Mth.DEG_TO_RAD;
        joint.yRot += sign * at(keys, tick, 2) * Mth.DEG_TO_RAD;
        joint.zRot += sign * at(keys, tick, 3) * Mth.DEG_TO_RAD;
    }

    /** Integral of angular speed. Brake to the nearest reachable complete revolution without reversing. */
    static float drillAngle(MakoArmAction action, float t, int phase) {
        float period = MakoArmAction.DRILL_LOOP.ticks;
        float travel;
        if (action == MakoArmAction.DRILL_START) {
            travel = .5F * t * t / action.ticks;
        } else if (action == MakoArmAction.DRILL_LOOP) {
            travel = MakoArmAction.DRILL_START.ticks * .5F + t;
        } else {
            float duration = action.ticks, x = Mth.clamp(t / duration, 0, 1);
            float distance = period - phase;
            if (distance < 2) distance += period;
            // For this eight-tick brake the remaining travel is 2..6 full-speed ticks.
            // Both integrals start at speed 1 and end at 0, at the exact rest orientation.
            travel = phase + (distance <= duration * .5F
                    ? distance * (1 - (float)Math.pow(1 - x, duration / distance))
                    : t - (duration - distance) * (float)Math.pow(x, duration / (duration - distance)));
        }
        return travel * (Mth.TWO_PI / period);
    }

    // Shape-preserving cubic interpolation. Flat holds and reversals have zero tangent.
    private static float at(float[][] keys, float t, int column) {
        if (keys == null) return 0;
        int end = keys.length - 1;
        if (t <= keys[0][0]) return keys[0][column];
        if (t >= keys[end][0]) return keys[end][column];
        int i = 0;
        while (keys[i + 1][0] < t) i++;
        float[] a = keys[i], b = keys[i + 1];
        float dt = b[0] - a[0], u = (t - a[0]) / dt;
        float m = tangent(keys, i, column), n = tangent(keys, i + 1, column);
        return Mth.lerp(u * u * (3 - 2 * u), a[column], b[column])
                + dt * u * (1 - u) * ((1 - u) * m - u * n);
    }

    private static float tangent(float[][] keys, int i, int c) {
        if (i == 0 || i + 1 == keys.length) return 0;
        float[] a = keys[i - 1], b = keys[i], d = keys[i + 1];
        float before = (b[c] - a[c]) / (b[0] - a[0]), after = (d[c] - b[c]) / (d[0] - b[0]);
        return before * after <= 0 ? 0 : 2 * before * after / (before + after);
    }
}
