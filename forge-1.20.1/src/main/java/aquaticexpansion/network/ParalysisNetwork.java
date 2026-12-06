package aquaticexpansion.network;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.ParalysisClient;
import aquaticexpansion.effect.Paralysis;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class ParalysisNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "paralysis"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private ParalysisNetwork() {
    }

    public static void register(FMLCommonSetupEvent event) {
        CHANNEL.messageBuilder(Bout.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Bout::write).decoder(Bout::read)
                .consumerMainThread((packet, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ParalysisClient.onBout(packet)))
                .add();
    }

    public static void broadcast(LivingEntity entity, int remaining) {
        if (entity instanceof ServerPlayer player && player.connection == null) {
            return;
        }
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet(entity, remaining));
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
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), packet(target, remaining));
        }
    }

    private static Bout packet(LivingEntity entity, int remaining) {
        return new Bout(entity.getId(), remaining > 0 ? entity.level().getGameTime() + remaining : 0);
    }

    public record Bout(int entityId, long endTick) {
        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(entityId).writeVarLong(endTick);
        }

        private static Bout read(FriendlyByteBuf buffer) {
            return new Bout(buffer.readVarInt(), buffer.readVarLong());
        }
    }
}
