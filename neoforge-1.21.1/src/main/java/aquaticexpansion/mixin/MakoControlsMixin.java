package aquaticexpansion.mixin;

import aquaticexpansion.client.MakoRenderer;
import aquaticexpansion.mako.DriveInput;
import aquaticexpansion.mako.MakoDrive;
import aquaticexpansion.mako.MakoEntity;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MakoControlsMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void aquaticExpansion$pilotKeys(CallbackInfo ci) {
        Minecraft mc = (Minecraft)(Object)this;
        var lamps = MakoRenderer.LIGHTS;
        boolean flip = false;
        while (lamps.consumeClick()) flip = !flip;
        if (mc.player == null || !(mc.player.getVehicle() instanceof MakoEntity chassis)) return;
        // L is also the vanilla advancements shortcut. Keep it untouched outside this seat.
        if (lamps.getKey().equals(mc.options.keyAdvancements.getKey())) {
            while (mc.options.keyAdvancements.consumeClick()) {}
        }
        if (flip && mc.screen == null) {
            new DriveInput(chassis.getId(), chassis.searchlights() ? MakoDrive.LIGHTS_OFF : MakoDrive.LIGHTS_ON).send();
        }
        boolean panel = false;
        while (mc.options.keyInventory.consumeClick()) panel = true;
        if (panel && mc.screen == null) new DriveInput(chassis.getId(), MakoDrive.PANEL).send();
        while (mc.options.keyAttack.consumeClick()) aquaticexpansion.client.MakoHud.press(1);
        while (mc.options.keyUse.consumeClick()) aquaticexpansion.client.MakoHud.press(2);
        while (mc.options.keyPickItem.consumeClick()) {}
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$noMelee(CallbackInfoReturnable<Boolean> cir) {
        var p = ((Minecraft)(Object)this).player;
        if (p != null && p.getVehicle() instanceof MakoEntity) cir.setReturnValue(false);
    }

    @Inject(method = {"startUseItem", "continueAttack"}, at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$noTools(CallbackInfo ci) {
        var p = ((Minecraft)(Object)this).player;
        if (p != null && p.getVehicle() instanceof MakoEntity) ci.cancel();
    }
}
