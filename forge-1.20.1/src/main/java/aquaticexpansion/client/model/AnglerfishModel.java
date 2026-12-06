package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.Anglerfish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class AnglerfishModel extends HierarchicalModel<Anglerfish> {
    private final PerFaceFishMesh mesh;
    private final Map<Clip, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public AnglerfishModel() {
        super(RenderType::entityCutout);
        this.mesh = PerFaceFishMesh.load(Anglerfish.ID);
        this.animations = ReefFishArt.loadAnimations(Anglerfish.ID, "default", Clip.class);
        if (ReefFishArt.hasAnimations(Anglerfish.ID, "ambush")) {
            animations.putAll(ReefFishArt.loadAnimations(Anglerfish.ID, "ambush", Clip.class));
        }
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }

    @Override
    public void setupAnim(Anglerfish fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector)) {
            return;
        }
        if (fish.isAlive() && fish.isInWater()) {
            var clip = switch (fish.motion()) {
                case IDLE -> Clip.IDLE;
                case SWIM -> Clip.SWIM;
                case FLEE -> Clip.FLEE;
                case AMBUSH -> Clip.AMBUSH_IDLE;
                case SWALLOW -> Clip.AMBUSH_STRIKE;
                case RECOVER -> Clip.AMBUSH_RECOVER;
            };
            var animation = animations.get(clip);
            if (animation != null) {
                KeyframeAnimations.animate(this, animation, (long) (fish.motionTicks(ageInTicks) * 50.0F),
                        1.0F, animationVector);
            }
        }
    }

    private enum Clip { IDLE, SWIM, FLEE, AMBUSH_IDLE, AMBUSH_STRIKE, AMBUSH_RECOVER }
}
