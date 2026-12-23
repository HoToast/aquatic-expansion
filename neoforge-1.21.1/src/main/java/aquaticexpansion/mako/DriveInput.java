package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record DriveInput(int vehicle, int keys) implements CustomPacketPayload {
    private static final Type<DriveInput> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "mako_drive"));

    @Override public Type<DriveInput> type() { return TYPE; }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").playToServer(TYPE,
                StreamCodec.of((buf, msg) -> buf.writeVarInt(msg.vehicle).writeByte(msg.keys),
                        buf -> new DriveInput(buf.readVarInt(), buf.readUnsignedByte())),
                (msg, ctx) -> msg.receive(ctx.player()))
                .playToClient(HarpoonImpact.TYPE, StreamCodec.ofMember(HarpoonImpact::write, HarpoonImpact::read),
                        (msg, ctx) -> aquaticexpansion.client.model.MakoMarks.add(msg)));
    }

    static void impact(SteelHarpoon shot, HarpoonImpact msg) {
        var p = msg.point();
        PacketDistributor.sendToPlayersNear((net.minecraft.server.level.ServerLevel)shot.level(), null,
                p.x, p.y, p.z, 64, msg);
    }

    public void send() { PacketDistributor.sendToServer(this); }

    void receive(Player sender) {
        if (sender != null && sender.getVehicle() instanceof MakoEntity chassis && chassis.getId() == vehicle) {
            chassis.command(sender, keys);
        }
    }
}
