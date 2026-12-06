package aquaticexpansion.client.model;

import net.minecraft.util.FastColor;

import aquaticexpansion.entity.monster.Glyde;
import aquaticexpansion.entity.projectile.GlydeJellyfish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3f;

public final class GlydeModel<T extends Entity> extends HierarchicalModel<T> {
    private static final float MODEL_UNIT = 1.0F / 16.0F;
    private final ModelPart root;
    private final Map<Animation, AnimationDefinition> animations;
    private final Map<String, Bone> bonesByPath = new HashMap<>();
    private final List<Card> cards;
    private final Vector3f animationVector = new Vector3f();
    @Nullable private AnimationFrame opacityFrame;

    public GlydeModel(ModelPart root, String species) {
        super(RenderType::entityTranslucent);
        this.root = root;
        animations = ReefFishArt.loadAnimations(species, "default", Animation.class);
        var paths = ReefFishArt.partPaths(species, "default");
        Map<Animation, Map<String, float[][]>> opacityTracks = Glyde.ID.equals(species)
                ? ReefFishArt.loadOpacityFactors(species, "default", Animation.class)
                : Map.of();
        bonesByPath.put("", new Bone(List.of(root), Map.of()));
        paths.values().forEach(path -> bonesByPath.put(partPath(path), bakeBone(path, opacityTracks)));
        var mesh = ReefFishArt.read("models/entity/" + species + "/model-cards.json", CardFile.class);
        cards = mesh.cards().stream().map(data -> bakeCard(data, mesh, paths.get(data.part()))).toList();
    }

    private static String partPath(List<String> path) {
        return "/" + String.join("/", path);
    }

    private Bone bakeBone(List<String> path, Map<Animation, Map<String, float[][]>> opacityTracks) {
        List<ModelPart> parts = new ArrayList<>();
        ModelPart part = root;
        parts.add(part);
        for (String child : path) {
            part = part.getChild(child);
            parts.add(part);
        }
        Map<Animation, List<float[][]>> inheritedTracks = new EnumMap<>(Animation.class);
        opacityTracks.forEach((animation, tracks) -> {
            var inherited = path.stream().map(tracks::get).filter(track -> track != null && track.length > 0).toList();
            if (!inherited.isEmpty()) {
                inheritedTracks.put(animation, inherited);
            }
        });
        return new Bone(List.copyOf(parts), Map.copyOf(inheritedTracks));
    }

    private Card bakeCard(CardData data, CardFile mesh, List<String> path) {
        if (path == null || !data.doubleSided() || data.vertices().length != 4 || data.uv().length != 4) {
            throw new IllegalArgumentException("Invalid Glyde model card " + data.part());
        }
        var vertices = new ArrayList<Vertex>();
        for (int i = 0; i < 4; i++) {
            float[] xyz = data.vertices()[i];
            float[] uv = data.uv()[i];
            var position = new Vector3f(xyz[0] * MODEL_UNIT, xyz[1] * MODEL_UNIT, xyz[2] * MODEL_UNIT);
            vertices.add(new Vertex(position, uv[0] / mesh.textureWidth(), uv[1] / mesh.textureHeight()));
        }
        Vector3f corner = vertices.get(0).position();
        Vector3f across = new Vector3f(vertices.get(1).position()).sub(corner);
        Vector3f down = new Vector3f(vertices.get(3).position()).sub(corner);
        return new Card(bonesByPath.get(partPath(path)), List.copyOf(vertices), across.cross(down).normalize());
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbAmount, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        opacityFrame = null;
        float partialTick = age - entity.tickCount;
        if (entity instanceof Glyde glyde) {
            poseGlyde(glyde, age, partialTick);
        } else if (entity instanceof GlydeJellyfish projectile) {
            float bounceTime = projectile.bounceTicks(partialTick);
            if (bounceTime >= 0.0F && bounceTime < GlydeJellyfish.BOUNCE_TICKS) {
                animate(Animation.PROJECTILE_BOUNCE, bounceTime);
            } else {
                animate(Animation.PROJECTILE_FLY, bounceTime >= 0 ? bounceTime - GlydeJellyfish.BOUNCE_TICKS : age);
            }
        }
    }

