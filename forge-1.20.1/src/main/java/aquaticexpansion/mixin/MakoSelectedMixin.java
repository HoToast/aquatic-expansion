package aquaticexpansion.mixin;

import aquaticexpansion.mako.ArmHands;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
abstract class MakoSelectedMixin {
    @Shadow @Final public Player player;

    // Some harvest checks read Inventory directly, including the vanilla pickaxe tier check.
    @Inject(method = "getSelected", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$selectedTool(CallbackInfoReturnable<ItemStack> result) {
        var tool = ArmHands.lookup(player, EquipmentSlot.MAINHAND);
        if (tool != null) result.setReturnValue(tool);
    }
}
