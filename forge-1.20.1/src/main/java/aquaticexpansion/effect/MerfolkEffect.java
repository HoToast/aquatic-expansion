package aquaticexpansion.effect;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.LivingDrownEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class MerfolkEffect extends MobEffect {
    private static final int LAND_AIR_COST = 1;

    public MerfolkEffect() {
        super(MobEffectCategory.NEUTRAL, 0x329FB2);
    }

    public static boolean isActive(Player player) {
        return player.hasEffect(ModEffects.MERFOLK.get());
    }

    static boolean hasSubmergedEyes(Player player) {
        return player.isEyeInFluidType(ForgeMod.WATER_TYPE.get());
    }

    static boolean isInBubbleColumn(Player player) {
        var eyes = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        return player.level().getBlockState(eyes).is(Blocks.BUBBLE_COLUMN);
    }

    private static boolean cannotBreatheAir(Player player) {
        return !player.getAbilities().invulnerable && player.getEyeInFluidType().isAir()
                && !player.hasEffect(MobEffects.WATER_BREATHING) && isActive(player);
    }

    @SubscribeEvent
    public static void onBreathe(LivingBreatheEvent event) {
        if (!(event.getEntity() instanceof Player player) || !isActive(player)) {
            return;
        }
        if (hasSubmergedEyes(player)) {
            event.setCanBreathe(true);
            event.setCanRefillAir(true);
            // Recover immediately from a negative air counter when returning to water.
            event.setRefillAirAmount(Math.max(event.getRefillAirAmount(), 1 - player.getAirSupply()));
        } else if (cannotBreatheAir(player)) {
            event.setCanBreathe(false);
            event.setCanRefillAir(false);
            event.setConsumeAirAmount(LAND_AIR_COST);
        }
    }

    @SubscribeEvent
    public static void onDrown(LivingDrownEvent event) {
        if (event.getEntity() instanceof Player player && cannotBreatheAir(player)) {
            event.setBubbleCount(0);
        }
    }
}
