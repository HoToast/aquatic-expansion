package aquaticexpansion.mixin;

import java.util.ArrayList;

import net.minecraft.world.level.chunk.status.WorldGenContext;

import net.minecraft.world.level.chunk.status.ChunkStep;

import net.minecraft.world.level.chunk.status.ChunkStatusTasks;

import net.minecraft.util.StaticCache2D;

import net.minecraft.server.level.GenerationChunkHolder;

import aquaticexpansion.worldgen.CombustibleIceVeins;
import aquaticexpansion.worldgen.DeepSeaDecorations;
import aquaticexpansion.worldgen.MidnightSediment;
import aquaticexpansion.worldgen.PelagicBiomes;
import aquaticexpansion.worldgen.ResearchStationPiece;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkStatusTasks.class)
public abstract class MidnightSedimentMixin {
    @Inject(method = "initializeLight", at = @At("HEAD"))
    private static void aquaticExpansion$depositMud(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk, CallbackInfoReturnable<?> callback) {
        ServerLevel level = context.level();
        ChunkGenerator generator = context.generator();
        if (level.dimension() == Level.OVERWORLD && !chunk.getPersistedStatus().isOrAfter(ChunkStatus.INITIALIZE_LIGHT)
                && chunk instanceof ProtoChunk center && !center.isUpgrading()) {
            List<ChunkAccess> chunks = new ArrayList<>(9);
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    chunks.add(cache.get(center.getPos().x + dx, center.getPos().z + dz).getLatestChunk());
                }
            }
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
