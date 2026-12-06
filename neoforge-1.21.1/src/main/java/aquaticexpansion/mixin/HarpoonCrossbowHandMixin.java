package aquaticexpansion.mixin;

import aquaticexpansion.item.HarpoonCrossbowItem;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ItemInHandRenderer.class)
abstract class HarpoonCrossbowHandMixin {
    @Redirect(method = {"evaluateWhichHandsToRender", "selectionUsingItemWhileHoldingBowLike", "isChargedCrossbow"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
    private static boolean aquaticExpansion$recognizeCrossbowForHandSelection(ItemStack stack, Item item) {
        return stack.is(item) || item == Items.CROSSBOW && stack.getItem() instanceof HarpoonCrossbowItem;
    }
}
