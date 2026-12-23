package aquaticexpansion.mixin;

import aquaticexpansion.loot.DrownedTridentDrops;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class DrownedTridentDropsMixin {
    @Shadow protected abstract float getEquipmentDropChance(EquipmentSlot slot);

    @Inject(method = "dropCustomDeathLoot", at = @At("HEAD"))
    private void aquaticExpansion$dropDrownedTridentBonus(ServerLevel level, DamageSource source,
                                                        boolean playerCredit, CallbackInfo callback) {
        var mob = (Mob) (Object) this;
        if (mob.getType() == EntityType.DROWNED) {
            DrownedTridentDrops.dropBonus(mob, DrownedTridentDrops.lootingLevel(level, source), playerCredit);
        }
    }

    @Redirect(method = "dropCustomDeathLoot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;getEquipmentDropChance(Lnet/minecraft/world/entity/EquipmentSlot;)F"))
    private float aquaticExpansion$adjustDrownedTridentChance(Mob mob, EquipmentSlot slot,
                                                              ServerLevel level, DamageSource source, boolean playerCredit) {
        float chance = getEquipmentDropChance(slot);
        // Vanilla processes enchantments only for a living attacker. An environmental kill
        // can still carry vanilla player credit from a recent hit.
        if (!(source.getEntity() instanceof LivingEntity) && DrownedTridentDrops.isAdjustableEquipment(mob, slot, chance)) {
            return DrownedTridentDrops.equipmentChance(0);
        }
        return chance;
    }

    @Redirect(method = "dropCustomDeathLoot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processEquipmentDropChance(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;FLnet/minecraft/world/entity/EquipmentSlot;)F"))
    private float aquaticExpansion$replaceDrownedTridentLooting(ServerLevel level, LivingEntity attacker,
                                                                 DamageSource source, float chance, EquipmentSlot slot) {
        if (DrownedTridentDrops.isAdjustableEquipment((Mob) (Object) this, slot, chance)) {
            return DrownedTridentDrops.equipmentChance(DrownedTridentDrops.lootingLevel(level, source));
        }
        return EnchantmentHelper.processEquipmentDropChance(level, attacker, source, chance, slot);
    }
}
