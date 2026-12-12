package aquaticexpansion.trident;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class TridentParameters {
    public static final float SPIRIT_DAMAGE = 2.0F;
    public static final float IMPALING_MULTIPLIER = 0.5F;
    public static final float LIGHTNING_CHANCE = 0.10F;
    public static final double SPIRIT_GRAVITY = (double) 0.05F;
    public static final double SPIRIT_DRAG = (double) 0.99F;
    static final double SPIRIT_MIN_DEVIATION_DEGREES = 0.5;
    static final double SPIRIT_MAX_DEVIATION_DEGREES = 1.5;
    public static final int SPIRIT_LIFETIME = 200;
    public static final int RIPTIDE_DURATION = 20;
    static final double DEFAULT_CONVERGENCE_DISTANCE = 32;
    static final double MAX_PREDICTION_DISTANCE = 72;
    static final int MAX_PREDICTION_TICKS = 48;
    static final double FACE_EPSILON = 1.0E-3;
    private static final double BATCH_KNOCKBACK_MULTIPLIER = 1.5;

    private static final JsonObject WAVE = readAnimation("wavebreaker");
    private static final JsonObject SPIRIT = readAnimation("spirit_trident");
    public static final int WAVE_EXPANSION = WAVE.getAsJsonObject("phases").getAsJsonArray("expand").get(1).getAsInt();
    public static final int WAVE_LIFETIME = WAVE.getAsJsonObject("phases").getAsJsonArray("fade").get(1).getAsInt();
    public static final int SPIRIT_IMPACT = (int) clipEnd("impact");
    static final List<Vec3> SPIRIT_SIDE_SLOTS = SPIRIT.getAsJsonArray("slots").asList().stream().map(element -> {
        var slot = element.getAsJsonArray();
        return new Vec3(slot.get(0).getAsDouble(), slot.get(1).getAsDouble(), slot.get(2).getAsDouble());
    }).toList();
    static final int SPIRIT_OVERHEAD_SLOT = SPIRIT_SIDE_SLOTS.size();
    static final double SPIRIT_OVERHEAD_CLEARANCE = SPIRIT.get("overheadClearance").getAsDouble();
    public static final Curve WAVE_PROGRESS = curve(WAVE, "progress");
    private static final float SUMMON_DURATION = clipEnd("summon");
    private static final float READY_DURATION = clipEnd("ready");
    private static final Curve READY_BOB = readyBob();

    private TridentParameters() {}

    private static JsonObject readAnimation(String name) {
        String path = "/assets/aquatic_expansion/animations/effect/" + name + ".json";
        try (var reader = new InputStreamReader(Objects.requireNonNull(TridentParameters.class.getResourceAsStream(path), path),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Unable to load trident animation " + path, e);
        }
    }

    public static int spiritCount(int level) {
        return level <= 0 ? 0 : 1 + Math.min(SPIRIT_SIDE_SLOTS.size(), 2 * Math.min(level, 3));
    }

    public static int spiritSlot(int index, int count) {
        return index == count - 1 ? SPIRIT_OVERHEAD_SLOT : index;
    }

    public static float spiritBob(float elapsed, int slot) {
        float phase = (Math.max(0, elapsed - SUMMON_DURATION) + slot * 0.8F) % READY_DURATION;
        float blend = Mth.clamp((elapsed - SUMMON_DURATION + 2) / 2, 0, 1);
        return READY_BOB.at(phase) * blend * blend * (3 - 2 * blend);
    }

    private static float clipEnd(String name) {
        var keys = SPIRIT.getAsJsonObject("clips").getAsJsonObject(name).getAsJsonArray("keys");
        return keys.get(keys.size() - 1).getAsJsonObject().get("tick").getAsFloat();
    }

    private static Curve readyBob() {
        var keys = SPIRIT.getAsJsonObject("clips").getAsJsonObject("ready").getAsJsonArray("keys");
        var ticks = new float[keys.size()];
        var values = new float[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            var key = keys.get(i).getAsJsonObject();
            ticks[i] = key.get("tick").getAsFloat();
            values[i] = key.get("bob").getAsFloat();
        }
        return new Curve(ticks, values);
    }

    public static WaveStats wave(int level, boolean ghost) {
        var stats = level <= 1 ? new WaveStats(4, 1, 4, 1.5) : new WaveStats(6, 2, 6, 2.5);
        return ghost ? new WaveStats(stats.waterDamage * 0.25F, stats.airDamage * 0.25F,
                stats.radius * 0.5, stats.knockback * 0.5) : stats;
    }

    public static double batchKnockbackLimit(int level) {
        return wave(level, false).knockback * BATCH_KNOCKBACK_MULTIPLIER;
    }

    public static Curve curve(JsonObject animation, String key) {
        var pairs = animation.getAsJsonArray(key);
        var ticks = new float[pairs.size()];
        var values = new float[pairs.size()];
        for (int i = 0; i < pairs.size(); i++) {
            var pair = pairs.get(i).getAsJsonArray();
            ticks[i] = pair.get(0).getAsFloat();
            values[i] = pair.get(1).getAsFloat();
        }
        return new Curve(ticks, values);
    }

    public record WaveStats(float waterDamage, float airDamage, double radius, double knockback) {}

    public record Curve(float[] ticks, float[] values) {
        public float at(float tick) {
            for (int i = 1; i < ticks.length; i++) {
                if (tick <= ticks[i]) {
                    return Mth.lerp(Mth.clamp((tick - ticks[i - 1]) / (ticks[i] - ticks[i - 1]), 0, 1),
                            values[i - 1], values[i]);
                }
            }
            return values[values.length - 1];
        }
    }
}
