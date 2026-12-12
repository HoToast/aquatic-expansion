package aquaticexpansion.mixin;

import aquaticexpansion.trident.TridentAttacks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TridentItem.class)
abstract class TridentItemMixin {
    @Redirect(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;startUsingItem(Lnet/minecraft/world/InteractionHand;)V"))
    private void aquaticExpansion$chargeSound(Player player, InteractionHand hand) {
        boolean alreadyUsing = player.isUsingItem();
        player.startUsingItem(hand);
        if (!alreadyUsing && player.isUsingItem()) TridentAttacks.startedCharging(player);
    }

    @Redirect(method = "releaseUsing", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean aquaticExpansion$afterNativeThrow(Level level, Entity entity) {
        boolean added = level.addFreshEntity(entity);
        if (added && level instanceof ServerLevel server && entity instanceof ThrownTrident trident
                && trident.getOwner() instanceof Player owner) {
            TridentAttacks.onNativeThrow(server, owner, trident);
        }
        return added;
    }

    @Inject(method = "releaseUsing", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;startAutoSpinAttack(IFLnet/minecraft/world/item/ItemStack;)V"))
    private void aquaticExpansion$onNativeRiptide(ItemStack stack, Level level, LivingEntity user, int time, CallbackInfo callback) {
        if (user instanceof Player player) TridentAttacks.onRiptide(player, stack);
    }
}
