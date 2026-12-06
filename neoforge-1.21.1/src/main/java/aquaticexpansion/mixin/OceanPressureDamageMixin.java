package aquaticexpansion.mixin;

import aquaticexpansion.effect.OceanPressure;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LivingEntity.class)
abstract class OceanPressureDamageMixin {
    @Shadow protected float lastHurt;

    // Pressure bypasses the existing cooldown, and must leave it available to ordinary hits.
    @Redirect(method = "hurt", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/LivingEntity;invulnerableTime:I"))
    private void aquaticExpansion$keepOrdinaryCooldown(LivingEntity entity, int ticks, DamageSource source, float damage) {
        if (!source.is(OceanPressure.DAMAGE_TYPE)) {
            entity.invulnerableTime = ticks;
        }
    }

    @Redirect(method = "hurt", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/LivingEntity;lastHurt:F"))
    private void aquaticExpansion$keepOrdinaryLastHit(LivingEntity entity, float previousHit, DamageSource source, float damage) {
        if (!source.is(OceanPressure.DAMAGE_TYPE)) {
            lastHurt = previousHit;
        }
    }
}
