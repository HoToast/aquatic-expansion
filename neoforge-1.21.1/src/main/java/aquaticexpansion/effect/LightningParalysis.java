package aquaticexpansion.effect;

import net.neoforged.neoforge.event.tick.LevelTickEvent;

import net.neoforged.fml.common.EventBusSubscriber;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModEffects;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class LightningParalysis {
    private static final int DURATION_TICKS = 200;
    private static final int AMPLIFIER = 1;
    private static final Map<ServerLevel, List<Strike>> PENDING = new HashMap<>();

    private LightningParalysis() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void struck(EntityStruckByLightningEvent event) {
        if (event.getEntity() instanceof LivingEntity target && target.isAlive()
                && target.level() instanceof ServerLevel level) {
            // Forge fires this before thunderHit. Defer the lock so damage and conversion run with the original state.
            PENDING.computeIfAbsent(level, ignored -> new ArrayList<>()).add(new Strike(target, event));
        }
    }

    @SubscribeEvent
    public static void finishStrikes(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        List<Strike> strikes = PENDING.remove(level);
        if (strikes != null) {
            for (Strike strike : strikes) {
                LivingEntity target = strike.target();
                if (!strike.event().isCanceled() && target.isAlive() && target.level() == level) {
                    target.addEffect(new MobEffectInstance(ModEffects.PARALYSIS, DURATION_TICKS, AMPLIFIER),
                            strike.event().getLightning());
                }
            }
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PENDING.remove(level);
        }
    }

    private record Strike(LivingEntity target, EntityStruckByLightningEvent event) {}
}
