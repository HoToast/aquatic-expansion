package aquaticexpansion.client.model;

import aquaticexpansion.entity.monster.DrownedFisherman;
import aquaticexpansion.entity.monster.DrownedFisherman.Animation;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.DrownedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Vector3f;

public final class DrownedFishermanModel extends HierarchicalModel<DrownedFisherman> implements ArmedModel {
    private static final float BAG_CLEARANCE_ANGLE = 16.0F * Mth.DEG_TO_RAD;
    private static final float BAG_PREVIEW_STRIDE = 0.38F;
    private final ModelPart root;
    private final ModelPart fisherman;
    private final ModelPart body;
    private final ModelPart head;
    private final DrownedModel<DrownedFisherman> landPose;
    private final Map<Animation, AnimationDefinition> animations;
    private final Vector3f animationVector = new Vector3f();

    public DrownedFishermanModel(ModelPart root, Map<Animation, AnimationDefinition> animations,
                                DrownedModel<DrownedFisherman> landPose) {
        this.root = root;
        this.fisherman = root.getChild("drowned_fisherman_root");
        this.body = fisherman.getChild("body");
        this.head = body.getChild("head");
        this.animations = animations;
        this.landPose = landPose;
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(DrownedFisherman entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float partialTick = ageInTicks - entity.tickCount;
        Animation animation = entity.animation(partialTick, limbSwingAmount > 0.04F);
        boolean ordinaryActivity = animation == Animation.IDLE || animation == Animation.MOVE;
        if (ordinaryActivity && entity.onGround() && !entity.isInWaterOrBubble()) {
            landPose.attackTime = attackTime;
            landPose.riding = riding;
            landPose.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
            landPose.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            copyRotation(body.getChild("right_arm"), landPose.rightArm);
            copyRotation(body.getChild("left_arm"), landPose.leftArm);
            copyRotation(body.getChild("right_leg"), landPose.rightLeg);
            copyRotation(body.getChild("left_leg"), landPose.leftLeg);
            if (animation == Animation.MOVE) {
                float stride = Mth.clamp(limbSwingAmount / BAG_PREVIEW_STRIDE, 0.0F, 1.0F);
                body.getChild("harpoon_bag").xRot += BAG_CLEARANCE_ANGLE * stride;
            }
        } else {
            float ticks = entity.animationTicks(animation, partialTick);
            KeyframeAnimations.animate(this, animations.get(animation), (long) (ticks * 50.0F), 1.0F, animationVector);
        }
        if (ordinaryActivity) {
            head.yRot += netHeadYaw * Mth.DEG_TO_RAD;
            head.xRot += headPitch * Mth.DEG_TO_RAD;
        }
    }

    private static void copyRotation(ModelPart target, ModelPart source) {
        target.setRotation(source.xRot, source.yRot, source.zRot);
    }

    public void translateToHead(PoseStack pose) {
        fisherman.translateAndRotate(pose);
        body.translateAndRotate(pose);
        head.translateAndRotate(pose);
    }

    @Override
    public void translateToHand(HumanoidArm arm, PoseStack pose) {
        boolean right = arm == HumanoidArm.RIGHT;
        String side = right ? "right" : "left";
        ModelPart upper = body.getChild(side + "_arm");
        ModelPart forearm = upper.getChild(side + "_forearm");
        fisherman.translateAndRotate(pose);
        body.translateAndRotate(pose);
        upper.translateAndRotate(pose);
        forearm.translateAndRotate(pose);
        forearm.getChild(side + "_hand").translateAndRotate(pose);
        // Cancel the subsequent vanilla hand-layer palm offset at the authored hand anchor.
        pose.translate((right ? 1.0 : -1.0) / 16.0, -10.0 / 16.0, 2.0 / 16.0);
    }
}
