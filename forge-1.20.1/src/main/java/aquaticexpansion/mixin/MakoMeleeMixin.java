package aquaticexpansion.mixin;

import aquaticexpansion.mako.MakoMelee;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class MakoMeleeMixin {
    @Inject(method = "getPerceivedTargetDistanceSquareForMeleeAttack", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$hullDistance(LivingEntity target, CallbackInfoReturnable<Double> cir) {
        var hull = MakoMelee.hull(target);
        if (hull == null) return;
        Mob mob = (Mob)(Object)this;
        cir.setReturnValue(MakoMelee.clearContact(mob, target)
                ? hull.getBoundingBox().distanceToSqr(mob.position()) : Double.POSITIVE_INFINITY);
    }
}
