package aquaticexpansion.mixin;

import aquaticexpansion.item.HarpoonCrossbowItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrossbowItem.class)
abstract class HarpoonCrossbowMixin {
    @Inject(method = "getChargeDuration", at = @At("HEAD"), cancellable = true)
    private static void aquaticExpansion$harpoonChargeDuration(ItemStack stack, LivingEntity shooter,
                                                                CallbackInfoReturnable<Integer> result) {
        if (stack.getItem() instanceof HarpoonCrossbowItem) {
            result.setReturnValue(35 - 5 * HarpoonCrossbowItem.quickChargeLevel(stack));
        }
    }

}
