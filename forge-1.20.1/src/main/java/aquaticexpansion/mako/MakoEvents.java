package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class MakoEvents {
    private MakoEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void breathe(LivingBreatheEvent event) {
        if (event.getEntity().getVehicle() instanceof MakoEntity chassis && chassis.supplyAir()) {
            event.setCanBreathe(true);
            event.setCanRefillAir(false);
            event.setRefillAirAmount(0);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attack(AttackEntityEvent event) {
        if (event.getEntity().getVehicle() instanceof MakoEntity) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void use(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity().getVehicle() instanceof MakoEntity) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent event) {
        if (ArmHands.active(event.getEntity())) return;
        if (event.isCancelable() && event.getEntity().getVehicle() instanceof MakoEntity) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void armKnockback(net.minecraftforge.event.entity.living.LivingKnockBackEvent event) {
        if (ArmCombat.handlesImpulse(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void denied(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled()) ArmHands.markDenied(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void denied(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled()) ArmHands.markDenied(event.getEntity());
    }

    private static void leave(Player player) {
        if (player.getVehicle() instanceof MakoEntity) player.stopRiding();
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { leave(event.getEntity()); }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        event.getServer().getPlayerList().getPlayers().forEach(MakoEvents::leave);
    }
}
