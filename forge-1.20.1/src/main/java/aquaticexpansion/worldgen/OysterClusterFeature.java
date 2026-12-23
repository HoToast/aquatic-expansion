package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.block.OysterClusterBlock;
import aquaticexpansion.registry.ModBlocks;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

public final class OysterClusterFeature extends Feature<OysterClusterFeature.Config> {
    public record Config(boolean stonyShoreOnly) implements FeatureConfiguration {
        // Existing configured features use {} and keep the original habitat rules.
        static final Codec<Config> CODEC = Codec.BOOL.optionalFieldOf("stony_shore_only", false)
                .xmap(Config::new, Config::stonyShoreOnly).codec();
    }

    private static final TagKey<Biome> HABITATS = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "oyster_habitats"));
    private static final int MAX_WATER_DEPTH = 16;
    private static final int SHORE_RADIUS = 64;
    private static final int SHORE_SAMPLE_STEP = 8;
    private static final int COLUMN_TRIES = 12;
    private static final Direction[] FACES = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    public OysterClusterFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        var level = context.level();
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        var origin = context.origin();
        var chunk = new ChunkPos(origin);
        var random = context.random();
        for (int i = 0; i < COLUMN_TRIES; i++) {
            int x = i == 0 ? origin.getX() : chunk.getMinBlockX() + random.nextInt(16);
            int z = i == 0 ? origin.getZ() : chunk.getMinBlockZ() + random.nextInt(16);
            if (placeInColumn(level, x, z, random, context.config().stonyShoreOnly())) return true;
        }
        return false;
    }

    static boolean placeInColumn(WorldGenLevel level, int x, int z, RandomSource random, boolean stonyShoreOnly) {
        int sea = level.getSeaLevel();
        int bottom = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        int depth = sea - bottom;
        if (depth < 1 || depth > MAX_WATER_DEPTH) return false;
        var seabed = new BlockPos(x, bottom, z);
        var biome = level.getBiome(seabed);
        if (!biome.is(HABITATS) || (stonyShoreOnly && !biome.is(Biomes.STONY_SHORE))) return false;
        for (int y = bottom; y < sea; y++) {
            if (!level.getFluidState(seabed.atY(y)).is(FluidTags.WATER)) return false;
        }

        var wet = ModBlocks.OYSTER_CLUSTER.get().defaultBlockState().setValue(OysterClusterBlock.WATERLOGGED, true);
        int firstFace = random.nextInt(FACES.length);
        for (int y = bottom; y <= Math.min(sea - 1, bottom + 2); y++) {
            var pos = seabed.atY(y);
            // The retries can cross a biome boundary, including vertically on a cliff.
            if (stonyShoreOnly && y != bottom && !level.getBiome(pos).is(Biomes.STONY_SHORE)) continue;
            var water = level.getBlockState(pos);
            if (!water.is(Blocks.WATER) || !water.getFluidState().isSource() || !level.ensureCanWrite(pos)) continue;
            for (int i = 0; i < FACES.length; i++) {
                var face = FACES[(firstFace + i) % FACES.length];
                var state = wet.setValue(OysterClusterBlock.FACING, face);
                if (!state.canSurvive(level, pos)) continue;
                var support = pos.relative(face.getOpposite());
                if (stonyShoreOnly && level.getBlockState(support).is(BlockTags.LOGS)) continue;
                if (!hasShore(level, x, z, sea)) return false;
                if (inStructure(level, pos) || inStructure(level, support)) continue;
                boolean placed = level.setBlock(pos, state.setValue(OysterClusterBlock.OYSTERS, initialCount(random)), Block.UPDATE_CLIENTS);
                // A neighbouring chunk's ore vein can still replace this support after decoration.
                if (placed && (stonyShoreOnly || level.getBiome(pos).is(Biomes.STONY_SHORE))) {
                    level.scheduleTick(pos, state.getBlock(), 1);
                }
                return placed;
            }
        }
        return false;
    }

    private static boolean hasShore(WorldGenLevel level, int x, int z, int sea) {
        // Sample heightmaps on an eight-block grid inside the disk. Only inspect ground that breaks the surface.
        var probe = new BlockPos.MutableBlockPos();
        for (int dz = -SHORE_RADIUS; dz <= SHORE_RADIUS; dz += SHORE_SAMPLE_STEP) {
            for (int dx = -SHORE_RADIUS; dx <= SHORE_RADIUS; dx += SHORE_SAMPLE_STEP) {
                if (dx * dx + dz * dz > SHORE_RADIUS * SHORE_RADIUS || !level.hasChunk((x + dx) >> 4, (z + dz) >> 4)) continue;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x + dx, z + dz) - 1;
                if (top < sea - 1) continue;
                probe.set(x + dx, top, z + dz);
                var ground = level.getBlockState(probe);
                if (!(ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(BlockTags.BASE_STONE_OVERWORLD)
                        || ground.is(Blocks.GRAVEL) || ground.is(Blocks.CLAY) || ground.is(Blocks.CALCITE)
                        || ground.is(Blocks.SANDSTONE) || ground.is(Blocks.RED_SANDSTONE))) continue;
                if (ground.getFluidState().isEmpty() && level.getFluidState(probe.above()).isEmpty()
                        && !level.getBiome(probe).is(BiomeTags.IS_OCEAN)) return true;
            }
        }
        return false;
    }

    private static boolean inStructure(WorldGenLevel level, BlockPos pos) {
        var manager = level.getLevel().structureManager();
        if (level instanceof WorldGenRegion region) manager = manager.forWorldGenRegion(region);
        for (var start : manager.startsForStructure(new ChunkPos(pos), structure -> !(structure instanceof AbandonedMinefieldStructure))) {
            if (manager.structureHasPieceAt(pos, start)) return true;
        }
        return false;
    }

    private static int initialCount(RandomSource random) {
        int roll = random.nextInt(100);
        if (roll < 60) return 1;
        if (roll < 90) return 2;
        return roll < 98 ? 3 : 4;
    }
}
