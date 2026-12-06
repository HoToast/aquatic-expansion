package aquaticexpansion.effect;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.worldgen.PelagicBiomes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class OceanPressure {
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "ocean_pressure"));
    private static final int MAX_DAMAGE_Y = -5;
    private static final int INTERVAL = 10;
    private static final float DAMAGE = 1.0F;

    private OceanPressure() {}

    public static boolean hasImmunity(Player player) {
        var chest = player.getItemBySlot(EquipmentSlot.CHEST);
        return MerfolkEffect.isActive(player)
                || chest.is(ModItems.PRESSURE_SUIT.get()) && chest.getDamageValue() < chest.getMaxDamage();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || player.tickCount % INTERVAL != 0 || !player.isAlive() || player.getAbilities().invulnerable
                || player.isSpectator() || player.getBlockY() > MAX_DAMAGE_Y
                || !MerfolkEffect.hasSubmergedEyes(player) || MerfolkEffect.isInBubbleColumn(player)
                || !player.serverLevel().getBiome(player.blockPosition()).is(PelagicBiomes.MIDNIGHT_ZONE)
                || hasImmunity(player)) {
            return;
        }

        var type = player.serverLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE);
        player.hurt(new DamageSource(type), DAMAGE);
    }

    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSource().is(DAMAGE_TYPE)
                && hasImmunity(player)) {
            event.setCanceled(true);
        }
    }
}
