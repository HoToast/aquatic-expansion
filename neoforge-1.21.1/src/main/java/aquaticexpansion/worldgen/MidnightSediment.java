package aquaticexpansion.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class MidnightSediment {
    private MidnightSediment() {}

    // LIGHT has a 3x3 dependency square. All nine chunks have finished FEATURES, including
    // any ore or structure placement that could reach the center chunk.
    public static void deposit(ServerLevel level, List<ChunkAccess> neighbors, PelagicTerrain terrain, int seaLevel) {
        ChunkAccess center = neighbors.get(4);
        ChunkPos chunk = center.getPos();
        int left = chunk.getMinBlockX(), top = chunk.getMinBlockZ();
        if (!(center instanceof ProtoChunk) || center.isUpgrading() || !terrain.affects(left, top, 16)) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<BoundingBox> structures = null;
        for (int z = top; z < top + 16; z++) {
            for (int x = left; x < left + 16; x++) {
                var profile = terrain.column(x, z);
                int y = profile.floor();
                if (y >= 0 || !terrain.depositsMud(x, z, profile.influence())
                        || center.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) != y) continue;
                if (!center.getBlockState(pos.set(x, y + 1, z)).is(Blocks.WATER)
                        || !center.getBlockState(pos.setY(seaLevel - 1)).is(Blocks.WATER)) continue;
                // A gravel seam above a cave can fall when the new chunk starts ticking.
                var support = center.getBlockState(pos.setY(y - 1));
                if (support.getBlock() instanceof FallingBlock || !support.isFaceSturdy(center, pos, Direction.UP)) continue;
                var rock = center.getBlockState(pos.setY(y));
                if (!rock.is(Blocks.DEEPSLATE) && !rock.is(Blocks.TUFF) && !rock.is(Blocks.STONE)) continue;
                if (steep(neighbors, chunk, x, z, y)) continue;
                if (structures == null) {
                    structures = center.getAllReferences().isEmpty() ? List.of() :
                            level.structureManager().startsForStructure(chunk, s -> true).stream()
                                    .flatMap(start -> start.getPieces().stream())
                                    .map(piece -> piece.getBoundingBox()).toList();
                }
                if (structures.isEmpty() || structures.stream().noneMatch(box -> box.isInside(pos))) {
                    center.setBlockState(pos, Blocks.MUD.defaultBlockState(), false);
                }
            }
        }
    }

    private static boolean steep(List<ChunkAccess> chunks, ChunkPos center, int x, int z, int y) {
        return Math.abs(floor(chunks, center, x - 2, z) - y) > 2 || Math.abs(floor(chunks, center, x + 2, z) - y) > 2
                || Math.abs(floor(chunks, center, x, z - 2) - y) > 2 || Math.abs(floor(chunks, center, x, z + 2) - y) > 2;
    }

    private static int floor(List<ChunkAccess> chunks, ChunkPos center, int x, int z) {
        int dx = (x >> 4) - center.x, dz = (z >> 4) - center.z;
        return chunks.get(4 + dx + 3 * dz).getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
    }
}
