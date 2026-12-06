package aquaticexpansion.mixin;

import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.effect.ParalysisEffect;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MobEffectInstance.class)
public abstract class ParalysisEffectInstanceMixin {
    @Shadow private int amplifier;

    @Inject(method = "<init>(Lnet/minecraft/world/effect/MobEffect;IIZZZLnet/minecraft/world/effect/MobEffectInstance;Ljava/util/Optional;)V",
            at = @At("RETURN"))
    private void aquaticExpansion$clampParalysis(MobEffect effect, int duration, int level, boolean ambient,
                                                boolean visible, boolean showIcon, MobEffectInstance hidden,
                                                Optional<MobEffectInstance.FactorData> factorData, CallbackInfo ci) {
        if (effect instanceof ParalysisEffect) {
            amplifier = Paralysis.clampAmplifier(amplifier);
        }
    }

    @ModifyVariable(method = "loadSpecifiedEffect", at = @At("STORE"), ordinal = 0)
    private static int aquaticExpansion$readParalysisAmplifier(int value, MobEffect effect, CompoundTag tag) {
        // Read the full number before vanilla's byte conversion can wrap malformed saves.
        return effect instanceof ParalysisEffect ? Paralysis.clampAmplifier(tag.getInt("Amplifier")) : value;
    }
}
