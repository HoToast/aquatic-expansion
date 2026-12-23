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
import net.minecraft.world.ticks.ScheduledTick;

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
        boolean nearMinefield = neighbors.stream().anyMatch(n ->
                n.getAllReferences().keySet().stream().anyMatch(AbandonedMinefieldStructure.class::isInstance));
        List<BoundingBox> structures = null;
        for (int z = top; z < top + 16; z++) {
            for (int x = left; x < left + 16; x++) {
                var profile = terrain.column(x, z);
                int y = profile.floor();
                if (y >= 0 || profile.influence() <= 0.75 || !terrain.inMidnightFootprint(x, z)) continue;
                int surface = center.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                if (surface != y) continue; // Also skips occupied mine and anchor columns.
                var water = center.getBlockState(pos.set(x, y + 1, z));
                if (!water.is(Blocks.WATER) || !water.getFluidState().isSource()
                        || !center.getBlockState(pos.set(x, seaLevel - 1, z)).is(Blocks.WATER)) continue;
                // A gravel seam above a cave can fall when the new chunk starts ticking.
                var support = center.getBlockState(pos.setY(y - 1));
                if (support.getBlock() instanceof FallingBlock || !support.isFaceSturdy(center, pos, Direction.UP)) continue;
                var rock = center.getBlockState(pos.setY(y));
                if (!rock.is(Blocks.DEEPSLATE) && !rock.is(Blocks.TUFF) && !rock.is(Blocks.STONE)
                        && !rock.is(Blocks.BASALT) && !rock.is(Blocks.SMOOTH_BASALT)) continue;
                int grade = slope(neighbors, chunk, x, z, y, nearMinefield);
                var material = terrain.landforms.surface(x, z, profile, grade);
                if (material == null) {
                    if (grade > 2 || !terrain.depositsMud(x, z, profile.influence())) continue;
                    material = Blocks.MUD;
                }
                if (rock.is(material)) continue;
                if (structures == null) {
                    structures = center.getAllReferences().isEmpty() ? List.of() :
                            level.structureManager().startsForStructure(chunk, s -> !(s instanceof AbandonedMinefieldStructure)).stream()
                                    .flatMap(start -> start.getPieces().stream())
                                    .map(piece -> piece.getBoundingBox()).toList();
                }
                if (structures.isEmpty() || structures.stream().noneMatch(box -> box.isInside(pos))) {
                    center.setBlockState(pos, material.defaultBlockState(), false);
                    if (material == Blocks.MAGMA_BLOCK) {
                        // ProtoChunk placement does not invoke MagmaBlock.onPlace.
                        center.getBlockTicks().schedule(new ScheduledTick<>(material, pos.immutable(), 0L, 0L));
                    }
                }
            }
        }
    }

    private static int slope(List<ChunkAccess> chunks, ChunkPos center, int x, int z, int y, boolean nearMinefield) {
        int dx = Math.max(Math.abs(floor(chunks, center, x - 2, z, nearMinefield) - y),
                Math.abs(floor(chunks, center, x + 2, z, nearMinefield) - y));
        int dz = Math.max(Math.abs(floor(chunks, center, x, z - 2, nearMinefield) - y),
                Math.abs(floor(chunks, center, x, z + 2, nearMinefield) - y));
        return Math.max(dx, dz);
    }

    private static int floor(List<ChunkAccess> chunks, ChunkPos center, int x, int z, boolean nearMinefield) {
        int dx = (x >> 4) - center.x, dz = (z >> 4) - center.z;
        ChunkAccess chunk = chunks.get(4 + dx + 3 * dz);
        int surface = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        return nearMinefield ? AbandonedMinefieldPiece.floorBelowMine(chunk, x, z, surface) : surface;
    }
}
