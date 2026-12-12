package aquaticexpansion.mixin;

import aquaticexpansion.client.CoralSwordClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class CoralSwordHumanoidMixin {
    @Inject(method = "setupAttackAnimation", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$replaceVanillaSwing(LivingEntity actor, float age, CallbackInfo callback) {
        if (CoralSwordClient.overridesSwing(actor)) callback.cancel();
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void aquaticExpansion$applyCoralPose(LivingEntity actor, float limbSwing, float limbAmount, float age,
                                                float yaw, float pitch, CallbackInfo callback) {
        CoralSwordClient.poseThirdPerson((HumanoidModel<?>) (Object) this, actor);
    }
}
