package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.PelagicBiomes;
import aquaticexpansion.worldgen.PelagicTerrain;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class PelagicNoiseGeneratorMixin {
    @Inject(method = "createNoiseChunk", at = @At("RETURN"))
    private void aquaticExpansion$bindChunk(CallbackInfoReturnable<NoiseChunk> callback) {
        aquaticExpansion$configure(callback.getReturnValue());
    }

    // Vanilla makes a separate, one-cell NoiseChunk for getBaseHeight and getBaseColumn.
    @ModifyVariable(method = "iterateNoiseColumn", at = @At("STORE"), ordinal = 0)
    private NoiseChunk aquaticExpansion$bindColumn(NoiseChunk chunk) {
        return aquaticExpansion$configure(chunk);
    }

    @Unique
    private NoiseChunk aquaticExpansion$configure(NoiseChunk chunk) {
        var generator = (NoiseBasedChunkGenerator) (Object) this;
        if (generator.getBiomeSource() instanceof PelagicBiomes.Source source && source.aquaticExpansion$region() != null) {
            ((PelagicTerrain.NoiseAccess) chunk).aquaticExpansion$useTerrain(source.aquaticExpansion$region().terrain(),
                    generator.generatorSettings().value());
        }
        return chunk;
    }
}
