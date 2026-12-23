package aquaticexpansion.mixin;

import aquaticexpansion.mako.MakoMelee;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class MakoMeleeMixin {
    @Shadow protected abstract AABB getAttackBoundingBox();

    @Inject(method = "isWithinMeleeAttackRange", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$hullContact(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        var hull = MakoMelee.hull(target);
        if (hull == null) return;
        cir.setReturnValue(getAttackBoundingBox().intersects(hull.getBoundingBox())
                && MakoMelee.clearContact((Mob)(Object)this, target));
    }
}
