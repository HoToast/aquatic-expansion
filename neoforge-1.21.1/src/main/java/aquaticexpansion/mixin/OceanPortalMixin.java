package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.PelagicBiomes;
import java.util.Optional;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.structures.RuinedPortalStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RuinedPortalStructure.class)
abstract class OceanPortalMixin {
    @Inject(method = "findGenerationPoint", at = @At("RETURN"), cancellable = true)
    private void aquaticExpansion$excludeDeepWater(Structure.GenerationContext context,
            CallbackInfoReturnable<Optional<Structure.GenerationStub>> result) {
        var start = result.getReturnValue();
        if (start.isEmpty()) return;
        var pos = start.get().position();
        var biome = context.biomeSource().getNoiseBiome(QuartPos.fromBlock(pos.getX()),
                QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ()), context.randomState().sampler());
        if (PelagicBiomes.isVanillaDeepOcean(biome) || biome.is(PelagicBiomes.MIDNIGHT_ZONE)) {
            result.setReturnValue(Optional.empty());
        }
    }
}
