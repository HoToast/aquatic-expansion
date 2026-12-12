package aquaticexpansion.worldgen.atlantis;

import aquaticexpansion.mixin.StructureTemplateAccess;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModStructures;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.BaseCoralPlantTypeBlock;
import net.minecraft.world.level.block.BaseCoralWallFanBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.neoforged.neoforge.common.Tags;

public final class AtlantisPiece extends TemplateStructurePiece {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int MAX_PLATFORM_RISE = 3;
    private record Floor(byte[] height, int highest) {}
    private static final LoadingCache<StructureTemplate, Floor> FEET = CacheBuilder.newBuilder().weakKeys()
            .build(CacheLoader.from(AtlantisPiece::floorColumns));
    private final String scale;
    private final int budget, spent;
    private final List<AtlantisLoot.Chest> loot;

    AtlantisPiece(StructureTemplateManager manager, AtlantisCatalog.Lot lot, AtlantisPlanner.Plan settlement,
                   AtlantisLoot lootConfig, long worldSeed) {
        super(ModStructures.ATLANTIS_MODULE.get(), 0, manager, lot.module().id(), lot.module().id().toString(),
                settings(lot.turn()), lot.origin());
        scale = settlement == null ? "" : settlement.scale().name();
        budget = settlement == null ? 0 : settlement.budget();
        spent = settlement == null ? 0 : settlement.spent();
        loot = lootConfig.select(lot, worldSeed);
        includeFooting();
    }

    public AtlantisPiece(StructureTemplateManager manager, CompoundTag tag) {
        super(ModStructures.ATLANTIS_MODULE.get(), tag, manager, id -> settings(Rotation.valueOf(tag.getString("Rot"))));
        scale = tag.getString("Scale");
        budget = tag.getInt("Budget");
        spent = tag.getInt("Spent");
        loot = AtlantisLoot.load(tag);
        includeFooting();
    }

    private void includeFooting() {
        var b = template.getBoundingBox(placeSettings, templatePosition);
        boundingBox = new BoundingBox(b.minX(), b.minY() - AtlantisSeabed.MAX_FILL, b.minZ(),
                b.maxX(), Math.max(b.maxY(), b.minY() + FEET.getUnchecked(template).highest() + AtlantisSeabed.MAX_CUT), b.maxZ());
    }

    String settlementScale() { return scale; }

    int guardianFloor() { return templatePosition.getY(); }

    boolean isOpenGuardArea() { return templateName.contains("/infrastructure/"); }

    private static StructurePlaceSettings settings(Rotation turn) {
        return new StructurePlaceSettings().setRotation(turn).setIgnoreEntities(true).setKnownShape(true)
                .setLiquidSettings(net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.IGNORE_WATERLOGGING).addProcessor(Flooding.INSTANCE);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", getRotation().name());
        AtlantisLoot.save(tag, loot);
        if (!scale.isEmpty()) {
            tag.putString("Scale", scale); tag.putInt("Budget", budget); tag.putInt("Spent", spent);
        }
    }

