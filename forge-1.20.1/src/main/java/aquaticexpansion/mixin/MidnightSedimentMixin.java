package aquaticexpansion.mixin;

import aquaticexpansion.worldgen.CombustibleIceVeins;
import aquaticexpansion.worldgen.DeepSeaDecorations;
import aquaticexpansion.worldgen.MidnightSediment;
import aquaticexpansion.worldgen.PelagicBiomes;
import aquaticexpansion.worldgen.ResearchStationPiece;
import com.mojang.datafixers.util.Either;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkStatus.class)
public abstract class MidnightSedimentMixin {
    @Inject(method = "generate", at = @At("HEAD"))
    private void aquaticExpansion$depositMud(Executor executor, ServerLevel level, ChunkGenerator generator,
            StructureTemplateManager templates, ThreadedLevelLightEngine lighting,
            Function<ChunkAccess, CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> toFull,
            List<ChunkAccess> chunks, CallbackInfoReturnable<?> callback) {
        if ((Object) this == ChunkStatus.LIGHT && level.dimension() == Level.OVERWORLD
                && !chunks.get(4).getStatus().isOrAfter(ChunkStatus.LIGHT)
                && chunks.get(4) instanceof ProtoChunk center && !center.isUpgrading()) {
            ResearchStationPiece.finishPlacement(level, center);
            if (generator.getBiomeSource() instanceof PelagicBiomes.Source source && source.aquaticExpansion$region() != null) {
                MidnightSediment.deposit(level, chunks, source.aquaticExpansion$region().terrain(), generator.getSeaLevel());
            }
            var origin = center.getPos();
            // Use the actual block biome lookup (including the existing Y=0 correction) without loading neighbors.
            var biomes = level.getBiomeManager().withDifferentSource((qx, qy, qz) ->
                    chunks.get(4 + ((qx >> 2) - origin.x) + 3 * ((qz >> 2) - origin.z)).getNoiseBiome(qx, qy, qz));
            DeepSeaDecorations.generate(level, center, biomes, generator.getSeaLevel());
            CombustibleIceVeins.generate(level, center, chunks, generator.getSeaLevel());
        }
    }
}
