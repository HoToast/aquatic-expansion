package aquaticexpansion.client.model;

import aquaticexpansion.entity.fish.Hairtail;
import aquaticexpansion.registry.ModEntityTypes;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class HairtailModel extends HierarchicalModel<Hairtail> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ModEntityTypes.HAIRTAIL_KEY.location(), "main");

    private final ModelPart root;
    private final Vector3f animationVector = new Vector3f();

    public HairtailModel(ModelPart root) {
        super(RenderType::entityCutout);
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        return ReefFishArt.loadLayers(ModEntityTypes.HAIRTAIL_KEY.location().getPath()).get("default");
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Hairtail fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector)) {
            return;
        }
        if (!fish.isInWater() || !fish.isAlive() || fish.isNoAi()) {
            return;
        }

        // The baked pose remains upright as the renderer turns around the vertical axis.
        float partialTick = Mth.clamp(ageInTicks - fish.tickCount, 0.0F, 1.0F);
        float phase = fish.swimAnimationPhase(partialTick);
        float fleeBlend = fish.fleeAnimationBlend(partialTick);
        if (fleeBlend < 1.0F) {
            KeyframeAnimations.animate(this, HairtailAnimations.SWIM,
                    (long) (phase * Hairtail.SWIM_CYCLE_TICKS * 50.0F), 1.0F - fleeBlend, animationVector);
        }
        if (fleeBlend > 0.0F) {
            KeyframeAnimations.animate(this, HairtailAnimations.FLEE,
                    (long) (phase * Hairtail.FLEE_CYCLE_TICKS * 50.0F), fleeBlend, animationVector);
        }
    }
}
