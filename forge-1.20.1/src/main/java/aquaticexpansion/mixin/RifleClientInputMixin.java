package aquaticexpansion.mixin;

import aquaticexpansion.client.FlintlockClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class RifleClientInputMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void aquaticExpansion$bayonetWhileUsing(CallbackInfo callback) {
        FlintlockClient.attackWhileUsingRifle((Minecraft) (Object) this);
    }
}
