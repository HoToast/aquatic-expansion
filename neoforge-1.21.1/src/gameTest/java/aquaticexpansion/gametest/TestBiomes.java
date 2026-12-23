package aquaticexpansion.gametest;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.PalettedContainer;

public final class TestBiomes {
    private TestBiomes() {}

    static void setBiome(ServerLevel level, BlockPos pos, ResourceKey<Biome> key, List<Runnable> undo) {
        setRegion(level, pos, pos, key, undo);
    }

    // Block biome lookup may select a neighboring quart, even across chunk boundaries.
    @SuppressWarnings("unchecked")
    public static void setRegion(ServerLevel level, BlockPos min, BlockPos max, ResourceKey<Biome> key, List<Runnable> undo) {
        var biome = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(key);
        for (var cell : BlockPos.betweenClosed(QuartPos.fromBlock(min.getX()) - 1, QuartPos.fromBlock(min.getY()) - 1,
                QuartPos.fromBlock(min.getZ()) - 1, QuartPos.fromBlock(max.getX()) + 1, QuartPos.fromBlock(max.getY()) + 1,
                QuartPos.fromBlock(max.getZ()) + 1)) {
            int x = cell.getX(), y = cell.getY(), z = cell.getZ();
            var chunk = level.getChunk(QuartPos.toSection(x), QuartPos.toSection(z));
            var section = chunk.getSection(chunk.getSectionIndex(QuartPos.toBlock(y)));
            var biomes = (PalettedContainer<Holder<Biome>>) section.getBiomes();
            int sx = x & 3, sy = y & 3, sz = z & 3;
            var old = biomes.getAndSet(sx, sy, sz, biome);
            undo.add(() -> biomes.set(sx, sy, sz, old));
        }
    }
}