    private void poseGlyde(Glyde glyde, float age, float partialTick) {
        if (glyde.isDeadOrDying()) {
            float deathTicks = Math.max(0.0F, glyde.deathTime - 1 + partialTick);
            opacityFrame = new AnimationFrame(Animation.DEATH, deathTicks);
            animate(Animation.DEATH, deathTicks);
            return;
        }
        AnimationFrame attack = attackFrame(glyde.attackTicks(partialTick));
        if (attack != null) {
            animate(attack.animation(), attack.ticks());
            return;
        }
        float hurt = glyde.hurtDuration - glyde.hurtTime + partialTick;
        if (glyde.hurtTime > 0 && hurt < 7.0F) {
            animate(Animation.HURT, hurt);
            return;
        }
        double dx = glyde.getX() - glyde.xo;
        double dz = glyde.getZ() - glyde.zo;
        animate(dx * dx + dz * dz > 0.0001 ? Animation.FLOAT_MOVE : Animation.IDLE, age);
    }

    @Nullable
    private static AnimationFrame attackFrame(float attack) {
        if (attack < 0.0F) {
            return null;
        }
        if (attack < Glyde.PREPARE_TICKS) {
            return new AnimationFrame(Animation.ATTACK_PREPARE, attack);
        }
        attack -= Glyde.PREPARE_TICKS;
        if (attack < Glyde.THROW_TICKS) {
            return new AnimationFrame(Animation.ATTACK_THROW, attack);
        }
        attack -= Glyde.THROW_TICKS;
        return attack < Glyde.RECOVER_TICKS ? new AnimationFrame(Animation.ATTACK_RECOVER, attack) : null;
    }

    private void animate(Animation animation, float ticks) {
        KeyframeAnimations.animate(this, animations.get(animation), (long) (Math.max(0.0F, ticks) * 50.0F),
                1.0F, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay,
                               int color) {
        float alpha = FastColor.ARGB32.alpha(color) / 255.0F;
        if (opacityFrame != null) {
            root.visit(pose, (transform, path, index, cube) -> {
                Bone bone = bonesByPath.get(path);
                if (bone.isVisible() && !bone.parts().get(bone.parts().size() - 1).skipDraw) {
                    float faded = alpha * bone.opacity(opacityFrame);
                    if (faded > 0.0F) {
                        cube.compile(transform, buffer, light, overlay, withOpacity(color, faded));
                    }
                }
            });
        } else {
            super.renderToBuffer(pose, buffer, light, overlay, color);
        }
        for (Card card : cards) {
            Bone bone = card.bone();
            float faded = alpha * bone.opacity(opacityFrame);
            if (!bone.isVisible() || faded <= 0.0F) {
                continue;
            }
            pose.pushPose();
            bone.parts().forEach(part -> part.translateAndRotate(pose));
            var transform = pose.last();
            var normal = card.normal();
            for (Vertex vertex : card.vertices()) {
                var point = vertex.position();
                buffer.addVertex(transform.pose(), point.x, point.y, point.z).setColor(withOpacity(color, faded))
                        .setUv(vertex.u(), vertex.v()).setOverlay(overlay).setLight(light)
                        .setNormal(transform, normal.x, normal.y, normal.z);
            }
            pose.popPose();
        }
    }

    private static int withOpacity(int color, float alpha) {
        return color & 0x00FFFFFF | Math.round(255.0F * alpha) << 24;
    }

    private record Bone(List<ModelPart> parts, Map<Animation, List<float[][]>> opacityTracks) {
        private boolean isVisible() {
            return parts.stream().allMatch(part -> part.visible);
        }

        private float opacity(@Nullable AnimationFrame frame) {
            if (frame == null) {
                return 1.0F;
            }
            float opacity = 1.0F;
            for (float[][] track : opacityTracks.getOrDefault(frame.animation(), List.of())) {
                opacity *= sampleOpacity(track, frame.ticks());
            }
            return opacity;
        }

        private static float sampleOpacity(float[][] track, float ticks) {
            float[] previous = track[0];
            if (ticks <= previous[0]) {
                return previous[1];
            }
            for (int i = 1; i < track.length; i++) {
                float[] next = track[i];
                if (ticks <= next[0]) {
                    return Mth.lerp((ticks - previous[0]) / (next[0] - previous[0]), previous[1], next[1]);
                }
                previous = next;
            }
            return previous[1];
        }
    }

    private enum Animation {
        IDLE, FLOAT_MOVE, ATTACK_PREPARE, ATTACK_THROW, ATTACK_RECOVER, HURT, DEATH, PROJECTILE_FLY, PROJECTILE_BOUNCE
    }

    private record AnimationFrame(Animation animation, float ticks) {
    }

    private record CardFile(int textureWidth, int textureHeight, List<CardData> cards) {
    }

    private record CardData(String part, float[][] vertices, float[][] uv, boolean doubleSided) {
    }

    private record Card(Bone bone, List<Vertex> vertices, Vector3f normal) {
    }

    private record Vertex(Vector3f position, float u, float v) {
    }
}
