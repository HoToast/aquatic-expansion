package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class MakoEvents {
    private MakoEvents() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void breathe(LivingBreatheEvent event) {
        if (event.getEntity().getVehicle() instanceof MakoEntity chassis && chassis.supplyAir()) {
            event.setCanBreathe(true);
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
    public static void interact(PlayerInteractEvent.LeftClickBlock event) {
        if (ArmHands.active(event.getEntity())) return;
        if (event.getEntity().getVehicle() instanceof MakoEntity) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (ArmHands.active(event.getEntity())) return;
        if (event.getEntity().getVehicle() instanceof MakoEntity) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.RightClickItem event) {
        if (ArmHands.active(event.getEntity())) return;
        if (event.getEntity().getVehicle() instanceof MakoEntity) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        if (ArmHands.active(event.getEntity())) return;
        if (event.getEntity().getVehicle() instanceof MakoEntity) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.EntityInteractSpecific event) {
        if (ArmHands.active(event.getEntity())) return;
        if (event.getEntity().getVehicle() instanceof MakoEntity) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void armKnockback(net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent event) {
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
