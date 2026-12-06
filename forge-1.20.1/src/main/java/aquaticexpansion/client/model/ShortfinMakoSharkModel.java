package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.AbstractMarinePredator.Motion;
import aquaticexpansion.entity.fish.ShortfinMakoShark;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class ShortfinMakoSharkModel extends HierarchicalModel<ShortfinMakoShark> {
    private final PerFaceFishMesh mesh;
    private final Map<Clip, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public ShortfinMakoSharkModel() {
        super(RenderType::entityCutout);
        mesh = PerFaceFishMesh.load(ShortfinMakoShark.ID);
        animations = ReefFishArt.loadAnimations(ShortfinMakoShark.ID, "default", Clip.class);
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(ShortfinMakoShark shark, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (!shark.isAlive() || shark.isNoAi()) {
            return;
        }
        if (shark.motion() == Motion.BREACH) {
            sample(Clip.BREACH, shark.motionTicks(ageInTicks));
            return;
        }
        if (StrandingAnimations.animate(this, shark, ageInTicks, animationVector) || !shark.isInWater()) {
            return;
        }
        sample(shark.motion() == Motion.PREDATE ? Clip.CHASE : Clip.SWIM, shark.motionTicks(ageInTicks));
        float biteTicks = shark.biteAnimationTicks(ageInTicks);
        if (biteTicks >= 0 && biteTicks < animations.get(Clip.BITE).lengthInSeconds() * 20) {
            getAnyDescendantWithName("head").orElseThrow().resetPose();
            getAnyDescendantWithName("upper_jaw").orElseThrow().resetPose();
            getAnyDescendantWithName("lower_jaw").orElseThrow().resetPose();
            sample(Clip.BITE, biteTicks);
        }
    }

    private void sample(Clip clip, float ticks) {
        KeyframeAnimations.animate(this, animations.get(clip), (long) (ticks * 50.0F), 1.0F, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }

    private enum Clip { SWIM, CHASE, BITE, BREACH }
}
