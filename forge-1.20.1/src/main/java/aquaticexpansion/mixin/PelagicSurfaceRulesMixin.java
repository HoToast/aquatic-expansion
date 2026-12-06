package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.PelagicAquifer;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.level.levelgen.SurfaceRules$Context")
public abstract class PelagicSurfaceRulesMixin {
    @Shadow @Final private NoiseChunk noiseChunk;
    @Shadow private int minSurfaceLevel;
    @Shadow int blockX;
    @Shadow int blockZ;

    // Only the surface builder needs the lowered estimate. The underground aquifer keeps the original pressure field.
    @Redirect(method = "getMinSurfaceLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseChunk;preliminarySurfaceLevel(II)I"), require = 4)
    private int aquaticExpansion$lowerSurfaceEstimate(NoiseChunk chunk, int x, int z) {
        int estimate = chunk.preliminarySurfaceLevel(x, z);
        return chunk.aquifer() instanceof PelagicAquifer ocean ? ocean.surfaceRuleEstimate(x, z, estimate) : estimate;
    }

    // Vanilla caches this value per (x,z). Apply the material transition once per column,
    // after interpolation, so neighboring vanilla seabeds keep their own surface threshold.
    @Inject(method = "getMinSurfaceLevel", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/levelgen/SurfaceRules$Context;minSurfaceLevel:I",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void aquaticExpansion$exposeBasinRock(CallbackInfoReturnable<Integer> callback) {
        if (noiseChunk.aquifer() instanceof PelagicAquifer ocean) {
            minSurfaceLevel = ocean.sedimentStartY(blockX, blockZ, minSurfaceLevel);
        }
    }
}
