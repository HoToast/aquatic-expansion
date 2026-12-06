package aquaticexpansion.mixin;

import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkStep.Builder.class)
abstract class OysterCoastGenerationMixin {
    @Shadow @Final private ChunkStatus status;
    @Shadow public abstract ChunkStep.Builder addRequirement(ChunkStatus status, int radius);

    @Inject(method = "blockStateWriteRadius", at = @At("HEAD"))
    private void aquaticExpansion$prepareCoast(int radius, CallbackInfoReturnable<ChunkStep.Builder> callback) {
        if (status == ChunkStatus.FEATURES) {
            // Oyster placement reads the coastal surface up to 64 blocks away. Biome lookup
            // can sample one more chunk across the edge of that surface.
            addRequirement(ChunkStatus.CARVERS, 4);
            addRequirement(ChunkStatus.BIOMES, 5);
        }
    }
}
