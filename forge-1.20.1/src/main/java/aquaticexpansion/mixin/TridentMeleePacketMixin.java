package aquaticexpansion.mixin;

import aquaticexpansion.trident.TridentMelee;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.server.network.ServerGamePacketListenerImpl$1")
abstract class TridentMeleePacketMixin {
    @Redirect(method = "onAttack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;attack(Lnet/minecraft/world/entity/Entity;)V"))
    private void aquaticExpansion$checkTridentMelee(ServerPlayer player, Entity target) {
        if (!player.getMainHandItem().is(Items.TRIDENT) || TridentMelee.canAttack(player, target)) {
            player.attack(target);
        }
    }
}
