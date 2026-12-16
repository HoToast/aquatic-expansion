package aquaticexpansion.mixin;

import aquaticexpansion.trident.TridentAttacks;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class TridentRiptideStartMixin {
    @Inject(method = "startAutoSpinAttack", at = @At("TAIL"))
    private void aquaticExpansion$afterRiptideStart(int ticks, CallbackInfo callback) {
        var player = (Player) (Object) this;
        TridentAttacks.onRiptide(player, player.getUseItem());
    }
}
