package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.GiantGrouper;
import aquaticexpansion.entity.fish.GiantGrouper.Motion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class GiantGrouperModel extends HierarchicalModel<GiantGrouper> {
    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(GiantGrouper.ID);
    private final Map<Motion, AnimationDefinition> clips = ReefFishArt.loadAnimations(
            GiantGrouper.ID, "default", Motion.class);
    private final Vector3f animationVector = new Vector3f();

    public GiantGrouperModel() {
        super(RenderType::entityCutout);
        clips.putAll(ReefFishArt.loadAnimations(GiantGrouper.ID, "attacks", Motion.class));
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(GiantGrouper fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector)
                || !fish.isAlive() || !fish.isInWater() || fish.isNoAi()) {
            return;
        }
        KeyframeAnimations.animate(this, clips.get(fish.motion()), (long) (fish.motionTicks(ageInTicks) * 50),
                1.0F, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }
}
