package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.AbstractMarinePredator.Motion;
import aquaticexpansion.entity.fish.HumpheadWrasse;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class HumpheadWrasseModel extends HierarchicalModel<HumpheadWrasse> {
    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(HumpheadWrasse.ID);
    private final Map<Clip, AnimationDefinition> clips =
            ReefFishArt.loadAnimations(HumpheadWrasse.ID, "default", Clip.class);
    private final Vector3f animationVector = new Vector3f();

    public HumpheadWrasseModel() {
        super(RenderType::entityCutout);
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(HumpheadWrasse fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (!fish.isAlive() || fish.isNoAi() || StrandingAnimations.animate(this, fish, ageInTicks, animationVector)
                || !fish.isInWater()) {
            return;
        }

        Clip movement = switch (fish.motion()) {
            case PREDATE -> Clip.CHASE;
            case FLEE -> Clip.FLEE;
            default -> limbSwingAmount < 0.02F && clips.containsKey(Clip.IDLE) ? Clip.IDLE : Clip.SWIM;
        };
        sample(movement, fish.motionTicks(ageInTicks));
        float biteTicks = fish.biteAnimationTicks(ageInTicks);
        if (fish.motion() != Motion.FLEE && biteTicks >= 0 && biteTicks < clips.get(Clip.BITE).lengthInSeconds() * 20) {
            getAnyDescendantWithName("head").orElseThrow().resetPose();
            getAnyDescendantWithName("upper_jaw").orElseThrow().resetPose();
            getAnyDescendantWithName("lower_jaw").orElseThrow().resetPose();
            sample(Clip.BITE, biteTicks);
        }
    }

    private void sample(Clip clip, float ticks) {
        KeyframeAnimations.animate(this, clips.get(clip), (long) (ticks * 50.0F), 1.0F, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }

    private enum Clip { IDLE, SWIM, CHASE, BITE, FLEE }
}
