package aquaticexpansion.client;

import aquaticexpansion.registry.ModSoundEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

public final class CallOfTheDeepSound {
    private CallOfTheDeepSound() {}

    public static void play() {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        client.getSoundManager().play(new SimpleSoundInstance(ModSoundEvents.CALL_OF_THE_DEEP.get().getLocation(),
                SoundSource.AMBIENT, 0.8F, 1.0F, SoundInstance.createUnseededRandom(),
                false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }
}
