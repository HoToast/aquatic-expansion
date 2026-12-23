package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.atlantis.SunkenPolisMigration;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Structure searches read only the start index of unloaded chunks, bypassing ChunkSerializer.
@Mixin(StructureCheck.class)
public abstract class SunkenPolisCheckMixin {
    @Inject(method = "loadStructures", at = @At("HEAD"))
    private void aquaticExpansion$checkSunkenPolis(CompoundTag chunk, CallbackInfoReturnable<?> callback) {
        SunkenPolisMigration.upgrade(chunk);
    }
}
