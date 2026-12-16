package aquaticexpansion.mixin;

import aquaticexpansion.item.FlintlockItem;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class FlintlockReloadDamageMixin implements FlintlockItem.ReloadState {
    @Unique
    private static final EntityDataAccessor<Long> aquaticExpansion$reloadTick =
            SynchedEntityData.defineId(Player.class, EntityDataSerializers.LONG);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void aquaticExpansion$defineReloadTick(CallbackInfo callback) {
        ((Player) (Object) this).getEntityData().define(aquaticExpansion$reloadTick, -1L);
    }

    @Override
    public long aquaticExpansion$reloadStart() {
        return ((Player) (Object) this).getEntityData().get(aquaticExpansion$reloadTick);
    }

    @Override
    public void aquaticExpansion$reloadStart(long tick) {
        ((Player) (Object) this).getEntityData().set(aquaticExpansion$reloadTick, tick);
    }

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
