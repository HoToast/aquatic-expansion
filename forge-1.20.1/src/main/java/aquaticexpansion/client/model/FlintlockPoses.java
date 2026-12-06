package aquaticexpansion.client.model;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.item.FlintlockType;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

public final class FlintlockPoses {
    private static final Gson GSON = new Gson();
    private static ReloadData reload;
    private static ReloadData leftReload;
    private static FireData fire;
    private static FireData leftFire;
    private static DualData dual;

    private FlintlockPoses() {
    }

    public static ResourceLocation resource(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    public static void reload(ResourceManager manager) {
        try (var reloadReader = manager.openAsReader(resource("flintlock_pose/reload.json"));
             var leftReloadReader = manager.openAsReader(resource("flintlock_pose/reload_left.json"));
             var fireReader = manager.openAsReader(resource("flintlock_pose/fire.json"));
             var leftFireReader = manager.openAsReader(resource("flintlock_pose/fire_left.json"));
             var dualReader = manager.openAsReader(resource("flintlock_pose/dual_wield.json"))) {
            ReloadData newReload = GSON.fromJson(reloadReader, ReloadData.class);
            ReloadData newLeftReload = GSON.fromJson(leftReloadReader, ReloadData.class);
            FireData newFire = GSON.fromJson(fireReader, FireData.class);
            FireData newLeftFire = GSON.fromJson(leftFireReader, FireData.class);
            DualData newDual = GSON.fromJson(dualReader, DualData.class);
            reload = newReload;
            leftReload = newLeftReload;
            fire = newFire;
            leftFire = newLeftFire;
            dual = newDual;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load the flintlock pose tracks", exception);
        }
    }

    public static float itemScale() {
        return fire == null ? 0.68F : fire.itemScale();
    }

    public static ResourceLocation reloadPart(FlintlockType type, String part) {
        return resource("item/flintlocks/reload/" + type.id() + "_moving_" + part);
    }

    public static ReloadSample reload(FlintlockType type, HumanoidArm arm, float progress) {
        var data = arm == HumanoidArm.LEFT ? leftReload : reload;
        var track = data == null ? null : data.weapons().get(type.id());
        if (track == null) {
            return null;
        }
        float sample = Mth.clamp(progress * data.durationTicks(), 0, track.frames().size() - 1);
        int frame = Mth.floor(sample);
        var current = track.frames().get(frame);
        var next = track.frames().get(Math.min(frame + 1, track.frames().size() - 1));
        float delta = sample - frame;
        Pose pose = current.pose().lerp(next.pose(), delta);
        Vec3 rod = current.rodOffset() == null ? Vec3.ZERO
                : vector(current.rodOffset()).lerp(vector(next.rodOffset()), delta);
        Vec3 pivot = track.parts() == null ? null : vector(track.parts().lockPivot()).subtract(8, 8, 8);
        return new ReloadSample(pose, rod, pivot, Mth.lerp(delta, current.lockAngleZ(), next.lockAngleZ()),
                sampleAmmo(current.ammoPellets(), next.ammoPellets(), delta));
    }

    private static List<AmmoPose> sampleAmmo(List<AmmoFrame> current, List<AmmoFrame> next, float delta) {
        if (current == null || next == null) return List.of();
        var visible = new ArrayList<AmmoPose>(current.size());
        for (int index = 0; index < Math.min(current.size(), next.size()); index++) {
            var first = current.get(index);
            var second = next.get(index);
            float scale = Mth.lerp(delta, first.scale(), second.scale());
            if (scale > 0) {
                visible.add(new AmmoPose(vector(first.center()).lerp(vector(second.center()), delta), scale));
            }
        }
        return visible;
    }

    public static Pose holding(FlintlockType type, HumanoidArm arm, boolean charged) {
        var clip = clip(type, arm);
        if (clip == null) {
            return null;
        }
        var frame = clip.holding().get(charged ? "charged" : "uncharged");
        return frame == null ? null : frame.pose();
    }

    public static FireClip clip(FlintlockType type) {
        return clip(type, HumanoidArm.RIGHT);
    }

    public static FireClip clip(FlintlockType type, HumanoidArm arm) {
        var data = arm == HumanoidArm.LEFT ? leftFire : fire;
        return data == null ? null : data.weapons().get(type.id());
    }

    public static Pose fire(FireClip clip, float tick) {
        int frame = Mth.floor(tick);
        var next = clip.frames().get(Math.min(frame + 1, clip.frames().size() - 1));
        return clip.frames().get(frame).actor().pose().lerp(next.actor().pose(), tick - frame);
    }

    public static SingleHand singleHand(FlintlockType type, HumanoidArm arm) {
        var weapon = dual == null ? null : dual.weapons().get(type.id());
        return weapon == null ? null : weapon.hands().get(arm == HumanoidArm.RIGHT ? "right" : "left");
    }

    public record Pose(Vec3 grip, Vec3 angles, Vec3 rightPalm, Vec3 leftPalm) {

        Pose lerp(Pose next, float delta) {
            return new Pose(grip.lerp(next.grip, delta), angles.lerp(next.angles, delta),
                    rightPalm.lerp(next.rightPalm, delta), leftPalm.lerp(next.leftPalm, delta));
        }
    }

    public record ReloadSample(Pose pose, Vec3 rod, Vec3 lockPivot, float lockAngle, List<AmmoPose> ammo) {
    }

    public record AmmoPose(Vec3 center, float scale) {}

    private record ReloadData(float durationTicks, Map<String, ReloadTrack> weapons) {
    }

    private record ReloadTrack(List<ReloadFrame> frames, ReloadParts parts) {
    }

    private record ReloadFrame(double[] grip, double[] elevationYawBank, Arm right, Arm left,
                               double[] rodOffset, float lockAngleZ, List<AmmoFrame> ammoPellets) {
        Pose pose() {
            return new Pose(vector(grip), vector(elevationYawBank), vector(right.palm()), vector(left.palm()));
        }
    }

    private record AmmoFrame(double[] center, float scale) {}

    private record ReloadParts(double[] lockPivot) {}

    private record FireData(float itemScale, Map<String, FireClip> weapons) {
    }

    private record DualData(Map<String, DualWeapon> weapons) {
    }

    private record DualWeapon(Map<String, SingleHand> hands) {
    }

    public record SingleHand(Map<String, SingleFrame> hold, SingleFire fire) {
        public Pose holding(boolean charged) {
            return hold.get(charged ? "charged" : "uncharged").pose();
        }
    }

    public record SingleFire(int durationTicks, int immediateFireStartTick, List<SingleFrame> frames) {
        public Pose sample(float tick) {
            int frame = Mth.floor(tick);
            var next = frames.get(Math.min(frame + 1, frames.size() - 1));
            return frames.get(frame).pose().lerp(next.pose(), tick - frame);
        }
    }

    private record SingleFrame(double[] grip, double[] elevationYawBank, Arm arm) {
        Pose pose() {
            Vec3 palm = vector(arm.palm());
            return new Pose(vector(grip), vector(elevationYawBank), palm, palm);
        }
    }

    public record FireClip(int durationTicks, int immediateFireStartTick, Map<String, ActorFrame> holding,
                           List<FireFrame> frames, FlashTrack muzzleFlash, double[] muzzleAnchorItem) {
        public int playbackDuration() {
            return durationTicks - immediateFireStartTick;
        }

        public Vec3 muzzleFromGrip() {
            return vector(muzzleAnchorItem).subtract(8.0, 8.0, 8.0).scale(1.0 / 16.0);
        }
    }

    public record FlashTrack(float sizeItemUnits, List<FlashFrame> frames) {
    }

    public record FlashFrame(float startTick, float durationTicks, String texture) {
        public ResourceLocation image() {
            var name = ResourceLocation.parse(texture);
            return ResourceLocation.fromNamespaceAndPath(name.getNamespace(), "textures/" + name.getPath() + ".png");
        }
    }

    private record FireFrame(ActorFrame actor) {
    }

    private record ActorFrame(double[] grip, double[] elevationYawBank, Arm right, Arm left) {
        Pose pose() {
            return new Pose(vector(grip), vector(elevationYawBank), vector(right.palm()), vector(left.palm()));
        }
    }

    private record Arm(double[] palm) {
    }

    private static Vec3 vector(double[] values) {
        return new Vec3(values[0], values[1], values[2]);
    }
}
