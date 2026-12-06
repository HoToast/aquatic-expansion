package aquaticexpansion.mixin;

import aquaticexpansion.item.CutlassItem;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(Player.class)
public abstract class CutlassSweepMixin {
    @ModifyArg(method = "attack", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            slice = @Slice(from = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/item/ItemStack;getSweepHitBox(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/AABB;")))
    private float aquaticExpansion$capCutlassSweep(float vanillaDamage, @Local(index = 11) float directDamage) {
        Player attacker = (Player) (Object) this;
        if (attacker.getMainHandItem().getItem() instanceof CutlassItem) {
            return Math.min(vanillaDamage + directDamage * CutlassItem.SWEEP_BONUS, Math.max(0.0F, directDamage));
        }
        return vanillaDamage;
    }
}
