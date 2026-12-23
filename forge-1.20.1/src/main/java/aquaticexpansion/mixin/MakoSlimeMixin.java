package aquaticexpansion.mixin;

import aquaticexpansion.mako.MakoMelee;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Slime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Slime.class)
abstract class MakoSlimeMixin {
    // Slime contact in 1.20.1 bypasses Mob's melee range method.
    @Redirect(method = "dealDamage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/Slime;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D"))
    private double aquaticExpansion$touchHull(Slime slime, Entity target) {
        return MakoMelee.clearContact(slime, target) ? MakoMelee.distanceSqr(slime, target) : Double.POSITIVE_INFINITY;
    }
}
