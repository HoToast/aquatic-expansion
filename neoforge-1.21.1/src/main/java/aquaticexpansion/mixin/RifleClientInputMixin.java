package aquaticexpansion.mixin;

import aquaticexpansion.client.FlintlockClient;
import aquaticexpansion.item.FlintlockItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class RifleClientInputMixin {
    @Inject(method = "handleKeybinds", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z", ordinal = 0))
    private void aquaticExpansion$flintlockControls(CallbackInfo callback) {
        FlintlockClient.handleControls((Minecraft) (Object) this);
    }

    @Redirect(method = "handleKeybinds", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;releaseUsingItem(Lnet/minecraft/world/entity/player/Player;)V"))
    private void aquaticExpansion$continueReload(MultiPlayerGameMode mode, Player player) {
        if (!FlintlockItem.isReloading(player)) mode.releaseUsingItem(player);
    }
}
