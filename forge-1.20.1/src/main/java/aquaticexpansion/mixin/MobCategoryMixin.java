package aquaticexpansion.mixin;

import aquaticexpansion.config.WaterAmbientCapConfig;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MobCategory.class, priority = 500)
abstract class MobCategoryMixin {
    @Inject(method = "getMaxInstancesPerChunk()I", at = @At("RETURN"), cancellable = true)
    private void aquaticexpansion$applyWaterAmbientCap(CallbackInfoReturnable<Integer> callback) {
        if ((Object) this == MobCategory.WATER_AMBIENT) {
            int original = callback.getReturnValueI();
            int adjusted = WaterAmbientCapConfig.applyTo(original);
            if (adjusted != original) {
                callback.setReturnValue(adjusted);
            }
        }
    }
}
