package aquaticexpansion.mixin;

import aquaticexpansion.item.CutlassItem;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

@Mixin(Player.class)
public abstract class CutlassSweepMixin {
    @Unique
    private static final String SWEEP_RATIO =
            "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getSweepingDamageRatio(Lnet/minecraft/world/entity/LivingEntity;)F";

    @Unique
    private float aquaticExpansion$pendingDirectDamage = Float.NaN;

    @Inject(method = "attack", at = @At(value = "INVOKE", target = SWEEP_RATIO, shift = At.Shift.AFTER),
            locals = LocalCapture.CAPTURE_FAILHARD)
    private void aquaticExpansion$prepareCutlassSweep(Entity target, CallbackInfo callback, float directDamage) {
        Player attacker = (Player) (Object) this;
        if (attacker.getMainHandItem().getItem() instanceof CutlassItem) {
            // The attack local is the damage passed to the main target before its defenses.
            aquaticExpansion$pendingDirectDamage = directDamage;
        }
    }

    // Between the ratio call and this store, vanilla only multiplies and adds two floats.
    // Consume the cap before target lookup or damage hooks can start another attack.
    @ModifyVariable(method = "attack", at = @At("STORE"), index = 18, slice = @Slice(
            from = @At(value = "INVOKE", target = SWEEP_RATIO),
            to = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/item/ItemStack;getSweepHitBox(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/AABB;")))
    private float aquaticExpansion$capCutlassSweep(float vanillaDamage) {
        float directDamage = aquaticExpansion$pendingDirectDamage;
        aquaticExpansion$pendingDirectDamage = Float.NaN;
        return Float.isNaN(directDamage) ? vanillaDamage
                : Math.min(vanillaDamage + directDamage * CutlassItem.SWEEP_BONUS, Math.max(0.0F, directDamage));
    }
}