    private static Floor floorColumns(StructureTemplate template) {
        var palettes = ((StructureTemplateAccess)template).aquaticExpansion$getPalettes();
        if (palettes.isEmpty()) return new Floor(new byte[0], 0);
        int width = template.getSize().getX();
        byte[] layers = new byte[width * template.getSize().getZ()];
        for (var cell : palettes.get(0).blocks()) {
            int y = cell.pos().getY();
            if (y <= MAX_PLATFORM_RISE && cell.state().blocksMotion())
                layers[cell.pos().getZ() * width + cell.pos().getX()] |= (byte)(1 << y);
        }
        int highest = 0;
        for (int i = 0; i < layers.length; i++) {
            int rise = -1;
            while (rise < MAX_PLATFORM_RISE && (layers[i] & (1 << (rise + 1))) != 0) rise++;
            layers[i] = (byte)rise;
            highest = Math.max(highest, rise);
        }
        return new Floor(layers, highest);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos pivot) {
        var feet = FEET.getUnchecked(template);
        if (feet.height().length == 0) return;
        var inverse = switch (getRotation()) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> getRotation();
        };
        int base = templatePosition.getY();
        int top = Math.min(Math.min(clip.maxY(), generator.getSeaLevel() - 1), boundingBox.maxY());
        var cursor = new BlockPos.MutableBlockPos();
        for (int x = Math.max(clip.minX(), boundingBox.minX()); x <= Math.min(clip.maxX(), boundingBox.maxX()); x++)
            for (int z = Math.max(clip.minZ(), boundingBox.minZ()); z <= Math.min(clip.maxZ(), boundingBox.maxZ()); z++) {
                var local = new BlockPos(x - templatePosition.getX(), 0, z - templatePosition.getZ()).rotate(inverse);
                int rise = feet.height()[local.getZ() * template.getSize().getX() + local.getX()];
                if (rise < 0) continue;
                support(level, cursor.set(x, base - 1, z), Math.max(clip.minY(), base - AtlantisSeabed.MAX_FILL));
                for (int y = Math.max(base + 1, clip.minY()); y <= top; y++) {
                    var state = level.getBlockState(cursor.set(x, y, z));
                    if (state.isAir() || decoration(state) || (y <= base + rise + AtlantisSeabed.MAX_CUT && sediment(state)))
                        level.setBlock(cursor, Blocks.WATER.defaultBlockState(), FLAGS);
                }
            }
        clearBuriedEntrances(level, clip);
        // Vanilla rotates the authored palette and restores block entity NBT. Never share a mutable chunk clip.
        if (template.placeInWorld(level, templatePosition, templatePosition, placeSettings.copy().setBoundingBox(clip),
                random, FLAGS)) {
            // Vanilla replaces any LootTableSeed in template NBT with the chunk placement RNG.
            // Bind the saved seed after vanilla has created and loaded the block entity.
            for (var chest : loot)
                AtlantisLoot.bind(level, clip, templatePosition.offset(chest.local().rotate(getRotation())), chest);
        }
        removeDetachedPlants(level, clip);
    }

    private void clearBuriedEntrances(WorldGenLevel level, BoundingBox clip) {
        String prefix = "aquatic_expansion:atlantis/";
        if (!templateName.startsWith(prefix)) return;
        var module = AtlantisCatalog.current().modules.get(templateName.substring(prefix.length()));
        if (module == null) return;
        for (var local : module.entrances()) {
            var gate = local.transform(templatePosition, getRotation());
            var across = gate.outward().getClockWise();
            for (int offset = -(gate.width() / 2); offset < (gate.width() + 1) / 2; offset++) {
                var floor = gate.floor().relative(across, offset);
                for (int height = 1; height <= 2; height++) {
                    var pos = floor.above(height);
                    if (!clip.isInside(pos)) continue;
                    var state = level.getBlockState(pos);
                    if (!state.getFluidState().is(FluidTags.WATER) || !state.getCollisionShape(level, pos).isEmpty())
                        level.setBlock(pos, Blocks.WATER.defaultBlockState(), FLAGS);
                }
            }
        }
    }

    private void removeDetachedPlants(WorldGenLevel level, BoundingBox clip) {
        int bottom = Math.max(Math.max(clip.minY(), boundingBox.minY()), level.getMinBuildHeight() + 1);
        int ceiling = Math.min(clip.maxY(), level.getMaxBuildHeight() - 1);
        int top = Math.min(ceiling, boundingBox.maxY() + 1);
        int minX = Math.max(clip.minX(), boundingBox.minX()), maxX = Math.min(clip.maxX(), boundingBox.maxX());
        int minZ = Math.max(clip.minZ(), boundingBox.minZ()), maxZ = Math.min(clip.maxZ(), boundingBox.maxZ());
        if (minX > maxX || minZ > maxZ) return;
        var pos = new BlockPos.MutableBlockPos();
        for (int x = minX - 1; x <= maxX + 1; x++) {
            for (int z = minZ - 1; z <= maxZ + 1; z++) {
                boolean inside = x >= minX && x <= maxX && z >= minZ && z <= maxZ;
                if (!inside && !level.hasChunk(x >> 4, z >> 4)) continue;
                for (int y = bottom; y <= top; y++) {
                    var state = level.getBlockState(pos.set(x, y, z));
                    if (state.getBlock() instanceof BaseCoralPlantTypeBlock) {
                        var support = state.getBlock() instanceof BaseCoralWallFanBlock
                                ? pos.relative(state.getValue(BaseCoralWallFanBlock.FACING).getOpposite()) : pos.below();
                        // Check only attachments whose support was in the slice this piece just placed.
                        // A wall fan can be one block beyond the building, including across a chunk seam.
                        if (boundingBox.isInside(support) && clip.isInside(support)
                                && !state.canSurvive(level, pos) && level.ensureCanWrite(pos)) {
                            level.setBlock(pos, state.getFluidState().createLegacyBlock(), FLAGS);
                        }
                        continue;
                    }
                    if (!inside || !isKelp(state) || state.canSurvive(level, pos)) continue;
                    // Atlantis is placed after kelp features with shape updates suppressed.
                    // Remove the entire detached segment, even where it extends above the roof.
                    do {
                        level.setBlock(pos, Blocks.WATER.defaultBlockState(), FLAGS);
                        pos.move(Direction.UP);
                    } while (pos.getY() <= ceiling && isKelp(level.getBlockState(pos)));
                    y = pos.getY() - 1;
                }
            }
        }
    }

    private static boolean isKelp(BlockState state) {
        return state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT);
    }

    // Reefs and ocean-exposed geodes are features placed after the noise seabed was surveyed.
    // Trim only the part inside an authored floor column, up to the module's own envelope.
    private static boolean decoration(BlockState state) {
        return state.is(BlockTags.CORALS) || state.is(BlockTags.CORAL_BLOCKS) || state.is(Blocks.SEAGRASS)
                || state.is(Blocks.TALL_SEAGRASS) || isKelp(state)
                || state.is(Blocks.SEA_PICKLE) || state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.BUDDING_AMETHYST)
                || state.is(Blocks.CALCITE) || state.is(Blocks.SMOOTH_BASALT) || state.getBlock() instanceof AmethystClusterBlock;
    }

    private static boolean sediment(BlockState state) {
        return !state.hasBlockEntity() && (state.is(BlockTags.SAND) || state.is(BlockTags.DIRT)
                || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Tags.Blocks.ORES)
                || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY) || state.is(Blocks.MUD) || state.is(Blocks.MAGMA_BLOCK));
    }

    private static void support(WorldGenLevel level, BlockPos.MutableBlockPos cursor, int lowest) {
        int start = cursor.getY();
        for (; cursor.getY() >= lowest - 1; cursor.move(Direction.DOWN)) {
            var state = level.getBlockState(cursor);
            if (state.blocksMotion()) {
                for (int y = cursor.getY() + 1; y <= start; y++)
                    level.setBlock(cursor.setY(y), ModBlocks.WHITE_SANDSTONE.get().defaultBlockState(), FLAGS);
                return;
            }
            // A deep or air-filled cavity is bridged by the authored slab; never backfill the cave.
            if (!state.getFluidState().is(FluidTags.WATER)) return;
        }
    }

    @Override
    protected void handleDataMarker(String marker, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox clip) {}

    public static final class Flooding extends StructureProcessor {
        public static final Flooding INSTANCE = new Flooding();
        private Flooding() {}

        @Override
        public StructureTemplate.StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot,
                StructureTemplate.StructureBlockInfo local, StructureTemplate.StructureBlockInfo placed, StructurePlaceSettings settings) {
            if (settings.getBoundingBox() != null && !settings.getBoundingBox().isInside(placed.pos())) return null;
            var state = placed.state();
            if (state.is(Blocks.STRUCTURE_VOID)) return null;
            if (placed.pos().getY() >= level.getSeaLevel()) return placed;
            if (state.isAir()) state = Blocks.WATER.defaultBlockState();
            else if (state.hasProperty(BlockStateProperties.WATERLOGGED) && !(state.hasProperty(BlockStateProperties.SLAB_TYPE)
                    && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE))
                state = state.setValue(BlockStateProperties.WATERLOGGED, true);
            return state == placed.state() ? placed : new StructureTemplate.StructureBlockInfo(placed.pos(), state, placed.nbt());
        }

        @Override
        protected StructureProcessorType<?> getType() { return ModStructures.ATLANTIS_FLOODING.get(); }
    }
}
