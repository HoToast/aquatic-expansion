package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.Coelacanth;
import aquaticexpansion.entity.fish.Coelacanth.Motion;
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

public final class CoelacanthModel extends HierarchicalModel<Coelacanth> {
    private static final float FLEE_EXIT_TICKS = 5.0F;

    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(Coelacanth.ID);
    private final Map<Motion, AnimationDefinition> clips = ReefFishArt.loadAnimations(
            Coelacanth.ID, "default", Motion.class);
    private final List<ModelPart> biteParts;
    private final Vector3f animationVector = new Vector3f();

    public CoelacanthModel() {
        super(RenderType::entityCutout);
        biteParts = clips.get(Motion.BITE).boneAnimations().keySet().stream()
                .map(name -> getAnyDescendantWithName(name).orElseThrow()).toList();
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(Coelacanth fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector)
                || !fish.isInWater() || !fish.isAlive() || fish.isNoAi()) {
            return;
        }

        Motion motion = fish.motion();
        if (motion == Motion.FLEE) {
            sample(Motion.FLEE, fish.motionTicks(ageInTicks), 1.0F);
        } else if (motion == Motion.BITE) {
            sample(Motion.SWIM, ageInTicks, 1.0F);
            biteParts.forEach(ModelPart::resetPose);
            sample(Motion.BITE, fish.motionTicks(ageInTicks), 1.0F);
        } else {
            float fleeWeight = Math.max(0, 1.0F - fish.clientFleeExitTicks(ageInTicks) / FLEE_EXIT_TICKS);
            if (fleeWeight > 0) {
                sample(Motion.FLEE, fish.clientFleeTicks(ageInTicks), fleeWeight);
            }
            Motion base = motion == Motion.CHASE ? Motion.CHASE : Motion.SWIM;
            float loopTime = motion == Motion.IDLE ? ageInTicks * 0.4F : ageInTicks;
            sample(base, loopTime, 1.0F - fleeWeight);
        }
    }

    private void sample(Motion motion, float ageTicks, float weight) {
        KeyframeAnimations.animate(this, clips.get(motion), (long) (ageTicks * 50.0F), weight, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }
}
