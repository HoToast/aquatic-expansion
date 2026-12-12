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

final class TestBiomes {
    private TestBiomes() {}

    @SuppressWarnings("unchecked")
    static void setBiome(ServerLevel level, BlockPos pos, ResourceKey<Biome> key, List<Runnable> undo) {
        var biome = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(key);
        int qx = QuartPos.fromBlock(pos.getX()), qy = QuartPos.fromBlock(pos.getY()), qz = QuartPos.fromBlock(pos.getZ());
        for (int x = qx - 1; x <= qx + 1; x++) for (int y = qy - 1; y <= qy + 1; y++) for (int z = qz - 1; z <= qz + 1; z++) {
            var chunk = level.getChunk(QuartPos.toSection(x), QuartPos.toSection(z));
            var section = chunk.getSection(chunk.getSectionIndex(QuartPos.toBlock(y)));
            var biomes = (PalettedContainer<Holder<Biome>>) section.getBiomes();
            int sx = x & 3, sy = y & 3, sz = z & 3;
            var old = biomes.getAndSet(sx, sy, sz, biome);
            undo.add(() -> biomes.set(sx, sy, sz, old));
        }
    }
}
