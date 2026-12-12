package aquaticexpansion.mixin;

import aquaticexpansion.entity.projectile.CoralWater;
import aquaticexpansion.item.CoralSwordItem;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Player.class)
abstract class CoralSwordAttackMixin {
    @Redirect(method = "attack", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/player/Player;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double aquaticExpansion$underwaterCoralDamage(Player player, net.minecraft.core.Holder<Attribute> attribute) {
        double damage = player.getAttributeValue(attribute);
        if (player.getMainHandItem().getItem() instanceof CoralSwordItem sword
                && CoralWater.isSubmerged(player.level(), player.getEyePosition())) {
            // Add one copy of the sword's base panel damage before vanilla cooldown/critical math.
            damage += sword.baseMeleeDamage();
        }
        return damage;
    }
}
