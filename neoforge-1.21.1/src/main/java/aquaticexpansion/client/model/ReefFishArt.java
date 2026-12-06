package aquaticexpansion.client.model;

import aquaticexpansion.AquaticExpansion;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import org.joml.Vector3f;

public final class ReefFishArt {
    private static final Gson GSON = new Gson();

    private ReefFishArt() {
    }

    public static Map<String, LayerDefinition> loadLayers(String species) {
        Geometry geometry = read("models/entity/" + species + "/model-parts.json", Geometry.class);
        Map<String, LayerDefinition> layers = new HashMap<>();
        for (Variant variant : geometry.variants()) {
            MeshDefinition mesh = new MeshDefinition();
            Map<String, PartDefinition> parents = new HashMap<>();
            for (Part part : variant.parts()) {
                PartDefinition parent = part.parent() == null ? mesh.getRoot() : parents.get(part.parent());
                if (parent == null) {
                    throw new IllegalArgumentException("Missing parent for " + species + "/" + variant.id() + "/" + part.name());
                }

                CubeListBuilder builder = CubeListBuilder.create();
                for (Cube cube : part.cubes()) {
                    int[] uv = cube.texOffs();
                    float[] box = cube.addBox();
                    builder.texOffs(uv[0], uv[1]).addBox(box[0], box[1], box[2], box[3], box[4], box[5],
                            new CubeDeformation(cube.inflate()));
                }
                float[] pivot = part.javaPartPoseOffset();
                float[] rotation = part.defaultRotationDegrees();
                parents.put(part.name(), parent.addOrReplaceChild(part.name(), builder, PartPose.offsetAndRotation(
                        pivot[0], pivot[1], pivot[2], rotation[0] * Mth.DEG_TO_RAD,
                        rotation[1] * Mth.DEG_TO_RAD, rotation[2] * Mth.DEG_TO_RAD)));
            }
            layers.put(variant.id(), LayerDefinition.create(mesh, geometry.textureWidth(), geometry.textureHeight()));
        }
        return layers;
    }

    public static <M extends Enum<M>> Map<M, AnimationDefinition> loadAnimations(
            String species, String variant, Class<M> motionType) {
        Animations file = read(animationPath(species, variant), Animations.class);
        Map<M, AnimationDefinition> animations = new EnumMap<>(motionType);
        file.clips().forEach((name, clip) -> {
            AnimationDefinition.Builder builder = AnimationDefinition.Builder.withLength(clip.durationTicks() / 20.0F);
            if (clip.loop()) {
                builder.looping();
            }
            addChannels(builder, clip.rotationOffsetsDegrees(), AnimationChannel.Targets.ROTATION,
                    frame -> KeyframeAnimations.degreeVec(frame[1], frame[2], frame[3]));
            if (clip.positionOffsets() != null) {
                // The exporter already writes the parent-local Java coordinate system.
                addChannels(builder, clip.positionOffsets(), AnimationChannel.Targets.POSITION,
                        frame -> new Vector3f(frame[1], frame[2], frame[3]));
            }
            if (clip.scaleFactors() != null) {
                addChannels(builder, clip.scaleFactors(), AnimationChannel.Targets.SCALE,
                        frame -> KeyframeAnimations.scaleVec(frame[1], frame[2], frame[3]));
            }
            animations.put(Enum.valueOf(motionType, name.toUpperCase(Locale.ROOT)), builder.build());
        });
        return animations;
    }

    public static boolean hasAnimations(String species, String variant) {
        return hasResource(animationPath(species, variant));
    }

    static <M extends Enum<M>> Map<M, Map<String, float[][]>> loadOpacityFactors(
            String species, String variant, Class<M> motionType) {
        Animations file = read(animationPath(species, variant), Animations.class);
        Map<M, Map<String, float[][]>> factors = new EnumMap<>(motionType);
        file.clips().forEach((name, clip) -> {
            if (clip.opacityFactors() != null && !clip.opacityFactors().isEmpty()) {
                factors.put(Enum.valueOf(motionType, name.toUpperCase(Locale.ROOT)), clip.opacityFactors());
            }
        });
        return factors;
    }

    static Map<String, List<String>> partPaths(String species, String variant) {
        Geometry geometry = read("models/entity/" + species + "/model-parts.json", Geometry.class);
        for (Variant geometryVariant : geometry.variants()) {
            if (!geometryVariant.id().equals(variant)) {
                continue;
            }
            Map<String, List<String>> paths = new HashMap<>();
            for (Part part : geometryVariant.parts()) {
                var path = new ArrayList<String>();
                if (part.parent() != null) {
                    path.addAll(paths.get(part.parent()));
                }
                path.add(part.name());
                paths.put(part.name(), List.copyOf(path));
            }
            return paths;
        }
        throw new IllegalArgumentException("Missing model variant " + species + "/" + variant);
    }

    private static String animationPath(String species, String variant) {
        String path = "entity/" + species + "/" + variant + ".animations.json";
        String dedicated = "modelpart_animations/" + path;
        return hasResource(dedicated) ? dedicated : "animations/" + path;
    }

    private static void addChannels(AnimationDefinition.Builder builder, Map<String, float[][]> tracks,
                                    AnimationChannel.Target target, Function<float[], Vector3f> value) {
        tracks.forEach((part, samples) -> {
            Keyframe[] frames = new Keyframe[samples.length];
            for (int i = 0; i < samples.length; i++) {
                float[] frame = samples[i];
                frames[i] = new Keyframe(frame[0] / 20.0F, value.apply(frame),
                        AnimationChannel.Interpolations.LINEAR);
            }
            builder.addAnimation(part, new AnimationChannel(target, frames));
        });
    }

    public static boolean hasResource(String path) {
        String resource = "assets/" + AquaticExpansion.MOD_ID + "/" + path;
        var modFile = ModList.get().getModFileById(AquaticExpansion.MOD_ID).getFile();
        return Files.isRegularFile(modFile.findResource(resource.split("/")));
    }

    static <T> T read(String path, Class<T> type) {
        String resource = "assets/" + AquaticExpansion.MOD_ID + "/" + path;
        var modFile = ModList.get().getModFileById(AquaticExpansion.MOD_ID).getFile();
        try (Reader reader = Files.newBufferedReader(modFile.findResource(resource.split("/")))) {
            return GSON.fromJson(reader, type);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read " + resource, exception);
        }
    }

    private record Geometry(int textureWidth, int textureHeight, List<Variant> variants) {
    }

    private record Variant(String id, List<Part> parts) {
    }

    private record Part(String name, String parent, float[] javaPartPoseOffset,
                        float[] defaultRotationDegrees, List<Cube> cubes) {
    }

    private record Cube(int[] texOffs, float[] addBox, float inflate) {
    }

    private record Animations(Map<String, Clip> clips) {
    }

    private record Clip(float durationTicks, boolean loop, Map<String, float[][]> rotationOffsetsDegrees,
                        Map<String, float[][]> scaleFactors, Map<String, float[][]> positionOffsets,
                        Map<String, float[][]> opacityFactors) {
    }
}
