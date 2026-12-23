package aquaticexpansion.mixin;

import aquaticexpansion.mako.MakoMelee;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MeleeAttackGoal.class)
abstract class MakoMeleeGoalMixin {
    @Shadow @Final protected PathfinderMob mob;
    @Shadow protected abstract double getAttackReachSqr(LivingEntity target);

    // 1.20.1 has a separate centre-distance fallback if no path to the rider was found.
    @Inject(method = "canUse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/goal/MeleeAttackGoal;getAttackReachSqr(Lnet/minecraft/world/entity/LivingEntity;)D"),
            cancellable = true)
    private void aquaticExpansion$adjacentHull(CallbackInfoReturnable<Boolean> cir) {
        LivingEntity target = mob.getTarget();
        if (MakoMelee.hull(target) != null) {
            cir.setReturnValue(mob.getPerceivedTargetDistanceSquareForMeleeAttack(target) <= getAttackReachSqr(target));
        }
    }
}
