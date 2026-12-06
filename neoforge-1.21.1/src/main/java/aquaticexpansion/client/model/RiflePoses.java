package aquaticexpansion.client.model;

import aquaticexpansion.client.model.FlintlockPoses.Pose;
import aquaticexpansion.client.model.FlintlockPoses.FlashFrame;
import aquaticexpansion.item.FlintlockType;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

public final class RiflePoses {
    private static Data data;
    private static MuzzleFlash flash;

    private RiflePoses() {}

    public static void reload(ResourceManager manager) {
        try (var reader = manager.openAsReader(FlintlockPoses.resource("flintlock_pose/rifles/poses.json"));
             var muzzle = manager.openAsReader(FlintlockPoses.resource("flintlock_pose/rifles/muzzle-effects.json"))) {
            var gson = new Gson();
            data = gson.fromJson(reader, Data.class);
            flash = gson.fromJson(muzzle, MuzzleEffects.class).muzzleFlash();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load rifle pose tracks", exception);
        }
    }

    public static ResourceLocation model(String name) {
        return FlintlockPoses.resource("item/flintlock_rifles/" + name);
    }

    public static ResourceLocation reloadBody(FlintlockType type) {
        return model(type.id() + "_reload_body");
    }

    public static ResourceLocation reloadLock(FlintlockType type) {
        return model(type == FlintlockType.BAYONET_RIFLE ? "bayonet_reload_lock" : "reload_lock");
    }

    public static float duration(String name) {
        return data == null ? 0 : data.clips().get(name).durationTicks();
    }

    public static MuzzleFlash flash() {
        return flash;
    }

    public static float modelScale() {
        return data.coordinateSpace().modelScale();
    }

    public static Sample sample(FlintlockType type, HumanoidArm arm, String name, float time, boolean thirdPerson) {
        if (data == null) return null;
        Clip clip = data.clips().get(name);
        float tick = clip.loop() ? time % clip.durationTicks() : time;
        List<Frame> frames = thirdPerson && clip.thirdPersonFrames() != null ? clip.thirdPersonFrames()
                : clip.samples() != null ? clip.samples() : clip.frames();
        Frame previous = frames.get(0);
        for (int index = 1; index < frames.size(); index++) {
            Frame next = frames.get(index);
            if (tick <= next.tick()) {
                float delta = Mth.clamp((tick - previous.tick()) / (next.tick() - previous.tick()), 0, 1);
                if (previous.supportPointItem() == null) delta = delta * delta * (3 - 2 * delta);
                return sampleFrame(type, arm, clip, previous).lerp(sampleFrame(type, arm, clip, next), delta);
            }
            previous = next;
        }
        return sampleFrame(type, arm, clip, previous);
    }

    private static Sample sampleFrame(FlintlockType type, HumanoidArm arm, Clip clip, Frame frame) {
        float variantScale = data.variantScales().getOrDefault(type.id(), 1F);
        float scale = data.coordinateSpace().modelScale() / variantScale;
        Vec3 commonAnchor = vector(data.coordinateSpace().modelAnchor());
        Vec3 offset = vector(data.variantOffsets().get(type.id()));
        Vec3 grip = vector(frame.grip());
        Vec3 angles = vector(frame.elevationYawBank());
        Vec3 point = frame.supportPointItem() == null ? vector(data.anchors().get(frame.support().ref()))
                : vector(frame.supportPointItem());
        Vec3 palm = grip.add(modelToActor(point.subtract(commonAnchor), angles)
                .scale(data.coordinateSpace().modelScale()));
        Vec3 rod = vector(frame.rodOffset()).scale(variantScale);
        Vec3 bodyShift = vector(frame.bodyOffset());
        Vec3 muzzle = vector(data.anchors().get("muzzle")).subtract(commonAnchor).scale(variantScale);
        Vec3 anchor = commonAnchor.add(offset);
        ReloadPose reload = null;
        if (clip.lockParts() != null) {
            Vec3 pivot = vector(clip.lockParts().pivotByVariant().get(type.id())).subtract(8, 8, 8);
            Vec3 slug = anchor.add(vector(frame.slugCenter()).subtract(commonAnchor).scale(variantScale)).subtract(8, 8, 8);
            float slugScale = frame.slugVisibilityScale() * clip.slugProp().unitsPerSourceUnit() * variantScale;
            reload = new ReloadPose(pivot, frame.lockAngleZ(), slug, slugScale);
        }
        var pose = arm == HumanoidArm.RIGHT ? new Pose(grip, angles, grip, palm)
                : new Pose(mirror(grip), new Vec3(angles.x, -angles.y, -angles.z), mirror(palm), mirror(grip));
        return new Sample(pose, rod, arm == HumanoidArm.RIGHT ? bodyShift : mirror(bodyShift),
                muzzle, anchor, scale, reload);
    }

