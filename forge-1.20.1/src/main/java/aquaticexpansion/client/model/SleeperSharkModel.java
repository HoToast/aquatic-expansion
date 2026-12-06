package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.AbstractMarinePredator.Motion;
import aquaticexpansion.entity.fish.SleeperShark;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class SleeperSharkModel extends HierarchicalModel<SleeperShark> {
    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(SleeperShark.ID);
    private final Map<Clip, AnimationDefinition> clips = ReefFishArt.loadAnimations(SleeperShark.ID, "default", Clip.class);
    private final List<ModelPart> biteParts;
    private final Vector3f animationVector = new Vector3f();

    public SleeperSharkModel() {
        super(RenderType::entityCutout);
        biteParts = clips.get(Clip.BITE).boneAnimations().keySet().stream()
                .map(name -> getAnyDescendantWithName(name).orElseThrow()).toList();
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(SleeperShark shark, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, shark, ageInTicks, animationVector)
                || !shark.isInWater() || !shark.isAlive() || shark.isNoAi()) {
            return;
        }

        double travelX = shark.getX() - shark.xOld;
        double travelY = shark.getY() - shark.yOld;
        double travelZ = shark.getZ() - shark.zOld;
        boolean moving = travelX * travelX + travelY * travelY + travelZ * travelZ > 0.0004;
        Clip swim = shark.motion() == Motion.PREDATE ? Clip.CHASE : moving ? Clip.SWIM : Clip.IDLE;
        sample(swim, ageInTicks * 50.0F);
        float biteMillis = shark.biteAnimationTicks(ageInTicks) * 50.0F;
        if (biteMillis >= 0 && biteMillis < clips.get(Clip.BITE).lengthInSeconds() * 1000.0F) {
            biteParts.forEach(ModelPart::resetPose);
            sample(Clip.BITE, biteMillis);
        }
    }

    private void sample(Clip clip, float milliseconds) {
        KeyframeAnimations.animate(this, clips.get(clip), (long) milliseconds, 1.0F, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer vertexConsumer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, vertexConsumer, light, overlay, red, green, blue, alpha);
    }

    private enum Clip { IDLE, SWIM, CHASE, BITE }
}
