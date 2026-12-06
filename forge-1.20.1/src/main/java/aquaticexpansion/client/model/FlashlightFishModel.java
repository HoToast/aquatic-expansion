package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.FlashlightFish;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

public final class FlashlightFishModel extends HierarchicalModel<FlashlightFish> {
    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(FlashlightFish.ID);
    private final Map<Clip, AnimationDefinition> clips = ReefFishArt.loadAnimations(FlashlightFish.ID, "default", Clip.class);
    private final Vector3f animationVector = new Vector3f();

    public FlashlightFishModel() {
        super(RenderType::entityCutout);
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(FlashlightFish fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (!fish.isAlive() || fish.isNoAi() || StrandingAnimations.animate(this, fish, ageInTicks, animationVector)
                || !fish.isInWater()) {
            return;
        }
        var animation = clips.get(fish.isFleeing() ? Clip.FLEE : Clip.SWIM);
        KeyframeAnimations.animate(this, animation, (long) (ageInTicks * 50.0F), 1.0F, animationVector);
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }

    private enum Clip { SWIM, FLEE }
}