    private static Vec3 modelToActor(Vec3 point, Vec3 angles) {
        Vec3 bank = point.xRot((float) Math.toRadians(-angles.z));
        return new Vec3(-bank.z, bank.y, bank.x).xRot((float) Math.toRadians(angles.x))
                .yRot((float) Math.toRadians(angles.y));
    }

    private static Vec3 mirror(Vec3 vector) {
        return new Vec3(-vector.x, vector.y, vector.z);
    }

    private static Vec3 vector(double[] values) {
        return values == null ? Vec3.ZERO : new Vec3(values[0], values[1], values[2]);
    }

    public record Sample(Pose pose, Vec3 rod, Vec3 bodyShift, Vec3 muzzle, Vec3 anchor, float scale, ReloadPose reload) {
        Sample lerp(Sample next, float delta) {
            return new Sample(pose.lerp(next.pose, delta), rod.lerp(next.rod, delta), bodyShift.lerp(next.bodyShift, delta),
                    muzzle.lerp(next.muzzle, delta), anchor, scale, reload == null ? null : reload.lerp(next.reload, delta));
        }
    }

    public record ReloadPose(Vec3 lockPivot, float lockAngle, Vec3 slugCenter, float slugScale) {
        ReloadPose lerp(ReloadPose next, float delta) {
            return new ReloadPose(lockPivot, Mth.lerp(delta, lockAngle, next.lockAngle),
                    slugCenter.lerp(next.slugCenter, delta), Mth.lerp(delta, slugScale, next.slugScale));
        }
    }

    public record MuzzleFlash(List<FlashFrame> frames, float scaleItemUnits, float firstPersonScale,
                              float aimScale, float adsScale) {
        public float radius(float modelScale, FlintlockType type, boolean firstPerson, boolean aimed) {
            float viewScale = 1;
            if (firstPerson) {
                float aimedScale = type == FlintlockType.SCOPED_RIFLE ? aimScale : adsScale;
                viewScale = aimed ? aimedScale : firstPersonScale;
            }
            return modelScale * scaleItemUnits * viewScale / 32;
        }
    }

    private record MuzzleEffects(MuzzleFlash muzzleFlash) {}
    private record Data(CoordinateSpace coordinateSpace, Map<String, double[]> anchors,
                        Map<String, double[]> variantOffsets, Map<String, Float> variantScales, Map<String, Clip> clips) {}
    private record CoordinateSpace(double[] modelAnchor, float modelScale) {}
    private record Clip(float durationTicks, boolean loop, List<Frame> frames, List<Frame> thirdPersonFrames,
                        List<Frame> samples, LockParts lockParts, SlugProp slugProp) {}
    private record Frame(float tick, double[] grip, double[] elevationYawBank, Support support,
                         double[] supportPointItem, double[] rodOffset, double[] bodyOffset,
                         float lockAngleZ, double[] slugCenter, float slugVisibilityScale) {}
    private record LockParts(Map<String, double[]> pivotByVariant) {}
    private record SlugProp(float unitsPerSourceUnit) {}
    private record Support(String ref) {}
}
