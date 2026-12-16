package aquaticexpansion.mixin;

import aquaticexpansion.trident.TridentAttacks;
import aquaticexpansion.trident.TridentGeometry;
import aquaticexpansion.trident.VanillaTridentAccess;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Projectile.class)
abstract class TridentEntityImpactMixin {
    @Inject(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/Projectile;onHitEntity(Lnet/minecraft/world/phys/EntityHitResult;)V"))
    private void aquaticExpansion$waveBeforeEntityHit(HitResult hit, CallbackInfo callback) {
        if (!((Object) this instanceof ThrownTrident trident) || trident.level().isClientSide) return;
        var access = (VanillaTridentAccess) trident;
        if (access.aquaticExpansion$spentWave() || TridentAttacks.waveLevel(access.aquaticExpansion$stack()) == 0) return;
        var target = ((EntityHitResult) hit).getEntity();
        var start = trident.position();
        var stop = TridentGeometry.clip(trident.level(), start, start.add(trident.getDeltaMovement()), trident).getLocation();
        var point = TridentGeometry.bodyHit(target, start, stop);
        TridentAttacks.nativeImpact(trident, point, point.y, target);
    }
}
