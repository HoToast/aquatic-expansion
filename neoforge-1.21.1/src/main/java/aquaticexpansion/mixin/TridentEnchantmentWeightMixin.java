package aquaticexpansion.mixin;

import aquaticexpansion.registry.ModEnchantments;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EnchantmentInstance.class)
abstract class TridentEnchantmentWeightMixin {
    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/Enchantment;getWeight()I"))
    private static int aquaticExpansion$tridentSelectionWeight(Enchantment definition, net.minecraft.core.Holder<Enchantment> enchantment, int level) {
        return ModEnchantments.selectionWeight(enchantment, definition.getWeight());
    }
}
