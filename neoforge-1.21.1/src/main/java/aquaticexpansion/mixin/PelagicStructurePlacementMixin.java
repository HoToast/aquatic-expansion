package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.PelagicBiomes;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.OceanMonumentStructure;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChunkGenerator.class)
abstract class PelagicStructurePlacementMixin {
    @Shadow public abstract BiomeSource getBiomeSource();

    @ModifyVariable(method = "tryGenerateStructure", at = @At("STORE"), ordinal = 0)
    private StructureStart aquaticExpansion$rejectOceanStructures(StructureStart start) {
        if (!start.isValid()) {
            return start;
        }
        var structure = start.getStructure();
        if (!(structure instanceof OceanMonumentStructure)
                && !(structure instanceof ShipwreckStructure shipwreck && !shipwreck.isBeached)) {
            return start;
        }
        if (!(getBiomeSource() instanceof PelagicBiomes.Source source) || source.aquaticExpansion$region() == null) {
            return start;
        }
        var region = source.aquaticExpansion$region();
        for (var piece : start.getPieces()) {
            var bounds = piece.getBoundingBox();
            // Submerged wrecks acquire their final Y during placement. Check their full
            // horizontal footprint against the shared Pelagic Ocean–Midnight Zone columns.
            if (region.overlapsBiome(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ())) {
                return StructureStart.INVALID_START;
            }
        }
        return start;
    }
}
