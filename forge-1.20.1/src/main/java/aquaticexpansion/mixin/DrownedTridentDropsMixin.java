package aquaticexpansion.mixin;

import aquaticexpansion.loot.DrownedTridentDrops;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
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
    private void aquaticExpansion$dropDrownedTridentBonus(DamageSource source, int looting,
                                                        boolean playerCredit, CallbackInfo callback) {
        var mob = (Mob) (Object) this;
        DrownedTridentDrops.dropBonus(mob, looting, playerCredit);
    }

    @Redirect(method = "dropCustomDeathLoot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;getEquipmentDropChance(Lnet/minecraft/world/entity/EquipmentSlot;)F"))
    private float aquaticExpansion$adjustDrownedTridentChance(Mob mob, EquipmentSlot slot,
                                                              DamageSource source, int looting, boolean playerCredit) {
        float chance = getEquipmentDropChance(slot);
        if (DrownedTridentDrops.isAdjustableEquipment(mob, slot, chance)) {
            // Vanilla already subtracts one percentage point per Looting level from its roll.
            return DrownedTridentDrops.equipmentChance(looting) - looting * 0.01F;
        }
        return chance;
    }
}
