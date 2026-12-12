package aquaticexpansion.trident;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public interface VanillaTridentAccess {
    ItemStack aquaticExpansion$stack();
    @Nullable UUID aquaticExpansion$batch();
    void aquaticExpansion$batch(@Nullable UUID batch);
    boolean aquaticExpansion$spentWave();
    void aquaticExpansion$spendWave();
    @Nullable Vec3 aquaticExpansion$launchHeading();
    void aquaticExpansion$launchHeading(Vec3 heading);
}
