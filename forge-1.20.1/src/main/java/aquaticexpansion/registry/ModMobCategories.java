package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import net.minecraft.world.entity.MobCategory;

public final class ModMobCategories {
    public static final MobCategory WATER_BENTHIC = MobCategory.create(
            "WATER_BENTHIC", AquaticExpansion.MOD_ID + ":water_benthic", 15, true, false, 64);

    private ModMobCategories() {
    }
}
