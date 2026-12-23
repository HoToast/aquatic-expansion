package aquaticexpansion.network;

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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class FlintlockNetwork {
    private static final String VERSION = "3";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "flintlock"),
            () -> VERSION, VERSION::equals, VERSION::equals);
    private static final Map<ServerPlayer, Integer> LAST_FIRE_REQUEST = new WeakHashMap<>();

    private FlintlockNetwork() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(FlintlockNetwork::setup);
    }

    private static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CHANNEL.messageBuilder(Shot.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(Shot::write).decoder(Shot::read)
                    .consumerMainThread((packet, ctx) ->
                            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> FlintlockClient.onShot(packet)))
                    .add();
            CHANNEL.messageBuilder(Regeneration.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(Regeneration::write).decoder(Regeneration::read)
                    .consumerMainThread((packet, ctx) ->
                            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> FlintlockClient.onRegeneration(packet)))
                    .add();
            CHANNEL.messageBuilder(FireRequest.class, 2, NetworkDirection.PLAY_TO_SERVER)
                    .encoder((packet, buffer) -> {}).decoder(buffer -> new FireRequest())
                    .consumerMainThread((packet, context) -> {
                        ServerPlayer sender = context.get().getSender();
                        if (sender != null && !Objects.equals(LAST_FIRE_REQUEST.put(sender, sender.tickCount), sender.tickCount)) {
                            if (!(sender.getVehicle() instanceof aquaticexpansion.mako.MakoEntity)) FlintlockItem.fireSelected(sender);
                        }
                    }).add();
            CHANNEL.messageBuilder(ReloadRequest.class, 3, NetworkDirection.PLAY_TO_SERVER)
                    .encoder((packet, buffer) -> {}).decoder(buffer -> new ReloadRequest())
                    .consumerMainThread((packet, context) -> {
                        ServerPlayer sender = context.get().getSender();
                        if (sender != null) {
                            if (!(sender.getVehicle() instanceof aquaticexpansion.mako.MakoEntity)) FlintlockItem.toggleReload(sender);
                        }
                    }).add();
        });
    }

    public static void requestFire() {
        CHANNEL.sendToServer(new FireRequest());
    }

    public static void requestReload() {
        CHANNEL.sendToServer(new ReloadRequest());
    }

    public static void broadcastShot(LivingEntity shooter, InteractionHand hand, FlintlockType type,
                                     Vec3 muzzle, Vec3 direction) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> shooter),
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
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new Regeneration(target.getId(), remaining));
        }
    }

    public record Shot(int actor, InteractionHand hand, FlintlockType type, Vec3 muzzle, Vec3 direction, boolean aimed) {
        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(actor).writeEnum(hand).writeEnum(type)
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

    public record Regeneration(int actor, int remaining) {
        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(actor).writeVarInt(remaining);
        }

        private static Regeneration read(FriendlyByteBuf buffer) {
            return new Regeneration(buffer.readVarInt(), buffer.readVarInt());
        }
    }

    private record FireRequest() {
    }

    private record ReloadRequest() {
    }
}
