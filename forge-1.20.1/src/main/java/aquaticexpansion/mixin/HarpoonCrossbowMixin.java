package aquaticexpansion.mixin;

import aquaticexpansion.entity.projectile.HarpoonProjectile;
import aquaticexpansion.item.HarpoonCrossbowItem;
import aquaticexpansion.item.HarpoonItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrossbowItem.class)
abstract class HarpoonCrossbowMixin {
    @Inject(method = "getChargeDuration", at = @At("HEAD"), cancellable = true)
    private static void aquaticExpansion$harpoonChargeDuration(ItemStack stack, CallbackInfoReturnable<Integer> result) {
        if (stack.getItem() instanceof HarpoonCrossbowItem) {
            result.setReturnValue(35 - 5 * HarpoonCrossbowItem.quickChargeLevel(stack));
        }
    }

    @Inject(method = "getArrow", at = @At("HEAD"), cancellable = true)
    private static void aquaticExpansion$createHarpoon(Level level, LivingEntity shooter, ItemStack crossbow,
                                                       ItemStack ammunition, CallbackInfoReturnable<AbstractArrow> result) {
        if (crossbow.getItem() instanceof HarpoonCrossbowItem && ammunition.getItem() instanceof HarpoonItem) {
            var harpoon = new HarpoonProjectile(level, shooter.getEyePosition().add(0, -0.15, 0), ammunition);
            harpoon.prepareCrossbowShot(shooter, EnchantmentHelper.getItemEnchantmentLevel(Enchantments.PIERCING, crossbow));
            result.setReturnValue(harpoon);
        }
    }

    @Inject(method = "shootProjectile", at = @At("HEAD"), cancellable = true)
    private static void aquaticExpansion$rejectInvalidHarpoon(Level level, LivingEntity shooter,
            InteractionHand hand, ItemStack crossbow, ItemStack ammunition, float pitch,
            boolean creative, float speed, float inaccuracy, float angle, CallbackInfo callback) {
        if (crossbow.getItem() instanceof HarpoonCrossbowItem && !(ammunition.getItem() instanceof HarpoonItem)) {
            callback.cancel();
        }
    }
}
