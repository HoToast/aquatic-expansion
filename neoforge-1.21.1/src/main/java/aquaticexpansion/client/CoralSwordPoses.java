package aquaticexpansion.client;

import aquaticexpansion.AquaticExpansion;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public record CoralSwordPoses(Map<String, Clip> clips, float scale, Vec3 anchor, Map<String, Vec3> tips,
                             Bubbles bubbles) {
    public static CoralSwordPoses load(ResourceManager resources) {
        var pose = read(resources, "poses");
        var clips = new HashMap<String, Clip>();
        pose.getAsJsonObject("clips").entrySet().forEach(entry -> {
            var data = entry.getValue().getAsJsonObject();
            var frames = data.getAsJsonArray("frames").asList().stream().map(frame -> {
                var f = frame.getAsJsonObject();
                return new Frame(f.get("tick").getAsFloat(),
                        new Pose(vector(f.getAsJsonArray("grip")), vector(f.getAsJsonArray("elevationYawBank"))));
            }).toList();
            clips.put(entry.getKey(), new Clip(data.get("durationTicks").getAsFloat(), data.get("loop").getAsBoolean(), frames));
        });
        var tips = new HashMap<String, Vec3>();
        pose.getAsJsonObject("tip").entrySet().forEach(entry -> tips.put(entry.getKey(), vector(entry.getValue().getAsJsonArray())));

        var bubbles = read(resources, "bubbles");
        var charge = bubbles.getAsJsonObject("charge");
        var release = bubbles.getAsJsonObject("release");
        return new CoralSwordPoses(Map.copyOf(clips), pose.get("modelScale").getAsFloat(),
                vector(pose.getAsJsonArray("modelAnchor")), Map.copyOf(tips),
                new Bubbles(charge.get("startPerTick").getAsFloat(), charge.get("fullPerTick").getAsFloat(),
                        bubbles.getAsJsonObject("charged_hold").get("perTick").getAsFloat(),
                        charge.getAsJsonArray("radius").get(0).getAsFloat(), charge.get("travelTicks").getAsInt(),
                        release.get("eventTick").getAsFloat(), release.get("bursts").getAsInt(),
                        release.get("intervalTicks").getAsInt(), release.get("countPerBurst").getAsInt()));
    }

    private static JsonObject read(ResourceManager resources, String file) {
        var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "coral_sword_pose/" + file + ".json");
        try (var reader = resources.openAsReader(id)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read " + id, failure);
        }
    }

    private static Vec3 vector(JsonArray values) {
        return new Vec3(values.get(0).getAsDouble(), values.get(1).getAsDouble(), values.get(2).getAsDouble());
    }

    public record Pose(Vec3 grip, Vec3 angles) {
        Pose lerp(Pose next, float weight) {
            return new Pose(grip.lerp(next.grip, weight), angles.lerp(next.angles, weight));
        }

        Pose mirror() {
            return new Pose(grip.multiply(-1, 1, 1), angles.multiply(1, -1, -1));
        }
    }

    public record Frame(float tick, Pose pose) {}

    public record Clip(float duration, boolean loop, List<Frame> frames) {
        Pose sample(float time) {
            float tick = loop ? Math.max(0, time) % duration : Mth.clamp(time, 0, duration);
            Frame before = frames.get(0);
            for (int i = 1; i < frames.size(); i++) {
                Frame after = frames.get(i);
                if (tick <= after.tick) {
                    float t = (tick - before.tick) / (after.tick - before.tick);
                    t = Mth.clamp(t, 0, 1);
                    return before.pose.lerp(after.pose, t * t * (3 - 2 * t));
                }
                before = after;
            }
            return before.pose;
        }
    }

    public record Bubbles(float chargeStart, float chargeFull, float hold, float chargeRadius, int travelTicks,
                          float releaseTick, int bursts, int interval, int count) {}
}
