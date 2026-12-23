package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.LeopardShark;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class LeopardSharkModel extends HierarchicalModel<LeopardShark> {
    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(LeopardShark.ID);
    private final Map<Clip, AnimationDefinition> clips = ReefFishArt.loadAnimations(LeopardShark.ID, "default", Clip.class);
    private final Vector3f animationVector = new Vector3f();

    public LeopardSharkModel() {
        super(RenderType::entityCutout);
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(LeopardShark shark, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, shark, ageInTicks, animationVector)
                || !shark.isInWater() || !shark.isAlive() || shark.isNoAi()) {
            return;
        }

        float bite = shark.biteAnimationTicks(ageInTicks);
        if (bite >= 0 && bite < 9) {
            sample(Clip.BITE, bite, 1);
            return;
        }
        float phase = shark.swimPhase(ageInTicks - shark.tickCount);
        float fast = shark.chaseBlend();
        float turn = shark.turnBlend();
        float turning = Math.abs(turn) * (1 - fast);
        sample(Clip.SWIM, phase * 28, 1 - fast - turning);
        sample(Clip.CHASE, phase * 16, fast);
        sample(turn < 0 ? Clip.TURN_LEFT : Clip.TURN_RIGHT, phase * 28, turning);
    }

    private void sample(Clip clip, float ticks, float weight) {
        if (weight > 0) {
            KeyframeAnimations.animate(this, clips.get(clip), (long) (ticks * 50), weight, animationVector);
        }
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer vertexConsumer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, vertexConsumer, light, overlay, red, green, blue, alpha);
    }

    private enum Clip { SWIM, CHASE, TURN_LEFT, TURN_RIGHT, BITE }
}
