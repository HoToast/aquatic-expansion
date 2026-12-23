package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Runs once, after nearby features and the center chunk's sediment have finished writing. */
public final class DeepSeaDecorations {
    private static final TagKey<Block> FAN_SUPPORT = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "deep_sea_fan_substrates"));
    private static final long SALT = 0x49a64f2a61b8c207L;

    enum Kind {
        FAN(20, 60, 2), SPONGE(25, 70, 3), OSEDAX(5, 20, 2);

        final int ordinary, midnight, maxCount;

        Kind(int ordinary, int midnight, int maxCount) {
            this.ordinary = ordinary;
            this.midnight = midnight;
            this.maxCount = maxCount;
        }

        Block block(RandomSource random) {
            return switch (this) {
                case SPONGE -> ModBlocks.DEEP_SEA_SPONGE_CLUSTER.get();
                case OSEDAX -> ModBlocks.OSEDAX_CLUSTER.get();
                case FAN -> switch (random.nextInt(4)) {
                    case 0 -> ModBlocks.RED_DEEP_SEA_FAN.get();
                    case 1 -> ModBlocks.ORANGE_DEEP_SEA_FAN.get();
                    case 2 -> ModBlocks.MAGENTA_DEEP_SEA_FAN.get();
                    default -> ModBlocks.YELLOW_DEEP_SEA_FAN.get();
                };
            };
        }
    }

    private DeepSeaDecorations() {}

    public static void generate(ServerLevel level, ChunkAccess chunk, BiomeManager biomes, int sea) {
        var origin = chunk.getPos();
        List<BoundingBox> structures = null;
        for (Site site : sites(level.getSeed(), origin)) {
            var kind = site.kind();
            int y = floorHeight(chunk, site.x(), site.z(), sea) + 1;
            if (y < chunk.getMinBuildHeight() + 1 || y + (kind == Kind.FAN ? 1 : 0) >= 16 || y >= sea) continue;
            var pos = new BlockPos(site.x(), y, site.z());
            var bed = biomes.getBiome(pos);
            var surface = biomes.getBiome(pos.atY(sea));
            if (!(surface.is(BiomeTags.IS_OCEAN) || surface.is(PelagicBiomes.PELAGIC_OCEAN))) continue;
            if (!bed.is(PelagicBiomes.MIDNIGHT_ZONE) && (site.roll() >= kind.ordinary
                    || !(bed.is(BiomeTags.IS_OCEAN) || bed.is(PelagicBiomes.PELAGIC_OCEAN)))) continue;
            var support = chunk.getBlockState(pos.below());
            // Leave the water column free for the vent's first vanilla magma tick.
            if (support.is(Blocks.MAGMA_BLOCK) && bed.is(PelagicBiomes.MIDNIGHT_ZONE)) continue;
            if (!support.isFaceSturdy(chunk, pos.below(), Direction.UP) || support.hasBlockEntity()
                    || kind == Kind.FAN && !support.is(FAN_SUPPORT)) continue;
            if (!sourceWater(chunk.getBlockState(pos)) || kind == Kind.FAN && !sourceWater(chunk.getBlockState(pos.above()))) continue;
            if (!openWater(chunk, pos, sea)) continue;
            if (structures == null) {
                structures = chunk.getAllReferences().isEmpty() ? List.of()
                        : level.structureManager().startsForStructure(origin, s -> !(s instanceof AbandonedMinefieldStructure)).stream()
                                .flatMap(start -> start.getPieces().stream()).map(piece -> piece.getBoundingBox()).toList();
            }
            if (!structures.isEmpty()) {
                var occupied = placementBounds(pos, kind);
                if (structures.stream().anyMatch(box -> box.intersects(occupied))) continue;
            }
            var lower = site.block().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
            chunk.setBlockState(pos, lower, false);
            if (kind == Kind.FAN) {
                chunk.setBlockState(pos.above(), lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), false);
            }
        }
    }

    // Minefields arrive before the decoration pass. Reserve the exact columns this pass may use.
    static Set<Long> reservedColumns(long seed, ChunkPos origin) {
        Set<Long> columns = new HashSet<>();
        for (Site site : sites(seed, origin)) {
            columns.add(ColumnPos.asLong(site.x(), site.z()));
        }
        return columns;
    }

    private static List<Site> sites(long seed, ChunkPos origin) {
        var random = RandomSource.create(seed ^ SALT).forkPositional().at(origin.x, 0, origin.z);
        List<Site> sites = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            int roll = random.nextInt(100);
            if (roll >= kind.midnight) continue;
            int ax = random.nextInt(16), az = random.nextInt(16);
            int count = 1 + random.nextInt(kind.maxCount);
            for (int i = 0; i < count; i++) {
                int x = ax + (i == 0 ? 0 : random.nextInt(7) - 3);
                int z = az + (i == 0 ? 0 : random.nextInt(7) - 3);
                Block block = kind.block(random);
                if (x < 0 || x >= 16 || z < 0 || z >= 16) continue;
                sites.add(new Site(kind, roll, x + origin.getMinBlockX(), z + origin.getMinBlockZ(), block));
            }
        }
        return sites;
    }

    private record Site(Kind kind, int roll, int x, int z, Block block) {}

    private static BoundingBox placementBounds(BlockPos pos, Kind kind) {
        return new BoundingBox(pos.getX(), pos.getY() - 1, pos.getZ(), pos.getX(),
                pos.getY() + (kind == Kind.FAN ? 1 : 0), pos.getZ());
    }

    private static boolean sourceWater(BlockState state) {
        return state.is(Blocks.WATER) && state.getFluidState().isSource();
    }

    private static int floorHeight(ChunkAccess chunk, int x, int z, int sea) {
        int y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        if (y < sea - 1) return y;
        var scan = new BlockPos.MutableBlockPos(x, y, z);
        if (!chunk.getBlockState(scan).is(BlockTags.ICE)) return y;
        // The vanilla floor heightmap stops on ice. Walk only the selected ice-capped column.
        while (y > chunk.getMinBuildHeight() && chunk.getBlockState(scan.setY(y)).is(BlockTags.ICE)) y--;
        while (y > chunk.getMinBuildHeight() && chunk.getFluidState(scan.setY(y)).is(FluidTags.WATER)
                && !Heightmap.Types.OCEAN_FLOOR.isOpaque().test(chunk.getBlockState(scan))) y--;
        return y;
    }

    private static boolean openWater(ChunkAccess chunk, BlockPos pos, int sea) {
        var scan = pos.mutable();
        int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
        if (top < sea - 1) return false;
        // Only candidates that passed the cheap tests reach this single vertical column check.
        boolean ice = false;
        for (int y = pos.getY() + 1; y <= top; y++) {
            var state = chunk.getBlockState(scan.setY(y));
            if (state.is(BlockTags.ICE)) ice = true;
            else if (ice || !state.getFluidState().is(FluidTags.WATER)) return false;
        }
        return true;
    }
}
