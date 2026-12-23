package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = AquaticExpansion.MOD_ID)
public final class PelagicBiomeRecovery {
    private static final String CHECKED = AquaticExpansion.MOD_ID + ":pelagic_biomes_v1";

    private PelagicBiomeRecovery() {}

    @SubscribeEvent
    public static void readChunk(ChunkDataEvent.Load event) {
        if (!event.getData().getBoolean(CHECKED) && event.getChunk() instanceof LevelChunk chunk) {
            checkLegacyChunk(chunk);
        }
    }

    @SubscribeEvent
    public static void finishChunk(ChunkEvent.Load event) {
        // An older save can also contain a partially generated chunk with an already-written biome palette.
        if (event.isNewChunk() && event.getChunk() instanceof LevelChunk chunk) {
            checkLegacyChunk(chunk);
        }
    }

    @SubscribeEvent
    public static void saveChunk(ChunkDataEvent.Save event) {
        if (event.getChunk().getPersistedStatus() == ChunkStatus.FULL && event.getLevel() instanceof ServerLevel level
                && region(level) != null) {
            event.getData().putBoolean(CHECKED, true);
        }
    }

    @Nullable
    private static PelagicRegion region(ServerLevel level) {
        if (level.dimension() == Level.OVERWORLD
                && level.getChunkSource().getGenerator().getBiomeSource() instanceof PelagicBiomes.Source source) {
            return source.aquaticExpansion$region();
        }
        return null;
    }

    private static void checkLegacyChunk(LevelChunk chunk) {
        if (!(chunk.getLevel() instanceof ServerLevel level)) return;
        var region = region(level);
        if (region != null) recoverPalette(chunk, region, level);
    }

    static void recoverPalette(LevelChunk chunk, PelagicRegion region, ServerLevel level) {
        // Work only on the chunk being deserialized, before any tracking player receives its biome sections.
        int quartX = QuartPos.fromBlock(chunk.getPos().getMinBlockX());
        int quartZ = QuartPos.fromBlock(chunk.getPos().getMinBlockZ());
        int columns = 0;
        for (int dz = 0; dz < 4; dz++) {
            for (int dx = 0; dx < 4; dx++) {
                int x = quartX + dx, z = quartZ + dz;
                if (PelagicBiomes.isVanillaDeepOcean(chunk.getNoiseBiome(x, QuartPos.fromBlock(64), z))
                        && region.contains(x, z)) {
                    columns |= 1 << (dx + 4 * dz);
                }
            }
        }
        if (columns == 0) return;
        // A station foundation or whale fall can cover the original seabed. These saved references also date
        // the chunk's generation to a version that supplied the pelagic terrain.
        boolean hasPelagicStructure = chunk.getAllReferences().entrySet().stream().anyMatch(entry ->
                !entry.getValue().isEmpty() && (entry.getKey() instanceof ResearchStationStructure
                        || entry.getKey() instanceof WhaleFallStructure));
        if (!hasPelagicStructure && !hasCarvedSeabed(chunk, region.terrain(), columns)) return;

        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var upper = biomes.getHolderOrThrow(PelagicBiomes.PELAGIC_OCEAN);
        var lower = biomes.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
        final int mask = columns;
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            var saved = chunk.getNoiseBiome(x, y, z);
            if ((mask & (1 << ((x - quartX) + 4 * (z - quartZ)))) != 0 && PelagicBiomes.isVanillaLayerCandidate(saved)) {
                return y >= 0 ? upper : lower;
            }
            return saved;
        }, level.getChunkSource().randomState().sampler());
        chunk.setUnsaved(true);
    }

    private static boolean hasCarvedSeabed(LevelChunk chunk, PelagicTerrain terrain, int columns) {
        // The seed alone could also select a chunk explored before the mod was installed.
        // Require two independent rock/water contacts at the predicted carved floor, below the native floor.
        var pos = new BlockPos.MutableBlockPos();
        int matches = 0;
        while (columns != 0) {
            int bit = Integer.numberOfTrailingZeros(columns);
            columns &= columns - 1;
            int left = chunk.getPos().getMinBlockX() + (bit % 4) * 4;
            int top = chunk.getPos().getMinBlockZ() + (bit / 4) * 4;
            for (int i = 0; i < 16; i++) {
                int x = left + i % 4, z = top + i / 4;
                var column = terrain.column(x, z);
                if (column.influence() == 0) continue;
                // This migration identifies pre-relief saves by their original carved floor.
                int bed = column.basin();
                var material = chunk.getBlockState(pos.set(x, bed, z));
                if ((material.is(BlockTags.BASE_STONE_OVERWORLD) || material.is(BlockTags.SAND)
                        || material.is(Blocks.MUD) || material.is(Blocks.GRAVEL))
                        && chunk.getFluidState(pos.set(x, bed + 1, z)).is(FluidTags.WATER)
                        && bed <= terrain.originalFloor(x, z) - 6) {
                    if (++matches == 2) return true;
                }
            }
        }
        return false;
    }
}
