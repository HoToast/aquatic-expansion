package aquaticexpansion.registry;

import net.minecraft.core.registries.Registries;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.effect.MerfolkEffect;
import aquaticexpansion.effect.ParalysisEffect;
import aquaticexpansion.effect.SpinesEffect;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModEffects {
    private static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, AquaticExpansion.MOD_ID);
    public static final DeferredHolder<MobEffect, MobEffect> SPINES = EFFECTS.register("spines", SpinesEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> PARALYSIS = EFFECTS.register("paralysis", ParalysisEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> MERFOLK = EFFECTS.register("merfolk", MerfolkEffect::new);

    private ModEffects() {
    }

    public static void register(IEventBus modEventBus) {
        EFFECTS.register(modEventBus);
    }
}
