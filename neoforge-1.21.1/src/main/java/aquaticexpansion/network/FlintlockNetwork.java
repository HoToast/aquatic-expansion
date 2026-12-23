package aquaticexpansion.network;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.FlintlockClient;
import aquaticexpansion.entity.projectile.FlintlockCombat;
import aquaticexpansion.item.FlintlockItem;
import aquaticexpansion.item.FlintlockType;
import aquaticexpansion.registry.ModItems;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class FlintlockNetwork {
    private static final String VERSION = "3";
    private static final Map<ServerPlayer, Integer> LAST_FIRE_REQUEST = new WeakHashMap<>();

    private FlintlockNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(VERSION);
        registrar.playToClient(Shot.TYPE, StreamCodec.ofMember(Shot::write, Shot::read),
                (packet, context) -> FlintlockClient.onShot(packet));
        registrar.playToClient(Regeneration.TYPE, StreamCodec.ofMember(Regeneration::write, Regeneration::read),
                (packet, context) -> FlintlockClient.onRegeneration(packet));
        registrar.playToServer(ReloadRequest.TYPE, StreamCodec.unit(new ReloadRequest()), (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender) {
                if (!(sender.getVehicle() instanceof aquaticexpansion.mako.MakoEntity)) FlintlockItem.toggleReload(sender);
            }
        });
        registrar.playToServer(FireRequest.TYPE, StreamCodec.unit(new FireRequest()), (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender
                    && !Objects.equals(LAST_FIRE_REQUEST.put(sender, sender.tickCount), sender.tickCount)) {
                if (!(sender.getVehicle() instanceof aquaticexpansion.mako.MakoEntity)) FlintlockItem.fireSelected(sender);
            }
        });
    }

    public static void requestReload() {
        PacketDistributor.sendToServer(new ReloadRequest());
    }

    public static void requestFire() {
        PacketDistributor.sendToServer(new FireRequest());
    }

    public static void broadcastShot(LivingEntity shooter, InteractionHand hand, FlintlockType type,
                                     Vec3 muzzle, Vec3 direction) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(shooter,
                new Shot(shooter.getId(), hand, type, muzzle, direction, type.rifle() && FlintlockItem.isAiming(shooter)));
    }

    @SubscribeEvent
    public static void synchronizeRegeneration(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer viewer) || !(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        int remaining = target instanceof ServerPlayer player
                ? Math.round(player.getCooldowns().getCooldownPercent(ModItems.BARNACLE_FLINTLOCK.get(), 0.0F)
                        * FlintlockItem.REGENERATION_TICKS)
                : FlintlockCombat.captainRegenerationRemaining(target);
        if (remaining > 0) {
            PacketDistributor.sendToPlayer(viewer, new Regeneration(target.getId(), remaining));
        }
    }

    public record Shot(int actor, InteractionHand hand, FlintlockType weapon, Vec3 muzzle, Vec3 direction, boolean aimed) implements CustomPacketPayload {
        private static final Type<Shot> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "flintlock_shot"));

        @Override
        public Type<Shot> type() {
            return TYPE;
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(actor).writeEnum(hand).writeEnum(weapon)
                    .writeDouble(muzzle.x).writeDouble(muzzle.y).writeDouble(muzzle.z)
                    .writeDouble(direction.x).writeDouble(direction.y).writeDouble(direction.z).writeBoolean(aimed);
        }

        private static Shot read(FriendlyByteBuf buffer) {
            return new Shot(buffer.readVarInt(), buffer.readEnum(InteractionHand.class),
                    buffer.readEnum(FlintlockType.class),
                    new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                    new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readBoolean());
        }
    }

    public record Regeneration(int actor, int remaining) implements CustomPacketPayload {
        private static final Type<Regeneration> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "flintlock_regeneration"));

        @Override
        public Type<Regeneration> type() {
            return TYPE;
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(actor).writeVarInt(remaining);
        }

        private static Regeneration read(FriendlyByteBuf buffer) {
            return new Regeneration(buffer.readVarInt(), buffer.readVarInt());
        }
    }

    private record ReloadRequest() implements CustomPacketPayload {
        private static final Type<ReloadRequest> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "flintlock_reload"));

        @Override
        public Type<ReloadRequest> type() {
            return TYPE;
        }
    }

    private record FireRequest() implements CustomPacketPayload {
        private static final Type<FireRequest> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "flintlock_fire"));

        @Override
        public Type<FireRequest> type() {
            return TYPE;
        }

    }
}
