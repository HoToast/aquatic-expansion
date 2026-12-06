package aquaticexpansion.client.model;

import aquaticexpansion.entity.monster.AbstractShipwreckDrowned;
import aquaticexpansion.entity.monster.DrownedCaptain;
import aquaticexpansion.entity.monster.DrownedSailor;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Map;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.DrownedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class DrownedCrewModel<T extends AbstractShipwreckDrowned> extends HierarchicalModel<T> {
    private final List<ModelPart> outfits;
    private final Map<Animation, AnimationDefinition> animations;
    private final DrownedModel<T> vanillaPose;
    private final Vector3f animationVector = new Vector3f();
    private ModelPart root;

    public DrownedCrewModel(List<ModelPart> outfits, Map<Animation, AnimationDefinition> animations,
                            DrownedModel<T> vanillaPose) {
        this.outfits = outfits;
        this.animations = animations;
        this.vanillaPose = vanillaPose;
        root = outfits.get(0);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbAmount, float age, float headYaw, float headPitch) {
        root = outfits.get(entity instanceof DrownedSailor sailor ? sailor.outfit() : 0);
        root.getAllParts().forEach(ModelPart::resetPose);
        float partialTick = age - entity.tickCount;
        Animation movement = entity.isVisuallySwimming() ? Animation.SWIM
                : limbAmount > 0.04F ? Animation.WALK : Animation.IDLE;
        float movementTicks = movement == Animation.IDLE ? age : limbSwing * 5.0F;
        if (entity instanceof DrownedCaptain captain && entity.isDeadOrDying()) {
            float deathTicks = Math.max(0.0F, entity.deathTime - 1 + partialTick);
            switch (captain.deathAnimation()) {
                case LAND -> animate(Animation.DEATH_LAND, deathTicks);
                case WATER -> animate(Animation.DEATH, deathTicks);
                // The death event can arrive before the server's animation selection.
                case PENDING -> animate(Animation.IDLE, age);
            }
            return;
        }
        if (entity instanceof DrownedCaptain captain && captain.action() != DrownedCaptain.Action.NONE) {
            Animation action = Animation.valueOf(captain.action().name());
            if (action == Animation.GUN_AIM || action == Animation.GUN_FIRE
                    || action == Animation.WEAPON_SWITCH_TO_MELEE || action == Animation.WEAPON_SWITCH_TO_RANGED) {
                // These clips only animate the upper body. Keep the movement clip's legs.
                animate(movement, movementTicks);
                root.getChild("head").resetPose();
                root.getChild("body").resetPose();
                root.getChild("right_arm").resetPose();
                root.getChild("left_arm").resetPose();
            }
            float ticks = captain.actionTicks(partialTick);
            animate(action, action == Animation.GUN_FIRE ? ticks + DrownedCaptain.GUN_FIRE_ANIMATION_OFFSET : ticks);
        } else if (entity instanceof DrownedSailor sailor && !entity.isDeadOrDying()) {
            float bladeTicks = sailor.bladeSwingTicks(partialTick);
            if (sailor.hasBlade() && bladeTicks >= 0.0F && bladeTicks < DrownedSailor.BLADE_SWING_TICKS) {
                animate(Animation.MELEE, bladeTicks);
            } else if (!sailor.hasBlade() && attackTime > 0.0F) {
                applyVanillaSwing(entity, limbSwing, limbAmount, age, headYaw, headPitch, partialTick);
            } else {
                animate(movement, movementTicks);
            }
        } else {
            animate(movement, movementTicks);
        }
        root.getChild("head").yRot += headYaw * Mth.DEG_TO_RAD;
        root.getChild("head").xRot += headPitch * Mth.DEG_TO_RAD;
    }

    private void animate(Animation animation, float ticks) {
        KeyframeAnimations.animate(this, animations.get(animation), (long) (ticks * 50.0F), 1.0F, animationVector);
    }

    private void applyVanillaSwing(T entity, float limbSwing, float limbAmount, float age, float headYaw,
                                   float headPitch, float partialTick) {
        vanillaPose.attackTime = attackTime;
        vanillaPose.riding = riding;
        vanillaPose.prepareMobModel(entity, limbSwing, limbAmount, partialTick);
        vanillaPose.setupAnim(entity, limbSwing, limbAmount, age, headYaw, headPitch);
        root.getChild("right_arm").copyFrom(vanillaPose.rightArm);
        root.getChild("left_arm").copyFrom(vanillaPose.leftArm);
        root.getChild("right_leg").copyFrom(vanillaPose.rightLeg);
        root.getChild("left_leg").copyFrom(vanillaPose.leftLeg);
    }

    public void translateToHead(PoseStack pose) {
        root.getChild("head").translateAndRotate(pose);
    }

    public void translateToHand(HumanoidArm arm, PoseStack pose) {
        boolean right = arm == HumanoidArm.RIGHT;
        armPart(arm).translateAndRotate(pose);
        pose.translate((right ? -0.55 : 0.55) / 16.0, 9.3 / 16.0, -0.35 / 16.0);
    }

    public void orientBlade(HumanoidArm arm, PoseStack pose) {
        var part = armPart(arm);
        var inverseArm = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot).conjugate();
        var down = inverseArm.transform(new Vector3f(0.0F, 1.0F, 0.0F));
        var tip = new Vector3f(0.0F, 0.0F, -1.0F).rotateX(13.0F * Mth.DEG_TO_RAD).rotateY(22.0F * Mth.DEG_TO_RAD);
        var edge = down.fma(-tip.dot(down), tip);
        if (edge.lengthSquared() < 1.0E-5F) {
            edge.set(1.0F, 0.0F, 0.0F).fma(-tip.x, tip);
        }
        edge.normalize();
        var axes = new Matrix3f().setColumn(0, edge).setColumn(1, tip).setColumn(2, edge.cross(tip, new Vector3f()));
        pose.mulPose(new Quaternionf().setFromNormalized(axes));
    }

    private ModelPart armPart(HumanoidArm arm) {
        return root.getChild(arm == HumanoidArm.RIGHT ? "right_arm" : "left_arm");
    }

    public enum Animation {
        IDLE, WALK, SWIM, MELEE, GUN_AIM, GUN_FIRE, WEAPON_SWITCH_TO_MELEE, WEAPON_SWITCH_TO_RANGED, DEATH, DEATH_LAND
    }
}
