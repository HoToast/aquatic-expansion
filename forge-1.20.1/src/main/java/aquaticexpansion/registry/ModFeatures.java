package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.OysterClusterFeature;
import aquaticexpansion.worldgen.SeaPlatinumOreFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModFeatures {
    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(ForgeRegistries.FEATURES, AquaticExpansion.MOD_ID);

    public static final RegistryObject<SeaPlatinumOreFeature> SEA_PLATINUM_ORE =
            FEATURES.register("sea_platinum_ore", SeaPlatinumOreFeature::new);
    public static final RegistryObject<OysterClusterFeature> OYSTER_CLUSTER =
            FEATURES.register("oyster_cluster", OysterClusterFeature::new);

    private ModFeatures() {
    }

    public static void register(IEventBus modEventBus) {
        FEATURES.register(modEventBus);
    }
}
