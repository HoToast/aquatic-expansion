package aquaticexpansion.client;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.industry.MachineEntity;
import aquaticexpansion.industry.MachineMenu;
import aquaticexpansion.registry.ModSoundEvents;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = AquaticExpansion.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MachineClient {
    private static final Map<MachineEntity, Loop> LOOPS = new WeakHashMap<>();

    private MachineClient() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(MachineMenu.REFINERY.get(), MachineScreen::new);
            MenuScreens.register(MachineMenu.COMPRESSOR.get(), MachineScreen::new);
            MachineMenu.clientSound = MachineClient::play;
        });
    }

    private static void play(MachineEntity machine) {
        var client = Minecraft.getInstance();
        if (client.player == null || !machine.getBlockPos().closerToCenterThan(client.player.position(), 20)) return;
        var sounds = client.getSoundManager();
        Loop current = LOOPS.get(machine);
        if (current != null && !current.isStopped()
                && (sounds.isActive(current) || machine.getLevel().getGameTime() < current.retryAt)) return;
        Loop loop = new Loop(machine);
        LOOPS.put(machine, loop);
        sounds.play(loop);
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final WeakReference<MachineEntity> owner;
        private final long retryAt;

        Loop(MachineEntity machine) {
            super((machine.refinery ? ModSoundEvents.REFINERY : ModSoundEvents.COMPRESSOR).get(),
                    SoundSource.BLOCKS, RandomSource.create());
            owner = new WeakReference<>(machine);
            retryAt = machine.getLevel().getGameTime() + 40;
            var pos = machine.getBlockPos();
            x = pos.getX() + 0.5;
            y = pos.getY() + 0.5;
            z = pos.getZ() + 0.5;
            looping = true;
            volume = 0.56F;
        }

        @Override
        public void tick() {
            var machine = owner.get();
            var client = Minecraft.getInstance();
            if (machine == null || machine.isRemoved() || client.level == null || client.player == null
                    || machine.getLevel() != client.level || !client.level.hasChunkAt(machine.getBlockPos())
                    || !machine.getBlockPos().closerToCenterThan(client.player.position(), 20)
                    || !machine.getBlockState().getValue(BlockStateProperties.LIT)) {
                stop();
            }
        }
    }
}
