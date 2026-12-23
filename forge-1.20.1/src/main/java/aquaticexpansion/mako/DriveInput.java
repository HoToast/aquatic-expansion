package aquaticexpansion.mako;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public record DriveInput(int vehicle, int keys) {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "mako_drive");
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(ID, () -> "2", "2"::equals, "2"::equals);

    static void register(IEventBus bus) {
        bus.addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
                CHANNEL.messageBuilder(DriveInput.class, 0, NetworkDirection.PLAY_TO_SERVER)
                        .encoder((msg, buf) -> buf.writeVarInt(msg.vehicle).writeByte(msg.keys))
                        .decoder(buf -> new DriveInput(buf.readVarInt(), buf.readUnsignedByte()))
                        .consumerMainThread((msg, ctx) -> msg.receive(ctx.get().getSender())).add();
                CHANNEL.messageBuilder(HarpoonImpact.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                        .encoder(HarpoonImpact::write).decoder(HarpoonImpact::read)
                        .consumerMainThread((msg, ctx) -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                                net.minecraftforge.api.distmarker.Dist.CLIENT,
                                () -> () -> aquaticexpansion.client.model.MakoMarks.add(msg))).add();
        }));
    }

    static void impact(SteelHarpoon shot, HarpoonImpact msg) {
        var p = msg.point();
        CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                p.x, p.y, p.z, 64, shot.level().dimension())), msg);
    }

    public void send() { CHANNEL.sendToServer(this); }

    void receive(Player sender) {
        if (sender != null && sender.getVehicle() instanceof MakoEntity chassis && chassis.getId() == vehicle) {
            chassis.command(sender, keys);
        }
    }
}
