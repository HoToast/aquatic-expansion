package aquaticexpansion.loot;

import aquaticexpansion.AquaticExpansion;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.living.LivingConversionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class DrownedTridentDrops {
    private static final String CONVERTED = AquaticExpansion.MOD_ID + ":drowned_from_zombie";
    private static final float BONUS_BASE = 0.025F;
    private static final float BONUS_PER_LOOTING = 0.01F;
    private static final float EQUIPMENT_BASE = 0.20F;
    private static final float EQUIPMENT_PER_LOOTING = 0.05F;

    private DrownedTridentDrops() {}

    @SubscribeEvent
    public static void markConversion(LivingConversionEvent.Post event) {
        if (event.getEntity() instanceof Zombie && event.getOutcome().getType() == EntityType.DROWNED
                && !event.getOutcome().level().isClientSide) {
            event.getOutcome().getPersistentData().putBoolean(CONVERTED, true);
        }
    }

    public static void dropBonus(Mob mob, int looting, boolean playerCredit) {
        if (mob.getType() != EntityType.DROWNED || mob.level().isClientSide || !playerCredit
                || mob.getPersistentData().getBoolean(CONVERTED)
                || mob.getMainHandItem().is(Items.TRIDENT) || mob.getOffhandItem().is(Items.TRIDENT)) return;

        var random = mob.getRandom();
        if (random.nextFloat() < BONUS_BASE + BONUS_PER_LOOTING * looting) {
            var trident = new ItemStack(Items.TRIDENT);
            int maxDamage = trident.getMaxDamage();
            trident.setDamageValue(maxDamage - random.nextInt(1 + random.nextInt(Math.max(maxDamage - 3, 1))));
            mob.spawnAtLocation(trident);
        }
    }

    public static boolean isAdjustableEquipment(Mob mob, EquipmentSlot slot, float vanillaChance) {
        return mob.getType() == EntityType.DROWNED && vanillaChance > 0 && vanillaChance <= 1
                && mob.getItemBySlot(slot).is(Items.TRIDENT);
    }

    public static float equipmentChance(int looting) {
        return Math.min(1.0F, EQUIPMENT_BASE + EQUIPMENT_PER_LOOTING * looting);
    }
}
