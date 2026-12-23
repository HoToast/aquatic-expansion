package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;

public final class SeaPlatinumOreFeature extends Feature<OreConfiguration> {
    private static final TagKey<Biome> OCEANS = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "sea_platinum_oceans"));
    private static final int MIN_Y = -54;
    private static final int MAX_Y = 32;
    private static final int MIN_VEIN_SIZE = 2;
    private static final Direction[] DIRECTIONS = Direction.values();

    public SeaPlatinumOreFeature() {
        super(OreConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<OreConfiguration> context) {
        WorldGenLevel level = context.level();
        OreConfiguration config = context.config();
        if (!level.getLevel().dimension().equals(Level.OVERWORLD) || config.size < MIN_VEIN_SIZE) {
            return false;
        }

        RandomSource random = context.random();
        int targetSize = rollVeinSize(random, config.size);
        Map<BlockPos, BlockState> vein = new LinkedHashMap<>();
        List<BlockPos> frontier = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        frontier.add(context.origin());
        visited.add(context.origin());

        // Select from adjacent rock, including at a biome border, before writing any ore.
        while (!frontier.isEmpty() && vein.size() < targetSize) {
            BlockPos pos = frontier.remove(random.nextInt(frontier.size()));
            BlockState ore = replacement(level, random, config, pos);
            if (ore == null) {
                continue;
            }
            vein.put(pos, ore);
            for (Direction direction : DIRECTIONS) {
                BlockPos neighbor = pos.relative(direction);
                if (visited.add(neighbor)) {
                    frontier.add(neighbor);
                }
            }
        }

        if (vein.size() < MIN_VEIN_SIZE) {
            return false;
        }
        vein.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS));
        return true;
    }

    private static int rollVeinSize(RandomSource random, int maxSize) {
        if (maxSize == MIN_VEIN_SIZE) {
            return MIN_VEIN_SIZE;
        }
        // With a cap of 7, roll the original 2–6 and grow by one in four out of five cases.
        // This gives a mean of 4.8 while retaining both two-block pockets and the configured cap.
        int base = random.nextIntBetweenInclusive(MIN_VEIN_SIZE, maxSize - 1);
        return base + (random.nextInt(5) < 4 ? 1 : 0);
    }

    private static BlockState replacement(WorldGenLevel level, RandomSource random, OreConfiguration config,
            BlockPos pos) {
        if (pos.getY() < MIN_Y || pos.getY() > MAX_Y || level.isOutsideBuildHeight(pos)
                || !level.ensureCanWrite(pos) || !level.getBiome(pos).is(OCEANS)) {
            return null;
        }
        // A new vein can cross into a previously saved neighbor at the edge of a world.
        if (level instanceof WorldGenRegion region) {
            var chunk = region.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.CARVERS, false);
            if (!(chunk instanceof ProtoChunk) || chunk instanceof ImposterProtoChunk || chunk.isUpgrading()) {
                return null;
            }
        }
        BlockState existing = level.getBlockState(pos);
        // Keep tag extensions from making an existing ore eligible for replacement.
        if (!existing.is(Blocks.STONE) && !existing.is(Blocks.GRANITE) && !existing.is(Blocks.DIORITE)
                && !existing.is(Blocks.ANDESITE) && !existing.is(Blocks.DEEPSLATE) && !existing.is(Blocks.TUFF)) {
            return null;
        }
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (OreConfiguration.TargetBlockState target : config.targetStates) {
            if (OreFeature.canPlaceOre(existing, level::getBlockState, random, config, target, cursor)) {
                return target.state;
            }
        }
        return null;
    }
}
