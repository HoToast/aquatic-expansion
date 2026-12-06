package aquaticexpansion.client;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.network.ParalysisNetwork;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class ParalysisClient {
    private static final double LOCKED_FOV = 0.85D;
    private static final int FOV_TRANSITION_TICKS = 4;
    @Nullable private static LocalPlayer fovPlayer;
    @Nullable private static ClientLevel fovLevel;
    private static boolean fovLocked;
    private static int fovTransitionTick = FOV_TRANSITION_TICKS;
    private static double fovTransitionStart;
    private static double previousFovProgress;
    private static double fovProgress;

    private ParalysisClient() {
    }

    public static void onBout(ParalysisNetwork.Bout bout) {
        var client = Minecraft.getInstance();
        if (client.level == null || !(client.level.getEntity(bout.entityId()) instanceof LivingEntity entity)) {
            return;
        }
        var access = (Paralysis.Access) entity;
        boolean wasActive = Paralysis.isActive(entity);
        access.aquaticExpansion$setParalysisClientEnd(bout.endTick());
        if (!wasActive && Paralysis.isActive(entity)) {
            Paralysis.interrupt(entity);
            FlintlockClient.interruptAttackPose(entity);
            if (entity == client.player && client.gameMode != null) {
                client.gameMode.stopDestroyBlock();
            }
        }
    }

    @SubscribeEvent
    public static void tickFov(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        var client = Minecraft.getInstance();
        var player = currentFovPlayer(client);
        if (player != null && !client.isPaused()) {
            previousFovProgress = fovProgress;
            boolean locked = Paralysis.isActive(player);
            if (locked != fovLocked) {
                fovLocked = locked;
                fovTransitionStart = fovProgress;
                fovTransitionTick = 0;
            }
            if (fovTransitionTick < FOV_TRANSITION_TICKS) {
                double fraction = ++fovTransitionTick / (double) FOV_TRANSITION_TICKS;
                fovProgress = Mth.lerp(fraction, fovTransitionStart, fovLocked ? 1.0D : 0.0D);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void computeFov(ViewportEvent.ComputeFov event) {
        var client = Minecraft.getInstance();
        var player = currentFovPlayer(client);
        if (player == null || !event.usedConfiguredFov() || event.getCamera().getEntity() != player
                || (client.options.getCameraType().isFirstPerson() && player.isScoping())) {
            return;
        }

        // Compose with the already-smoothed world FOV so vanilla does not ease our transition twice.
        double partialTick = Mth.clamp(event.getPartialTick(), 0.0D, 1.0D);
        double progress = Mth.lerp(partialTick, previousFovProgress, fovProgress);
        double strength = client.options.fovEffectScale().get();
        event.setFOV(event.getFOV() * Mth.lerp(progress * strength, 1.0D, LOCKED_FOV));
    }

    @Nullable
    private static LocalPlayer currentFovPlayer(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || !player.isAlive() || client.level == null || player.level() != client.level) {
            player = null;
        }
        if (player != fovPlayer || client.level != fovLevel) {
            fovPlayer = player;
            fovLevel = client.level;
            fovLocked = false;
            fovTransitionTick = FOV_TRANSITION_TICKS;
            previousFovProgress = 0.0D;
            fovProgress = 0.0D;
        }
        return player;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void movement(MovementInputUpdateEvent event) {
        if (Paralysis.isActive(event.getEntity())) {
            var input = event.getInput();
            input.leftImpulse = 0.0F;
            input.forwardImpulse = 0.0F;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.jumping = false;
            input.shiftKeyDown = false;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        var player = Minecraft.getInstance().player;
        if (player != null && Paralysis.isActive(player)) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void middleClick(InputEvent.MouseButton.Pre event) {
        var client = Minecraft.getInstance();
        if (event.getAction() == GLFW.GLFW_PRESS && event.getButton() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE
                && client.screen == null && client.player != null && Paralysis.isActive(client.player)) {
            event.setCanceled(true);
        }
    }
}
