package aquaticexpansion.mixin;

import aquaticexpansion.mako.HullDamage;
import aquaticexpansion.mako.MakoEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class MakoDamageMixin {
    // Vanilla fire contact, lava and burning projectiles all set the timer separately from hurt().
    @Inject(method = "setRemainingFireTicks", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$protectPilotFromIgnition(int ticks, CallbackInfo ci) {
        if (ticks <= 0) return;
        Player player = (Player)(Object)this;
        if (player.getVehicle() instanceof MakoEntity chassis && chassis.pilot() == player
                && chassis.fireproof()) ci.cancel();
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$interceptPilotHit(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (HullDamage.redirect((Player)(Object)this, source, amount)) cir.setReturnValue(false);
    }
}
