package aquaticexpansion.client;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.trident.TridentParameters;
import aquaticexpansion.trident.Wavefront;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

record TridentArt(List<Face> spirit, ResourceLocation spiritTexture, Map<String, Clip> clips,
                  float trailSpacing, float trailLength, float[] trailOpacity, Map<String, Integer> spiritParticles,
                  Map<String, WaveProfile> waveProfiles, TridentParameters.Curve waveOpacity, TridentParameters.Curve curl,
                  TridentParameters.Curve twist, TridentParameters.Curve particleOpacity,
                  Map<ResourceLocation, List<ResourceLocation>> sprites, ResourceLocation spiritSprite) {
    private static final int[][] CUBOID_CORNERS = {{7, 6, 2, 3}, {0, 1, 5, 4}, {1, 0, 3, 2},
            {4, 5, 6, 7}, {0, 4, 7, 3}, {5, 1, 2, 6}};
    private static final Direction[] CUBOID_SIDES = {Direction.UP, Direction.DOWN, Direction.NORTH,
            Direction.SOUTH, Direction.WEST, Direction.EAST};

    static TridentArt load(ResourceManager manager) {
        var spirit = read(manager, id("animations/effect/spirit_trident.json"));
        var wave = read(manager, id("animations/effect/wavebreaker.json"));
        var spiritModel = read(manager, location(spirit, "model"));
        var clips = new HashMap<String, Clip>();
        spirit.getAsJsonObject("clips").entrySet().forEach(entry -> {
            var clip = entry.getValue().getAsJsonObject();
            var keys = clip.getAsJsonArray("keys").asList().stream().map(key -> {
                var frame = key.getAsJsonObject();
                return new Key(frame.get("tick").getAsFloat(), vec(frame.getAsJsonArray("rotation")),
                        frame.get("scale").getAsFloat(), frame.get("opacity").getAsFloat(), frame.get("bob").getAsFloat());
            }).toList();
            clips.put(entry.getKey(), new Clip(keys, clip.get("loop").getAsBoolean()));
        });
        var counts = new HashMap<String, Integer>();
        spirit.getAsJsonObject("particles").entrySet().forEach(e -> counts.put(e.getKey(), e.getValue().getAsInt()));
        var trail = spirit.getAsJsonObject("trail");
        var trailKeys = trail.getAsJsonArray("opacity");
        float[] trailOpacity = new float[trailKeys.size()];
        for (int i = 0; i < trailOpacity.length; i++) trailOpacity[i] = trailKeys.get(i).getAsFloat();

        var meshes = new HashMap<ResourceLocation, List<Patch>>();
        var profiles = new HashMap<String, WaveProfile>();
        wave.getAsJsonObject("profiles").entrySet().forEach(entry -> {
            var profile = entry.getValue().getAsJsonObject();
            var pieces = meshes.computeIfAbsent(location(profile, "model"), key -> patches(read(manager, key)));
            var particles = profile.getAsJsonArray("particles").asList().stream()
                    .map(value -> ResourceLocation.parse(value.getAsString())).toList();
            profiles.put(entry.getKey(), new WaveProfile(pieces, texture(location(profile, "texture")),
                    profile.get("thickness").getAsFloat(), profile.get("opacity").getAsFloat(),
                    profile.get("particleBudget").getAsInt(), particles));
        });
        var sprites = new HashMap<ResourceLocation, List<ResourceLocation>>();
        ResourceLocation spiritSprite = location(spirit, "particle");
        sprites.put(spiritSprite, particleTextures(manager, spiritSprite));
        profiles.values().forEach(profile -> profile.particles.forEach(name ->
                sprites.computeIfAbsent(name, key -> particleTextures(manager, key))));
        return new TridentArt(faces(spiritModel), texture(location(spiritModel.getAsJsonObject("textures"), "body")),
                Map.copyOf(clips), trail.get("spacingTicks").getAsFloat(), trail.get("maxLengthBlocks").getAsFloat(),
                trailOpacity, Map.copyOf(counts), Map.copyOf(profiles), TridentParameters.curve(wave, "opacity"),
                TridentParameters.curve(wave, "curlDegrees"), TridentParameters.curve(wave, "tangentDegrees"),
                TridentParameters.curve(wave, "particleOpacity"), Map.copyOf(sprites), spiritSprite);
    }

    WaveProfile profile(Wavefront wave) {
        String key = switch (wave.medium()) {
            case AIR -> "air";
            case SURFACE -> "rain";
            case SUBMERGED -> "submerged";
        };
        return waveProfiles.get((wave.ghost() ? "ghost_" : "") + key);
    }

    ResourceLocation sprite(ResourceLocation name, float progress) {
        var frames = sprites.get(name);
        return frames.get(Mth.clamp((int) (progress * frames.size()), 0, frames.size() - 1));
    }

    private static List<ResourceLocation> particleTextures(ResourceManager manager, ResourceLocation name) {
        return read(manager, name.withPath("particles/" + name.getPath() + ".json")).getAsJsonArray("textures").asList().stream()
                .map(element -> ResourceLocation.parse(element.getAsString())).map(sprite -> texture(sprite.withPrefix("particle/"))).toList();
    }

    private static List<Patch> patches(JsonObject model) {
        return model.getAsJsonArray("patches").asList().stream().map(element -> {
            var patch = element.getAsJsonObject();
            var columns = patch.getAsJsonArray("columns").asList().stream().map(column ->
                    column.getAsJsonArray().asList().stream().map(point -> vec(point.getAsJsonArray())).toArray(Vec3[]::new))
                    .toArray(Vec3[][]::new);
            return new Patch(columns, patch.get("breakTick").getAsFloat(), patch.get("group").getAsString().equals("crest"));
        }).toList();
    }

    private static List<Face> faces(JsonObject model) {
        var result = new ArrayList<Face>();
        for (var value : model.getAsJsonArray("elements")) {
            var element = value.getAsJsonObject();
            var min = vec(element.getAsJsonArray("from")).scale(1.0 / 16);
            var max = vec(element.getAsJsonArray("to")).scale(1.0 / 16);
            Vec3[] corners = {
                    new Vec3(min.x, min.y, min.z), new Vec3(max.x, min.y, min.z), new Vec3(max.x, max.y, min.z),
                    new Vec3(min.x, max.y, min.z), new Vec3(min.x, min.y, max.z), new Vec3(max.x, min.y, max.z),
                    new Vec3(max.x, max.y, max.z), new Vec3(min.x, max.y, max.z)
            };
            for (int i = 0; i < CUBOID_SIDES.length; i++) {
                var direction = CUBOID_SIDES[i];
                var face = element.getAsJsonObject("faces").getAsJsonObject(direction.getName());
                if (face == null) continue;
                var uv = face.getAsJsonArray("uv");
                var side = CUBOID_CORNERS[i];
                result.add(new Face(corners[side[0]], corners[side[1]], corners[side[2]], corners[side[3]],
                        uv.get(0).getAsFloat() / 16, uv.get(1).getAsFloat() / 16,
                        uv.get(2).getAsFloat() / 16, uv.get(3).getAsFloat() / 16,
                        Vec3.atLowerCornerOf(direction.getNormal())));
            }
        }
        return List.copyOf(result);
    }

    private static Vec3 vec(JsonArray value) {
        return new Vec3(value.get(0).getAsDouble(), value.get(1).getAsDouble(), value.get(2).getAsDouble());
    }

    private static ResourceLocation location(JsonObject object, String field) {
        return ResourceLocation.parse(object.get(field).getAsString());
    }

    private static ResourceLocation texture(ResourceLocation path) {
        return path.withPath("textures/" + path.getPath() + ".png");
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    private static JsonObject read(ResourceManager manager, ResourceLocation path) {
        try (var reader = manager.openAsReader(path)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Could not load trident art " + path, e);
        }
    }

    record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float v0, float u1, float v1, Vec3 normal) {}
    record Key(float tick, Vec3 rotation, float scale, float opacity, float bob) {}
    record Patch(Vec3[][] columns, float breakTick, boolean crest) {}
    record WaveProfile(List<Patch> pieces, ResourceLocation texture, float thickness, float opacity,
                       int particleBudget, List<ResourceLocation> particles) {}

    record Clip(List<Key> keys, boolean loop) {
        float duration() {
            return keys.get(keys.size() - 1).tick;
        }

        Key at(float tick) {
            float time = loop ? Math.max(tick, 0) % duration() : Mth.clamp(tick, 0, duration());
            for (int i = 1; i < keys.size(); i++) {
                var from = keys.get(i - 1);
                var to = keys.get(i);
                if (time <= to.tick) {
                    float t = (time - from.tick) / (to.tick - from.tick);
                    return new Key(time, from.rotation.lerp(to.rotation, t), Mth.lerp(t, from.scale, to.scale),
                            Mth.lerp(t, from.opacity, to.opacity), Mth.lerp(t, from.bob, to.bob));
                }
            }
            return keys.get(keys.size() - 1);
        }
    }
}
