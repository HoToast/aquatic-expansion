package aquaticexpansion.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import aquaticexpansion.entity.fish.Jellyfish;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class JellyfishModel extends HierarchicalModel<Jellyfish> {
    private enum Clip { SWIM, IDLE, FAST_SWIM, TURN_LEFT, TURN_RIGHT, FLOP }
    private static final String CORE = "manubrium";
    private final PerFaceFishMesh mesh;
    private final PerFaceFishMesh shell;
    private final PerFaceFishMesh core;

    // Split once at load time. The groups share pose objects and submit each face
    // exactly once into the same translucent buffer for correct depth sorting.
    private static PerFaceFishMesh select(PerFaceFishMesh node, boolean luminous) {
        var faces = CORE.equals(node.name()) == luminous ? node.quads() : List.<float[]>of();
        var children = node.children().stream()
                .map(child -> select(child, luminous))
                .filter(java.util.Objects::nonNull)
                .toList();
        if (faces.isEmpty() && children.isEmpty()) return null;
        return new PerFaceFishMesh(node.name(), node.pose(), faces, children);
    }
    private final Map<Clip, AnimationDefinition> clips;
    private final Map<String, Optional<ModelPart>> lookup = new HashMap<>();
    private final List<ModelPart> parts;
    private final Vector3f scratch = new Vector3f();

    public JellyfishModel(Jellyfish.Species species) {
        super(RenderType::entityTranslucent);
        mesh = PerFaceFishMesh.load(species.id);
        clips = ReefFishArt.loadAnimations(species.id, "default", Clip.class);
        clips.putAll(ReefFishArt.loadAnimations(species.id, "stranding/default", Clip.class));
        if (species == Jellyfish.Species.IMMORTAL) {
            shell = select(mesh, false);
            core = select(mesh, true);
        } else {
            shell = mesh;
            core = null;
        }
        index(mesh);
        parts = root().getAllParts().toList();
    }

    private void index(PerFaceFishMesh node) {
        lookup.put(node.name(), Optional.of(node.pose()));
        node.children().forEach(this::index);
    }

    @Override
    public Optional<ModelPart> getAnyDescendantWithName(String name) {
        return lookup.getOrDefault(name, Optional.empty());
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(Jellyfish jelly, float swing, float amount, float age, float yaw, float pitch) {
        for (var part : parts) part.resetPose();
        if (jelly.isStranded()) {
            sample(Clip.FLOP, jelly.strandingAnimationTicks(age), 1);
            return;
        }
        float turn = Mth.clamp(Mth.wrapDegrees(jelly.getYRot() - jelly.yRotO) / 8, -1, 1);
        float moving = Mth.clamp(amount * 13, 0, 1);
        float turning = Math.abs(turn) * moving;
        float ticks = age + jelly.getId() * 7 % 100;
        sample(Clip.IDLE, ticks, 1 - moving);
        sample(Clip.SWIM, ticks, moving - turning);
        sample(turn < 0 ? Clip.TURN_LEFT : Clip.TURN_RIGHT, ticks, turning);
    }

    private void sample(Clip clip, float ticks, float weight) {
        if (weight > 0) KeyframeAnimations.animate(this, clips.get(clip), (long) (ticks * 50), weight, scratch);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        shell.render(stack, buffer, light, overlay, red, green, blue, alpha);
        if (core == null) return;
        int coreLight = LightTexture.pack(15, LightTexture.sky(light));
        core.render(stack, buffer, coreLight, overlay, red, green, blue, alpha);
    }
}
