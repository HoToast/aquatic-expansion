package aquaticexpansion.mixin;

import aquaticexpansion.client.FlintlockClient;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class RifleScopeMixin {
    @Inject(method = "isScoping", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$rifleScope(CallbackInfoReturnable<Boolean> callback) {
        Player player = (Player) (Object) this;
        if (player.level().isClientSide && FlintlockClient.scopedView(player)) {
            callback.setReturnValue(true);
        }
    }
}
