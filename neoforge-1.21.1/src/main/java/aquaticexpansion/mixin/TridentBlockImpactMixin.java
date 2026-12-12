package aquaticexpansion.mixin;

import aquaticexpansion.trident.TridentAttacks;
import aquaticexpansion.trident.TridentGeometry;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractArrow.class)
abstract class TridentBlockImpactMixin {
    @Shadow protected boolean inGround;

    @Inject(method = "onHitBlock", at = @At("HEAD"))
    private void aquaticExpansion$waveOnBlock(BlockHitResult hit, CallbackInfo callback) {
        if (!inGround && (Object) this instanceof ThrownTrident trident) {
            TridentAttacks.nativeImpact(trident, TridentGeometry.outside(hit), hit.getLocation().y, null);
        }
    }
}
