package aquaticexpansion.registry;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.worldgen.OysterClusterFeature;
import aquaticexpansion.worldgen.SeaPlatinumOreFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModFeatures {
    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, AquaticExpansion.MOD_ID);

    public static final DeferredHolder<Feature<?>, SeaPlatinumOreFeature> SEA_PLATINUM_ORE =
            FEATURES.register("sea_platinum_ore", SeaPlatinumOreFeature::new);
    public static final DeferredHolder<Feature<?>, OysterClusterFeature> OYSTER_CLUSTER =
            FEATURES.register("oyster_cluster", OysterClusterFeature::new);

    private ModFeatures() {
    }

    public static void register(IEventBus modEventBus) {
        FEATURES.register(modEventBus);
    }
}

