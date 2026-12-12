package aquaticexpansion.mixin;

import aquaticexpansion.trident.TridentAttacks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LightningRodBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LightningRodBlock.class)
abstract class LightningRodChannelingMixin {
    @Redirect(method = "onProjectileHit", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isThundering()Z"))
    private boolean aquaticExpansion$allowChannelingInRain(Level level) {
        return TridentAttacks.canChannelInWeather(level);
    }
}
