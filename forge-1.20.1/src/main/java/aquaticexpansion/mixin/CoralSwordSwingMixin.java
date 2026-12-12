package aquaticexpansion.mixin;

import aquaticexpansion.client.CoralSwordClient;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class CoralSwordSwingMixin {
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;swingingArm:Lnet/minecraft/world/InteractionHand;",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void aquaticExpansion$playCoralThrust(InteractionHand hand, boolean broadcast, CallbackInfo callback) {
        CoralSwordClient.onSwing((LivingEntity) (Object) this, hand);
    }
}
