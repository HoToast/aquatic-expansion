package aquaticexpansion.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public final class SpinesEffect extends MobEffect {
    public SpinesEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xA95349);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public void applyEffectTick(LivingEntity holder, int amplifier) {
        SpinesCombat.track(holder, amplifier);
    }
}
