package aquaticexpansion.mixin;

import aquaticexpansion.mako.ArmHands;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class MakoHandsMixin {
    @Inject(method = "getItemBySlot", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$armView(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> result) {
        ItemStack override = ArmHands.lookup((Player)(Object)this, slot);
        if (override != null) result.setReturnValue(override);
    }
}
