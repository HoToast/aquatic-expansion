package aquaticexpansion.client;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEntityTypes;
import aquaticexpansion.trident.SpiritTrident;
import aquaticexpansion.trident.TridentAttacks;
import aquaticexpansion.trident.TridentGeometry;
import aquaticexpansion.trident.TridentParameters;
import aquaticexpansion.trident.Wavefront;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, value = Dist.CLIENT)
public final class TridentEffectClient {
    private static final Map<AbstractClientPlayer, Charge> CHARGES = new HashMap<>();
    private static final Map<AbstractClientPlayer, Integer> RELEASED = new HashMap<>();
    private static final List<SpiritTrident> SPAWNED = new ArrayList<>();
    private static final MultiBufferSource.BufferSource CHARGE_BUFFERS = MultiBufferSource.immediate(new BufferBuilder(1024));
    @Nullable private static ClientLevel previousLevel;
    @Nullable private static TridentArt art;
    private static int clientTick;

    private TridentEffectClient() {}

    @Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Resources {
        @SubscribeEvent
        public static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntityTypes.SPIRIT_TRIDENT.get(), SpiritRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.WAVEBREAKER_WAVE.get(), WaveRenderer::new);
        }

        @SubscribeEvent
        public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) resources -> art = TridentArt.load(resources));
        }
    }

    @SubscribeEvent
    public static void entityJoined(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide && event.getEntity() instanceof SpiritTrident spirit) SPAWNED.add(spirit);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        clientTick++;
        var level = Minecraft.getInstance().level;
        if (level != previousLevel) {
            CHARGES.clear();
            RELEASED.clear();
            previousLevel = level;
        }
        if (level == null || art == null) {
            SPAWNED.clear();
            return;
        }
        // Forge invokes EntityJoinLevel before reading the additional spawn data.
        for (var spirit : SPAWNED) {
            if (spirit.spawnAge() < 5 && spirit.level() == level && level.getEntity(spirit.spawnOwnerId()) instanceof AbstractClientPlayer owner
                    && CHARGES.remove(owner) != null) {
                RELEASED.put(owner, owner.tickCount + 5);
            }
        }
        SPAWNED.clear();
        CHARGES.entrySet().removeIf(entry -> {
            var actor = entry.getKey();
            var charge = entry.getValue();
            if (actor.level() != level) return true;
            if (actor.isRemoved() && charge.cancelStart < 0) charge.cancelStart = clientTick;
            return charge.cancelStart >= 0 && clientTick - charge.cancelStart >= art.clips().get("cancel").duration();
        });
        RELEASED.entrySet().removeIf(entry -> entry.getKey().isRemoved() || !entry.getKey().isUsingItem()
                || entry.getKey().tickCount >= entry.getValue());
        for (var player : level.players()) {
            int rank = player.isAlive() && player.isUsingItem() && player.getUseItem().is(Items.TRIDENT)
                    ? TridentAttacks.spiritLevel(player.getUseItem()) : 0;
            var charge = CHARGES.get(player);
            if (rank > 0 && !RELEASED.containsKey(player)) {
                if (charge == null || charge.cancelStart >= 0 || charge.rank != rank) {
                    charge = new Charge(rank, player.getYRot(), player.getXRot());
                    CHARGES.put(player, charge);
                }
                charge.update(player);
            } else if (charge != null && charge.cancelStart < 0) charge.cancelStart = clientTick;
        }
    }

    @SubscribeEvent
    public static void renderCharge(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || art == null || CHARGES.isEmpty()) return;
        var matrices = event.getPoseStack();
        float partial = event.getPartialTick();
        Vec3 camera = event.getCamera().getPosition();
        for (var entry : CHARGES.entrySet()) {
            var player = entry.getKey();
            if (player.isInvisible() || player.distanceToSqr(camera) > 64 * 64) continue;
            var charge = entry.getValue();
            float yaw = Mth.rotLerp(partial, charge.oldYaw, charge.yaw);
            float pitch = Mth.lerp(partial, charge.oldPitch, charge.pitch);
            Vec3 aim = Vec3.directionFromRotation(pitch, yaw);
            Vec3 anchor = TridentGeometry.shoulder(player, partial);
            float time = charge.elapsed + (charge.cancelStart < 0 ? partial : 0);
            float cancelTime = charge.cancelStart < 0 ? 0 : clientTick - charge.cancelStart + partial;
            var summon = art.clips().get("summon");
            var ready = art.clips().get("ready");
            int count = TridentParameters.spiritCount(charge.rank);
            for (int i = 0; i < count; i++) {
                int slot = TridentParameters.spiritSlot(i, count);
                Vec3 socket = TridentGeometry.spiritSocket(player, anchor, aim, yaw, time, slot);
                if (!TridentGeometry.exposed(player.level(), anchor, socket, player)) continue;
                var frame = time < summon.duration() ? summon.at(time) : ready.at(time - summon.duration() + slot * 0.8F);
                frame = new TridentArt.Key(frame.tick(), frame.rotation(), frame.scale(), frame.opacity(), 0);
                Vec3 offset = socket.subtract(camera);
                if (charge.cancelStart >= 0) {
                    var cancel = art.clips().get("cancel");
                    var fade = cancel.at(cancelTime);
                    frame = new TridentArt.Key(frame.tick(), frame.rotation().add(fade.rotation()),
                            frame.scale() * fade.scale(), frame.opacity() * fade.opacity(), frame.bob());
                    TridentFxDraw.spiritParticles(art, "cancel", cancelTime, cancel.duration(), slot, offset, matrices, CHARGE_BUFFERS);
                } else if (time < summon.duration() - 1) {
                    TridentFxDraw.spiritParticles(art, "summon", time, summon.duration() - 1, slot, offset, matrices, CHARGE_BUFFERS);
                }
                TridentFxDraw.spirit(art, frame, yaw, pitch, offset, 1, matrices, CHARGE_BUFFERS);
            }
        }
        CHARGE_BUFFERS.endBatch();
    }

    private static final class Charge {
        private final int rank;
        private int elapsed;
        private int cancelStart = -1;
        private float oldYaw, yaw;
        private float oldPitch, pitch;

        private Charge(int rank, float yaw, float pitch) {
            this.rank = rank;
            oldYaw = this.yaw = yaw;
            oldPitch = this.pitch = pitch;
        }

        private void update(AbstractClientPlayer player) {
            elapsed = player.getTicksUsingItem();
            oldYaw = yaw;
            oldPitch = pitch;
            yaw = Mth.rotLerp(0.55F, yaw, player.getYRot());
            pitch = Mth.lerp(0.55F, pitch, player.getXRot());
        }
    }

    private static final class SpiritRenderer extends EntityRenderer<SpiritTrident> {
        private static final ResourceLocation TEXTURE =
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "textures/entity/spirit_trident.png");

        private SpiritRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public ResourceLocation getTextureLocation(SpiritTrident entity) {
            return TEXTURE;
        }

        @Override
        public void render(SpiritTrident ghost, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            if (art == null) return;
            float pitch = Mth.lerp(partial, ghost.xRotO, ghost.getXRot());
            if (ghost.impacting()) {
                var clip = art.clips().get("impact");
                float time = ghost.impactAge(partial);
                TridentFxDraw.spirit(art, clip.at(time), yaw, pitch, Vec3.ZERO, 1, pose, buffers);
                TridentFxDraw.spiritParticles(art, "impact", time, clip.duration(), ghost.getId(), Vec3.ZERO, pose, buffers);
            } else {
                var flight = art.clips().get("flight").at(ghost.tickCount + partial);
                Vec3 direction = ghost.facing();
                double speed = ghost.getDeltaMovement().length();
                for (int i = art.trailOpacity().length - 1; i >= 0; i--) {
                    double distance = Math.min(art.trailLength(), Math.min(art.trailSpacing() * (i + 1), ghost.tickCount + partial) * speed);
                    Vec3 offset = direction.scale(-distance);
                    if (distance > 0.02 && TridentGeometry.exposed(ghost.level(), ghost.position(), ghost.position().add(offset), ghost)) {
                        TridentFxDraw.spirit(art, flight, yaw, pitch, offset, art.trailOpacity()[i], pose, buffers);
                    }
                }
                TridentFxDraw.spirit(art, flight, yaw, pitch, Vec3.ZERO, 1, pose, buffers);
            }
        }
    }

    private static final class WaveRenderer extends EntityRenderer<Wavefront> {
        private static final ResourceLocation TEXTURE =
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "textures/effect/wavebreaker/air.png");

        private WaveRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public ResourceLocation getTextureLocation(Wavefront wave) {
            return art == null ? TEXTURE : art.profile(wave).texture();
        }

        @Override
        public void render(Wavefront wave, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            if (art != null) TridentFxDraw.wave(art, wave, wave.visualAge(partial), pose, buffers);
        }
    }
}
