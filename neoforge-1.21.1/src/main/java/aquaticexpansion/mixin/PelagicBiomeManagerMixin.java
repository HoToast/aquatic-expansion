package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.PelagicBiomes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeManager.class)
public abstract class PelagicBiomeManagerMixin {
    @Shadow public abstract Holder<Biome> getNoiseBiomeAtPosition(BlockPos position);

    @Inject(method = "getBiome", at = @At("RETURN"), cancellable = true)
    private void aquaticExpansion$resolveLayerBoundary(BlockPos position, CallbackInfoReturnable<Holder<Biome>> callback) {
        var zoomed = callback.getReturnValue();
        boolean zoomedLayer = PelagicBiomes.isLayer(zoomed);
        // A neighboring vanilla quart at this depth can also be a cave below the deep-ocean rim.
        if (zoomedLayer || PelagicBiomes.isVanillaLayerCandidate(zoomed)) {
            var exact = getNoiseBiomeAtPosition(position);
            if (zoomed != exact && (zoomedLayer || PelagicBiomes.isLayer(exact))) {
                callback.setReturnValue(exact);
            }
        }
    }
}
