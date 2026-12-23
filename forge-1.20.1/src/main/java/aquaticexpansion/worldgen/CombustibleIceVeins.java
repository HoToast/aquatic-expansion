package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** A post-decoration pass. Each destination chunk reconstructs the same vein geometry independently. */
public final class CombustibleIceVeins {
    private static final int MIN_Y = -64;
    private static final int MAX_Y = 15;
    private static final int MIN_SIZE = 6;
    private static final int MAX_SIZE = 24;
    private static final int REACH = 4;
    private static final int LAND_ATTEMPTS = 1;
    private static final int OCEAN_ATTEMPTS = 3;
    private static final int PELAGIC_ATTEMPTS = 5;
    private static final int HEIGHT_RANGE = MAX_Y - MIN_Y + 1;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final ResourceLocation RANDOM = id("combustible_ice_veins");
    private static final TagKey<Biome> OCEAN = TagKey.create(Registries.BIOME, id("combustible_ice_oceans"));
    private static final TagKey<Biome> PELAGIC = TagKey.create(Registries.BIOME, id("combustible_ice_rich"));

    private CombustibleIceVeins() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, path);
    }

    static int attempts(Holder<Biome> surface, Holder<Biome> deep) {
        if (surface.is(PELAGIC) || deep.is(PELAGIC)) return PELAGIC_ATTEMPTS;
        return surface.is(OCEAN) ? OCEAN_ATTEMPTS : LAND_ATTEMPTS;
    }

    public static void generate(ServerLevel level, ChunkAccess center, List<ChunkAccess> neighbors, int seaLevel) {
        var random = level.getChunkSource().randomState().getOrCreateRandomFactory(RANDOM);
        var chunk = center.getPos();
        var biomeSource = level.getChunkSource().getGenerator().getBiomeSource();
        var region = biomeSource instanceof PelagicBiomes.Source source ? source.aquaticExpansion$region() : null;
        var terrain = region == null ? null : region.terrain();
        int minY = Math.max(MIN_Y, center.getMinBuildHeight());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<BoundingBox> protectedPieces = center.getAllReferences().isEmpty() ? List.of() : null;
        for (var owner : neighbors) {
            var origin = owner.getPos();
            int quartX = QuartPos.fromBlock(origin.getMiddleBlockX());
            int quartZ = QuartPos.fromBlock(origin.getMiddleBlockZ());
            int budget = attempts(owner.getNoiseBiome(quartX, QuartPos.fromBlock(seaLevel - 1), quartZ),
                    owner.getNoiseBiome(quartX, QuartPos.fromBlock(-32), quartZ));
            for (int i = 0; i < budget; i++) {
                var veinRandom = random.at(origin.x, i, origin.z);
                int x = origin.getMinBlockX() + veinRandom.nextInt(16);
                int z = origin.getMinBlockZ() + veinRandom.nextInt(16);
                if (x + REACH < chunk.getMinBlockX() || x - REACH > chunk.getMaxBlockX()
                        || z + REACH < chunk.getMinBlockZ() || z - REACH > chunk.getMaxBlockZ()) continue;
                int y = anchorY(veinRandom, x, z, budget == PELAGIC_ATTEMPTS ? terrain : null);
                for (long point : shape(veinRandom, x, y, z)) {
                    pos.set(point);
                    if ((pos.getX() >> 4) != chunk.x || (pos.getZ() >> 4) != chunk.z
                            || pos.getY() < minY || pos.getY() > MAX_Y || center.isOutsideBuildHeight(pos)) continue;
                    var replacement = replacement(center.getBlockState(pos));
                    if (replacement == null) continue;
                    if (protectedPieces == null) {
                        protectedPieces = level.structureManager().startsForStructure(chunk, structure -> true).stream()
                                .flatMap(start -> start.getPieces().stream())
                                .map(piece -> piece.getBoundingBox()).toList();
                    }
                    if (outsidePieces(pos, protectedPieces)) center.setBlockState(pos, replacement, false);
                }
            }
        }
    }

    private static boolean outsidePieces(BlockPos pos, List<BoundingBox> pieces) {
        for (var box : pieces) {
            if (box.isInside(pos)) return false;
        }
        return true;
    }

    static BlockState replacement(BlockState rock) {
        // Tags can be extended by packs. The vanilla host whitelist keeps added ores and building blocks safe.
        if ((rock.is(Blocks.DEEPSLATE) || rock.is(Blocks.TUFF)) && rock.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES)) {
            return ModBlocks.DEEPSLATE_COMBUSTIBLE_ICE_ORE.get().defaultBlockState();
        }
        if ((rock.is(Blocks.STONE) || rock.is(Blocks.GRANITE) || rock.is(Blocks.DIORITE) || rock.is(Blocks.ANDESITE))
                && rock.is(BlockTags.STONE_ORE_REPLACEABLES)) {
            return ModBlocks.COMBUSTIBLE_ICE_ORE.get().defaultBlockState();
        }
        return null;
    }

    static int anchorY(RandomSource random, int x, int z, PelagicTerrain terrain) {
        int ceiling = MAX_Y;
        if (terrain != null && terrain.inMidnightFootprint(x, z)) {
            // Fit the bottom-heavy distribution to the local abyssal bed. Leave room for
            // vein tips to intersect the rock face and the surface of the seabed.
            int bed = terrain.column(x, z).floor();
            if (bed < MAX_Y - 2) ceiling = Math.max(MIN_Y, bed + 2);
        }
        int roll = Math.min(random.nextInt(HEIGHT_RANGE), random.nextInt(HEIGHT_RANGE));
        return MIN_Y + roll * (ceiling - MIN_Y + 1) / HEIGHT_RANGE;
    }

    static long[] shape(RandomSource random, int x, int y, int z) {
        int size = random.nextIntBetweenInclusive(MIN_SIZE, MAX_SIZE);
        long[] selected = new long[size];
        long[] frontier = new long[size * DIRECTIONS.length];
        frontier[0] = BlockPos.asLong(x, y, z);
        int available = 1;
        for (int i = 0; i < size; i++) {
            int index = random.nextInt(available);
            long point = frontier[index];
            frontier[index] = frontier[--available];
            selected[i] = point;
            for (var direction : DIRECTIONS) {
                int nx = BlockPos.getX(point) + direction.getStepX();
                int ny = BlockPos.getY(point) + direction.getStepY();
                int nz = BlockPos.getZ(point) + direction.getStepZ();
                if (Math.abs(nx - x) > REACH || Math.abs(ny - y) > REACH || Math.abs(nz - z) > REACH) continue;
                long next = BlockPos.asLong(nx, ny, nz);
                if (!contains(selected, i + 1, next) && !contains(frontier, available, next)) {
                    frontier[available++] = next;
                }
            }
        }
        return selected;
    }

    private static boolean contains(long[] points, int count, long point) {
        for (int i = 0; i < count; i++) {
            if (points[i] == point) return true;
        }
        return false;
    }
}
