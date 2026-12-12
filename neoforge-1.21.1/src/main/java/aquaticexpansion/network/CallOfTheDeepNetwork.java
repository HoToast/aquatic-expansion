package aquaticexpansion.network;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.client.CallOfTheDeepSound;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class CallOfTheDeepNetwork {
    private CallOfTheDeepNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(CallSound.TYPE, StreamCodec.unit(new CallSound()),
                (packet, context) -> CallOfTheDeepSound.play());
    }

    public static void play(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new CallSound());
    }

    private record CallSound() implements CustomPacketPayload {
        private static final Type<CallSound> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "call_of_the_deep"));
        public Type<CallSound> type() { return TYPE; }
    }
}
