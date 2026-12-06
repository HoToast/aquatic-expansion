package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.PelagicAquifer;
import aquaticexpansion.worldgen.PelagicTerrain;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(NoiseChunk.class)
public abstract class PelagicNoiseChunkMixin implements PelagicTerrain.NoiseAccess {
    @Shadow @Final @Mutable private Aquifer aquifer;
    @Shadow @Final int firstNoiseX;
    @Shadow @Final int firstNoiseZ;
    @Shadow @Final int cellCountXZ;
    @Shadow @Final int cellWidth;

    @Override
    public void aquaticExpansion$useTerrain(PelagicTerrain terrain, NoiseGeneratorSettings settings) {
        int x = QuartPos.toBlock(firstNoiseX), z = QuartPos.toBlock(firstNoiseZ), width = cellCountXZ * cellWidth;
        if (terrain.affects(x, z, width)) {
            aquifer = new PelagicAquifer(aquifer, terrain, x, z, width, settings);
        }
    }
}
