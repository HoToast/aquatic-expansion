package aquaticexpansion.mixin;

import aquaticexpansion.effect.Paralysis;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class ParalysisMobMixin implements Paralysis.MobActions {
    @Shadow @Final protected GoalSelector goalSelector;

    @Override
    public void aquaticExpansion$stopGoals() {
        goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning).forEach(WrappedGoal::stop);
    }

    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$pauseAi(CallbackInfo ci) {
        if (Paralysis.isActive((Mob) (Object) this)) {
            ci.cancel();
        }
    }
}
