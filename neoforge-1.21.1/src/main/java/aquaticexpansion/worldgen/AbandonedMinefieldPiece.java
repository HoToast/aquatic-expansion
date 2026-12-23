package aquaticexpansion.worldgen;

import aquaticexpansion.block.NavalMineBlock;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModStructures;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public final class AbandonedMinefieldPiece extends StructurePiece {
    static final int MIN_COUNT = 8;
    static final int MAX_COUNT = 20;
    static final int MIN_CHAIN = 4;
    static final int MAX_CHAIN = 8;
    static final int MIN_SPAN = 12;
    static final int MAX_SPAN = 24;
    private static final int MIN_SPACING_SQUARED = 3 * 3;
    private static final int MAX_LINK_SQUARED = 5 * 5;
    private static final int SURVEY_LIMIT = 160;
    private static final int LAYOUT_TRIES = 8;
    private static final int PLACEMENT_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private final ChunkPos owner;
    private final long layoutSeed;
    private final int targetCount;
    private boolean placed;

    AbandonedMinefieldPiece(BoundingBox bounds, ChunkPos owner, long layoutSeed, int targetCount) {
        super(ModStructures.ABANDONED_MINEFIELD_PIECE.get(), 0, bounds);
        this.owner = owner;
        this.layoutSeed = layoutSeed;
        this.targetCount = targetCount;
    }

    public AbandonedMinefieldPiece(CompoundTag tag) {
        super(ModStructures.ABANDONED_MINEFIELD_PIECE.get(), tag);
        owner = new ChunkPos(tag.getLong("Owner"));
        layoutSeed = tag.getLong("LayoutSeed");
        targetCount = tag.getInt("TargetCount");
        placed = tag.getBoolean("Placed");
    }

    static int sampleSide(RandomSource random) {
        // Leave room for an irregular edge while targeting an occupied span of at least 12.
        return random.nextIntBetweenInclusive(MIN_SPAN + 2, MAX_SPAN);
    }

    static int sampleCount(RandomSource random) {
        return random.nextIntBetweenInclusive(MIN_COUNT, MAX_COUNT);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Owner", owner.toLong());
        tag.putLong("LayoutSeed", layoutSeed);
        tag.putInt("TargetCount", targetCount);
        tag.putBoolean("Placed", placed);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos pivot) {
        // The owning structure commits a complete layout in afterPlace.
    }

    boolean owns(ChunkPos chunk) {
        return owner.equals(chunk);
    }

    boolean place(WorldGenLevel level, int seaLevel) {
        if (placed) {
            return true;
        }
        var random = RandomSource.create(layoutSeed);
        List<Anchor> layout = arrange(survey(level, seaLevel, random), targetCount, random);
        if (layout.size() < MIN_COUNT) {
            return false;
        }

        BlockState water = Blocks.WATER.defaultBlockState();
        BlockState chain = Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.Y)
                .setValue(ChainBlock.WATERLOGGED, true);
        BlockState mine = ModBlocks.NAVAL_MINE.get().defaultBlockState()
                .setValue(NavalMineBlock.MODE, NavalMineBlock.Mode.ANCHORED);
        List<BlockPos> written = new ArrayList<>();
        for (Anchor anchor : layout) {
            for (int step = 1; step <= anchor.length() + 1; step++) {
                var pos = anchor.bed().above(step);
                if (!isSourceWater(level.getBlockState(pos)) || !level.setBlock(pos,
                        step <= anchor.length() ? chain : mine, PLACEMENT_FLAGS)) {
                    for (var changed : written) {
                        level.setBlock(changed, water, PLACEMENT_FLAGS);
                    }
                    return false;
                }
                written.add(pos);
            }
        }
        placed = true;
        return true;
    }

    private List<Anchor> survey(WorldGenLevel level, int seaLevel, RandomSource random) {
        BoundingBox box = getBoundingBox();
        var positions = new ObjectArrayList<BlockPos>();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            double dx = (2.0 * (x - box.minX()) + 1.0) / box.getXSpan() - 1.0;
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                double dz = (2.0 * (z - box.minZ()) + 1.0) / box.getZSpan() - 1.0;
                if (dx * dx + dz * dz <= 1.0) {
                    positions.add(new BlockPos(x, 0, z));
                }
            }
        }
        Util.shuffle(positions, random);

        Map<ChunkPos, SurveyArea> areas = new HashMap<>();
        List<Anchor> candidates = new ArrayList<>();
        for (int i = 0; i < Math.min(positions.size(), SURVEY_LIMIT); i++) {
            BlockPos column = positions.get(i);
            int length = random.nextIntBetweenInclusive(MIN_CHAIN, MAX_CHAIN);
            SurveyArea area = areas.computeIfAbsent(new ChunkPos(column), pos -> surveyArea(level, pos));
            if (area.chunk() == null || area.decorations().contains(ColumnPos.asLong(column.getX(), column.getZ()))) {
                continue;
            }

            int y = area.chunk().getHeight(Heightmap.Types.OCEAN_FLOOR, column.getX(), column.getZ());
            BlockPos bed = column.atY(y);
            BlockPos mine = bed.above(length + 1);
            if (y <= level.getMinBuildHeight() || mine.getY() + 1 >= seaLevel
                    || !level.ensureCanWrite(bed.above()) || !level.ensureCanWrite(mine)
                    || !level.getFluidState(mine.above()).is(FluidTags.WATER)) {
                continue;
            }
            BlockState support = area.chunk().getBlockState(bed);
            if (support.getBlock() instanceof FallingBlock || support.hasBlockEntity()
                    || !support.getFluidState().isEmpty() || !support.isFaceSturdy(level, bed, Direction.UP)) {
                continue;
            }

            var columnBounds = BoundingBox.fromCorners(bed, mine);
            if (area.structures().stream().anyMatch(columnBounds::intersects)) {
                continue;
            }
            if (clearSubmergedColumn(level, bed, mine)) {
                candidates.add(new Anchor(bed, length));
            }
        }
        return candidates;
    }

    private static boolean clearSubmergedColumn(WorldGenLevel level, BlockPos bed, BlockPos mine) {
        var cursor = bed.mutable();
        for (int y = bed.getY() + 1; y <= mine.getY(); y++) {
            cursor.setY(y);
            if (!isSourceWater(level.getBlockState(cursor)) || !level.getBiome(cursor).is(AbandonedMinefieldStructure.HABITATS)) {
                return false;
            }
        }
        return true;
    }

    private static SurveyArea surveyArea(WorldGenLevel level, ChunkPos pos) {
        if (!level.hasChunk(pos.x, pos.z)) {
            return SurveyArea.UNAVAILABLE;
        }
        boolean generating = level instanceof WorldGenRegion;
        var chunk = level.getChunk(pos.x, pos.z, generating ? ChunkStatus.CARVERS : ChunkStatus.FULL, false);
        // Adjacent saves can already contain fully generated chunks. Leave those untouched.
        if (chunk == null || chunk.isUpgrading() || generating
                && (!(chunk instanceof ProtoChunk) || chunk instanceof ImposterProtoChunk)) {
            return SurveyArea.UNAVAILABLE;
        }
        List<BoundingBox> bounds = new ArrayList<>();
        for (var entry : chunk.getAllReferences().entrySet()) {
            if (entry.getKey() instanceof AbandonedMinefieldStructure) {
                continue;
            }
            for (long packed : entry.getValue()) {
                var startPos = new ChunkPos(packed);
                if (!level.hasChunk(startPos.x, startPos.z)) {
                    return SurveyArea.UNAVAILABLE;
                }
                var startStatus = generating ? ChunkStatus.STRUCTURE_STARTS : ChunkStatus.FULL;
                var startChunk = level.getChunk(startPos.x, startPos.z, startStatus, false);
                if (startChunk == null) {
                    return SurveyArea.UNAVAILABLE;
                }
                var start = startChunk.getStartForStructure(entry.getKey());
                if (start != null && start.isValid()) {
                    for (var piece : start.getPieces()) {
                        bounds.add(piece.getBoundingBox());
                    }
                }
            }
        }
        return new SurveyArea(chunk, DeepSeaDecorations.reservedColumns(level.getSeed(), pos), bounds);
    }

    static List<Anchor> arrange(List<Anchor> candidates, int count, RandomSource random) {
        List<Anchor> best = List.of();
        for (int attempt = 0; attempt < Math.min(LAYOUT_TRIES, candidates.size()); attempt++) {
            var seed = candidates.get(attempt);
            List<Anchor> cluster = new ArrayList<>();
            cluster.add(seed);
            int left = seed.bed().getX(), right = left;
            int front = seed.bed().getZ(), back = front;
            while (cluster.size() < count) {
                Anchor next = null;
                int bestScore = -1;
                for (Anchor candidate : candidates) {
                    int nearest = nearestSquared(candidate, cluster);
                    if (nearest < MIN_SPACING_SQUARED || nearest > MAX_LINK_SQUARED) {
                        continue;
                    }
                    var pos = candidate.bed();
                    int growX = Math.max(left - pos.getX(), Math.max(pos.getX() - right, 0));
                    int growZ = Math.max(front - pos.getZ(), Math.max(pos.getZ() - back, 0));
                    int gain = Math.min(growX, Math.max(0, MIN_SPAN - (right - left + 1)))
                            + Math.min(growZ, Math.max(0, MIN_SPAN - (back - front + 1)));
                    int score = 8 * gain + random.nextInt(8);
                    if (score > bestScore) {
                        bestScore = score;
                        next = candidate;
                    }
                }
                if (next == null) {
                    break;
                }
                cluster.add(next);
                left = Math.min(left, next.bed().getX());
                right = Math.max(right, next.bed().getX());
                front = Math.min(front, next.bed().getZ());
                back = Math.max(back, next.bed().getZ());
            }
            if (right - left + 1 >= MIN_SPAN && back - front + 1 >= MIN_SPAN && cluster.size() > best.size()) {
                best = cluster;
                if (best.size() == count) {
                    break;
                }
            }
        }
        return best;
    }

    private static int nearestSquared(Anchor candidate, List<Anchor> cluster) {
        int nearest = Integer.MAX_VALUE;
        for (Anchor other : cluster) {
            int dx = candidate.bed().getX() - other.bed().getX();
            int dz = candidate.bed().getZ() - other.bed().getZ();
            nearest = Math.min(nearest, dx * dx + dz * dz);
        }
        return nearest;
    }

    private static boolean isSourceWater(BlockState state) {
        return state.is(Blocks.WATER) && state.getFluidState().isSource();
    }

    // Chain contributes to the vanilla floor heightmap. The sediment pass needs the original seabed.
    static int floorBelowMine(ChunkAccess chunk, int x, int z, int surface) {
        var pos = new BlockPos.MutableBlockPos(x, surface, z);
        if (!chunk.getBlockState(pos).is(ModBlocks.NAVAL_MINE.get())) {
            pos.move(Direction.UP);
        }
        var mine = chunk.getBlockState(pos);
        if (!mine.is(ModBlocks.NAVAL_MINE.get()) || mine.getValue(NavalMineBlock.MODE) != NavalMineBlock.Mode.ANCHORED) {
            return surface;
        }
        for (int length = 0; length <= MAX_CHAIN; length++) {
            var state = chunk.getBlockState(pos.move(Direction.DOWN));
            if (!state.is(Blocks.CHAIN) || state.getValue(ChainBlock.AXIS) != Direction.Axis.Y
                    || !state.getValue(ChainBlock.WATERLOGGED)) {
                return length >= MIN_CHAIN ? pos.getY() : surface;
            }
        }
        return surface;
    }

    record Anchor(BlockPos bed, int length) {}

    private record SurveyArea(ChunkAccess chunk, Set<Long> decorations, List<BoundingBox> structures) {
        private static final SurveyArea UNAVAILABLE = new SurveyArea(null, Set.of(), List.of());
    }
}
