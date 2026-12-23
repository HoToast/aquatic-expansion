package aquaticexpansion.mixin;

import aquaticexpansion.mako.MakoEntity;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.ElderGuardian;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class MakoEffectMixin {
    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$filterNewEffects(MobEffectInstance effect, Entity source, CallbackInfoReturnable<Boolean> cir) {
        if (((LivingEntity)(Object)this).getVehicle() instanceof MakoEntity
                && effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL
                && !(effect.getEffect() == MobEffects.DIG_SLOWDOWN && source instanceof ElderGuardian)) {
            cir.setReturnValue(false);
        }
    }
}
