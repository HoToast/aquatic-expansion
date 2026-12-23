package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.Chimaera;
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

public final class ChimaeraModel extends HierarchicalModel<Chimaera> {
    private final PerFaceFishMesh mesh = PerFaceFishMesh.load(Chimaera.ID);
    private final Map<Clip, AnimationDefinition> swim = ReefFishArt.loadAnimations(Chimaera.ID, "default", Clip.class);
    private final Map<Clip, AnimationDefinition> turns = ReefFishArt.loadAnimations(Chimaera.ID, "turn", Clip.class);
    private final Vector3f animationVector = new Vector3f();

    public ChimaeraModel() {
        super(RenderType::entityCutout);
    }

    @Override
    public ModelPart root() {
        return mesh.pose();
    }

    @Override
    public void setupAnim(Chimaera fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector) || !fish.isAlive()
                || !fish.isInWaterOrBubble()) {
            return;
        }

        float partialTick = Mth.clamp(ageInTicks - fish.tickCount, 0.0F, 1.0F);
        float flee = fish.fleeBlend(partialTick);
        float moving = Math.max(flee, Mth.clamp(limbSwingAmount * 12.0F, 0.0F, 1.0F));
        float phase = fish.swimPhase(partialTick);
        blend(swim.get(Clip.IDLE), ageInTicks / 76.0F, (1.0F - moving) * (1.0F - flee));
        blend(swim.get(Clip.SWIM), phase, moving * (1.0F - flee));
        blend(swim.get(Clip.FLEE), phase, flee);

        float turn = Mth.wrapDegrees(fish.getYRot() - fish.yRotO);
        blend(turns.get(turn < 0.0F ? Clip.TURN_LEFT : Clip.TURN_RIGHT), phase,
                Mth.clamp(Math.abs(turn) / 10.0F, 0.0F, 1.0F));
    }

    private void blend(AnimationDefinition clip, float cycles, float weight) {
        if (clip != null && weight > 0.0F) {
            double phase = cycles - Math.floor(cycles);
            KeyframeAnimations.animate(this, clip, (long) (phase * clip.lengthInSeconds() * 1000), weight,
                    animationVector);
        }
    }

    @Override
    public void renderToBuffer(PoseStack stack, VertexConsumer buffer, int light, int overlay,
                               float red, float green, float blue, float alpha) {
        mesh.render(stack, buffer, light, overlay, red, green, blue, alpha);
    }

    private enum Clip {
        IDLE, SWIM, FLEE, TURN_LEFT, TURN_RIGHT
    }
}
