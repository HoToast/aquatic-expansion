package aquaticexpansion.mixin;

import aquaticexpansion.trident.TridentDamage;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class TridentDamageMixin {
    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$spiritIgnoresArmor(DamageSource source, float damage, CallbackInfoReturnable<Float> result) {
        // The vanilla bypasses_armor tag also implies bypasses_shield.
        if (source.is(TridentDamage.SPIRIT)) result.setReturnValue(damage);
    }

    @Redirect(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V"))
    private void aquaticExpansion$useOnlyWaveImpulse(LivingEntity target, double strength, double x, double z,
                                                    DamageSource source, float damage) {
        if (!TridentDamage.independent(source)) target.knockback(strength, x, z);
    }
}
