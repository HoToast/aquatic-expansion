package aquaticexpansion.mixin;

import aquaticexpansion.advancement.SeaDrakeHunt;
import aquaticexpansion.entity.fish.SeaDrake;
import aquaticexpansion.entity.projectile.FlintlockPellet;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class AdvancementCombatMixin {
    @Redirect(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"))
    private void aquaticExpansion$trackDrakeDamage(LivingEntity entity, float health,
                                                   DamageSource source, float amount) {
        float previousHealth = entity.getHealth();
        entity.setHealth(health);
        if (entity instanceof SeaDrake drake && !drake.level().isClientSide && drake.getHealth() < previousHealth) {
            SeaDrakeHunt.recordDamage(drake, source, previousHealth);
        }
    }

    @Inject(method = "die", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/LivingEntity;dead:Z", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void aquaticExpansion$trackFinalBlow(DamageSource source, CallbackInfo ci) {
        LivingEntity victim = (LivingEntity) (Object) this;
        if (victim.level().isClientSide) {
            return;
        }
        if (victim instanceof SeaDrake drake) {
            SeaDrakeHunt.onDeath(drake, source);
        }
        if (source.getDirectEntity() instanceof FlintlockPellet pellet) {
            pellet.recordAdvancementKill(victim, source);
        }
    }
}
