package aquaticexpansion.mixin;

import aquaticexpansion.trident.RiptideWave;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class TridentRiptideEndMixin {
    @Shadow protected int autoSpinAttackTicks;

    @Inject(method = "checkAutoSpinAttack", at = @At("TAIL"))
    private void aquaticExpansion$clearFinishedRiptide(AABB from, AABB to, CallbackInfo callback) {
        if (autoSpinAttackTicks <= 0 && (Object) this instanceof Player player && player.level() instanceof ServerLevel) {
            RiptideWave.end(player);
        }
    }
}
