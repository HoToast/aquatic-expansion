package aquaticexpansion.mixin;

import aquaticexpansion.item.FlintlockItem;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Player.class)
public abstract class FlintlockReloadDamageMixin {
    @Unique
    private float aquaticExpansion$postArmorDamage;

    @ModifyArg(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"),
            index = 1)
    private float aquaticExpansion$capturePostArmorDamage(float damage) {
        aquaticExpansion$postArmorDamage = damage;
        return damage;
    }

    @Redirect(method = "actuallyHurt", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/common/ForgeHooks;onLivingDamage(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float aquaticExpansion$interruptReloadOnEffectiveHit(LivingEntity player, DamageSource source, float damage) {
        // Save this hit's value before Forge listeners can cause another hit on this player.
        float postArmorDamage = aquaticExpansion$postArmorDamage;
        aquaticExpansion$postArmorDamage = 0.0F;
        float effectiveDamage = ForgeHooks.onLivingDamage(player, source, damage);
        if (effectiveDamage > 0.0F) {
            FlintlockItem.interruptReloadOnDamage(player, postArmorDamage);
        }
        return effectiveDamage;
    }
}
