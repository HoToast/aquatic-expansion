package aquaticexpansion.network;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.ParalysisClient;
import aquaticexpansion.effect.Paralysis;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class ParalysisNetwork {
    private static final String VERSION = "1";

    private ParalysisNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(VERSION).playToClient(Bout.TYPE, StreamCodec.ofMember(Bout::write, Bout::read),
                (packet, context) -> ParalysisClient.onBout(packet));
    }

    public static void broadcast(LivingEntity entity, int remaining) {
        if (entity instanceof ServerPlayer player && player.connection == null) {
            return;
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, packet(entity, remaining));
    }

    @SubscribeEvent
    public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof LivingEntity target) {
            synchronize(player, target);
        }
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            synchronize(player, player);
        }
    }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            synchronize(player, player);
        }
    }

    private static void synchronize(ServerPlayer viewer, LivingEntity target) {
        int remaining = Paralysis.remaining(target);
        if (viewer.connection != null && remaining > 0) {
            PacketDistributor.sendToPlayer(viewer, packet(target, remaining));
        }
    }

    private static Bout packet(LivingEntity entity, int remaining) {
        return new Bout(entity.getId(), remaining > 0 ? entity.level().getGameTime() + remaining : 0);
    }

    public record Bout(int entityId, long endTick) implements CustomPacketPayload {
        private static final Type<Bout> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "paralysis_bout"));

        @Override
        public Type<Bout> type() {
            return TYPE;
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(entityId).writeVarLong(endTick);
        }

        private static Bout read(FriendlyByteBuf buffer) {
            return new Bout(buffer.readVarInt(), buffer.readVarLong());
        }
    }
}
