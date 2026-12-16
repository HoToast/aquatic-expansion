package aquaticexpansion.mixin;

import aquaticexpansion.trident.TridentAttacks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
abstract class TridentLaunchMixin {
    @Inject(method = "addFreshEntity", at = @At("RETURN"))
    private void aquaticExpansion$afterTridentLaunch(Entity entity, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && entity instanceof ThrownTrident trident
                && trident.getOwner() instanceof Player owner) {
            TridentAttacks.onNativeThrow((ServerLevel) (Object) this, owner, trident);
        }
    }
}
