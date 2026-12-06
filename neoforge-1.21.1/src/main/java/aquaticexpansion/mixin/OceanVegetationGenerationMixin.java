package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.PelagicBiomes;
import aquaticexpansion.worldgen.ResearchStationPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenRegion.class)
public abstract class OceanVegetationGenerationMixin implements ResearchStationPiece.TemplatePlacement {
    @Unique private static final int MIN_PELAGIC_KELP_Y = -16;
    @Unique private boolean aquaticExpansion$placingStation;

    @Shadow @Final private ServerLevel level;
    @Shadow public abstract BiomeManager getBiomeManager();

    // World generation gives each chunk decoration call its own WorldGenRegion.
    // Only the authored template runs in this scope; ordinary kelp and seagrass features run outside it.
    @Override
    public void aquaticExpansion$placeStationTemplate(Runnable placement) {
        boolean previous = aquaticExpansion$placingStation;
        aquaticExpansion$placingStation = true;
        try {
            placement.run();
        } finally {
            aquaticExpansion$placingStation = previous;
        }
    }

    @Inject(method = "setBlock", at = @At("HEAD"), cancellable = true)
    private void aquaticExpansion$checkPlantPosition(BlockPos pos, BlockState state, int flags, int recursionLeft,
            CallbackInfoReturnable<Boolean> result) {
        int y = pos.getY();
        if (y > 0 || level.dimension() != Level.OVERWORLD || aquaticExpansion$placingStation) return;
        if (state.is(Blocks.TALL_SEAGRASS)) {
            // A lower half at -1 and its upper half at 0 must both be rejected.
            if (y < 0 || state.getValue(TallSeagrassBlock.HALF) == DoubleBlockHalf.UPPER) result.setReturnValue(false);
        } else if (y < 0 && state.is(Blocks.SEAGRASS)) {
            result.setReturnValue(false);
        } else if (y < 0 && (state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT))) {
            // Use the receiving chunk's quart so a neighboring biome can't allow deeper kelp.
            if (y < MIN_PELAGIC_KELP_Y || !PelagicBiomes.isLayer(getBiomeManager().getNoiseBiomeAtPosition(pos))) {
                result.setReturnValue(false);
            }
        }
    }
}
