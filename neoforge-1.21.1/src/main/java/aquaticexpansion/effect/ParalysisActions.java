package aquaticexpansion.effect;

import net.neoforged.bus.api.ICancellableEvent;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mixin.ParalysisProjectileAccess;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class ParalysisActions {
    private ParalysisActions() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attack(AttackEntityEvent event) {
        if (Paralysis.isActive(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void directMelee(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (source.getDirectEntity() instanceof LivingEntity attacker && source.getEntity() == attacker
                && (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
                        || source.is(DamageTypes.PLAYER_ATTACK)) && Paralysis.isActive(attacker)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void launch(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && !event.loadedFromDisk()
                && event.getEntity() instanceof Projectile projectile
                && !((ParalysisProjectileAccess) projectile).aquaticExpansion$hasBeenShot()
                && projectile.getOwner() instanceof LivingEntity shooter && Paralysis.isActive(shooter)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        interact((PlayerInteractEvent) event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.RightClickItem event) {
        interact((PlayerInteractEvent) event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        interact((PlayerInteractEvent) event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.EntityInteractSpecific event) {
        interact((PlayerInteractEvent) event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interact(PlayerInteractEvent.LeftClickBlock event) {
        interact((PlayerInteractEvent) event);
    }

    private static void interact(PlayerInteractEvent event) {
        if (event instanceof ICancellableEvent cancel && Paralysis.isActive(event.getEntity())) {
            cancel.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void startUsing(LivingEntityUseItemEvent.Start event) {
        if (Paralysis.isActive(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void stopUsing(LivingEntityUseItemEvent.Stop event) {
        if (Paralysis.isActive(event.getEntity())) {
            event.setCanceled(true);
        }
    }
}
