package aquaticexpansion.mixin;

import aquaticexpansion.effect.Paralysis;
import aquaticexpansion.effect.ParalysisEffect;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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

    @Inject(method = "<init>(Lnet/minecraft/core/Holder;IIZZZLnet/minecraft/world/effect/MobEffectInstance;)V",
            at = @At("RETURN"))
    private void aquaticExpansion$clampParalysis(Holder<MobEffect> effect, int duration, int level, boolean ambient,
                                                boolean visible, boolean showIcon, MobEffectInstance hidden, CallbackInfo ci) {
        if (effect.value() instanceof ParalysisEffect) {
            amplifier = Paralysis.clampAmplifier(amplifier);
        }
    }

    @ModifyVariable(method = "load", at = @At("HEAD"), argsOnly = true)
    private static CompoundTag aquaticExpansion$clampSavedParalysis(CompoundTag data) {
        if (!data.getString("id").equals("aquatic_expansion:paralysis")) {
            return data;
        }
        CompoundTag normalized = data.copy();
        CompoundTag current = normalized;
        while (true) {
            if (current.contains("amplifier", Tag.TAG_ANY_NUMERIC)) {
                current.putInt("amplifier", Paralysis.clampAmplifier(current.getInt("amplifier")));
            }
            if (!current.contains("hidden_effect", Tag.TAG_COMPOUND)) {
                return normalized;
            }
            current = current.getCompound("hidden_effect");
        }
    }
}
