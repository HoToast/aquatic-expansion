package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.Catfish;
import aquaticexpansion.entity.fish.Catfish.Motion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class CatfishModel extends HierarchicalModel<Catfish> {
    private static final float TRANSITION_TICKS = 4.0F;

    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(Catfish.ID);
    private final Map<Motion, AnimationDefinition> clips = ReefFishArt.loadAnimations(Catfish.ID, "default", Motion.class);
    private final Vector3f animationVector = new Vector3f();

    public CatfishModel() {
        super(RenderType::entityCutout);
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(Catfish fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector) || !fish.isAlive()
                || !fish.isInWater()) {
            return;
        }
        Motion motion = fish.motion();
        Motion previous = fish.previousClientMotion();
        float blend = Mth.clamp(fish.clientTransitionTicks(ageInTicks) / TRANSITION_TICKS, 0.0F, 1.0F);
        if (blend < 1.0F && previous != motion && motion != Motion.FLEE) {
            float previousTime = previous == Motion.SWIM ? ageInTicks : fish.previousClientMotionTicks(ageInTicks);
            animateClip(previous, previousTime, 1.0F - blend);
        } else {
            // Flee immediately replaces the digging pose when the fish takes damage.
            blend = 1.0F;
        }
        animateClip(motion, motion == Motion.SWIM ? ageInTicks : fish.motionTicks(ageInTicks), blend);
    }

    private void animateClip(Motion motion, float ticks, float weight) {
        KeyframeAnimations.animate(this, clips.get(motion), (long) (ticks * 50.0F), weight, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }
}
