package aquaticexpansion.network;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.CallOfTheDeepSound;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class CallOfTheDeepNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "call_of_the_deep"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private CallOfTheDeepNetwork() {}

    public static void register(FMLCommonSetupEvent event) {
        CHANNEL.messageBuilder(CallSound.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((packet, buffer) -> {})
                .decoder(buffer -> new CallSound())
                .consumerMainThread((packet, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> CallOfTheDeepSound::play))
                .add();
    }

    public static void play(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CallSound());
    }

    private record CallSound() {}
}
