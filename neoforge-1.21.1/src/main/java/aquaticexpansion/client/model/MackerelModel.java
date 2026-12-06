package aquaticexpansion.client.model;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.entity.fish.Mackerel;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

public final class MackerelModel extends HierarchicalModel<Mackerel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "mackerel"), "main");

    private final ModelPart root;
    private final Vector3f animationVector = new Vector3f();

    public MackerelModel(ModelPart root) {
        // The Box UV fin planes have authored faces on both sides.
        super(RenderType::entityCutout);
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        // ModelPart uses parent-relative pivots and the standard Java entity floor at Y = 24.
        PartDefinition fish = mesh.getRoot().addOrReplaceChild("mackerel_root", CubeListBuilder.create(),
                PartPose.offset(0.0F, 24.0F, 0.0F));
        PartDefinition body = fish.addOrReplaceChild("body", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-1.5F, -2.0F, -1.9F, 3.0F, 4.0F, 6.0F)
                        .texOffs(20, 1).addBox(-1.0F, -1.5F, -4.9F, 2.0F, 3.0F, 3.0F)
                        .texOffs(20, 8).addBox(-1.0F, -0.75F, -5.9F, 2.0F, 2.0F, 1.0F)
                        .texOffs(8, 19).addBox(0.0F, -3.6F, -1.1F, 0.0F, 2.0F, 3.0F),
                PartPose.offset(0.0F, -2.95F, -0.85F));

        body.addOrReplaceChild("pectoral_left", CubeListBuilder.create()
                        .texOffs(20, 12).addBox(-1.8F, 0.0F, -0.1F, 2.0F, 0.0F, 3.0F),
                PartPose.offsetAndRotation(-1.05F, 0.6F, -1.5F, 0.0F, 8.0F * Mth.DEG_TO_RAD, -19.0F * Mth.DEG_TO_RAD));
        body.addOrReplaceChild("pectoral_right", CubeListBuilder.create()
                        .texOffs(20, 16).addBox(-0.2F, 0.0F, -0.1F, 2.0F, 0.0F, 3.0F),
                PartPose.offsetAndRotation(1.05F, 0.6F, -1.5F, 0.0F, -8.0F * Mth.DEG_TO_RAD, 19.0F * Mth.DEG_TO_RAD));
        body.addOrReplaceChild("pelvic_left", CubeListBuilder.create()
                        .texOffs(21, 23).addBox(-1.05F, 0.0F, 0.0F, 1.0F, 0.0F, 2.0F),
                PartPose.offsetAndRotation(-0.55F, 1.82F, 0.85F, 0.0F, 12.0F * Mth.DEG_TO_RAD, -38.0F * Mth.DEG_TO_RAD));
        body.addOrReplaceChild("pelvic_right", CubeListBuilder.create()
                        .texOffs(21, 26).addBox(0.05F, 0.0F, 0.0F, 1.0F, 0.0F, 2.0F),
                PartPose.offsetAndRotation(0.55F, 1.82F, 0.85F, 0.0F, -12.0F * Mth.DEG_TO_RAD, 38.0F * Mth.DEG_TO_RAD));

        PartDefinition rearBody = body.addOrReplaceChild("rear_body", CubeListBuilder.create()
                        .texOffs(0, 11).addBox(-1.0F, -1.5F, -0.35F, 2.0F, 3.0F, 3.0F)
                        .texOffs(16, 19).addBox(0.0F, -2.12F, 0.25F, 0.0F, 1.0F, 2.0F)
                        .texOffs(12, 11).addBox(-0.5F, -0.6F, 2.3F, 1.0F, 1.0F, 2.0F),
                PartPose.offset(0.0F, 0.0F, 4.0F));
        rearBody.addOrReplaceChild("caudal_fin", CubeListBuilder.create()
                        .texOffs(0, 19).addBox(0.0F, -2.5F, -0.83F, 0.0F, 5.0F, 3.0F),
                PartPose.offset(0.0F, -0.1F, 3.93F));

        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Mackerel fish, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (StrandingAnimations.animate(this, fish, ageInTicks, animationVector)) {
            return;
        }
        if (!fish.isInWater() || !fish.isAlive()) {
            return;
        }

        float partialTick = Mth.clamp(ageInTicks - fish.tickCount, 0.0F, 1.0F);
        float phase = fish.swimAnimationPhase(partialTick);
        float fleeBlend = fish.fleeAnimationBlend(partialTick);
        if (fleeBlend < 1.0F) {
            KeyframeAnimations.animate(this, MackerelAnimations.SWIM,
                    (long) (phase * Mackerel.SWIM_CYCLE_TICKS * 50.0F), 1.0F - fleeBlend, animationVector);
        }
        if (fleeBlend > 0.0F) {
            KeyframeAnimations.animate(this, MackerelAnimations.FLEE,
                    (long) (phase * Mackerel.FLEE_CYCLE_TICKS * 50.0F), fleeBlend, animationVector);
        }
    }
}
