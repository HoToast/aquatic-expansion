package aquaticexpansion.worldgen;

import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.mixin.StructureTemplateAccess;
import aquaticexpansion.registry.ModStructures;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public final class ResearchStationPiece extends TemplateStructurePiece {
    /** The depth filter for wild vegetation may accept the plants saved in this template. */
    public interface TemplatePlacement {
        void aquaticExpansion$placeStationTemplate(Runnable placement);
    }

    // Key by the loaded template itself so a datapack reload picks up a changed footprint.
    private static final LoadingCache<StructureTemplate, Footprint> FOOTPRINTS =
            CacheBuilder.newBuilder().weakKeys().build(CacheLoader.from(Footprint::read));

    ResearchStationPiece(StructureTemplateManager templates, ResourceLocation id, Rotation rotation, BlockPos origin) {
        super(ModStructures.RESEARCH_STATION_PIECE.get(), 0, templates, id, id.toString(), settings(rotation), origin);
    }

    public ResearchStationPiece(StructureTemplateManager templates, CompoundTag tag) {
        super(ModStructures.RESEARCH_STATION_PIECE.get(), tag, templates, id -> settings(Rotation.valueOf(tag.getString("Rot"))));
    }

    static StructurePlaceSettings settings(Rotation rotation) {
        var settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true)
                .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING).setKnownShape(true);
        if (rotation != Rotation.NONE) settings.addProcessor(MachineFacing.INSTANCE);
        return settings;
    }

    // MachineBlock inherits the identity rotation. Only rotate the station's two supply machines.
    public static final class MachineFacing extends StructureProcessor {
        public static final MachineFacing INSTANCE = new MachineFacing();

        private MachineFacing() {}

        @Override
        public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot,
                StructureBlockInfo local, StructureBlockInfo block, StructurePlaceSettings settings) {
            var tag = block.nbt();
            if (tag == null || !(AquaticExpansion.MOD_ID + ":supply_machine").equals(tag.getString("id"))) return block;
            var facing = BlockStateProperties.HORIZONTAL_FACING;
            var state = block.state();
            if (!state.hasProperty(facing)) return block;
            return new StructureBlockInfo(block.pos(), state.setValue(facing,
                    settings.getRotation().rotate(state.getValue(facing))), tag);
        }

        @Override
        protected StructureProcessorType<?> getType() {
            return ModStructures.STATION_MACHINE_FACING.get();
        }
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", getRotation().name());
    }

    static Footprint footprint(StructureTemplate template) {
        return FOOTPRINTS.getUnchecked(template);
    }

    record Footprint(List<BlockPos> columns, List<BlockPos> survey) {
        static Footprint read(StructureTemplate template) {
            var size = template.getSize();
            int[] lowest = new int[size.getX() * size.getZ()];
            Arrays.fill(lowest, Integer.MAX_VALUE);
            // The floor is at local Y=1 with one recessed block at Y=0. Walls,
            // plants, water and unoccupied corners are never projected down as piers.
            for (var block : ((StructureTemplateAccess) template).aquaticExpansion$getPalettes().get(0).blocks()) {
                var p = block.pos();
                if (p.getY() <= 1 && block.state().blocksMotion()) {
                    int i = p.getX() + p.getZ() * size.getX();
                    lowest[i] = Math.min(lowest[i], p.getY());
                }
            }
            List<BlockPos> columns = new ArrayList<>();
            Map<Long, BlockPos> survey = new LinkedHashMap<>();
            for (int i = 0; i < lowest.length; i++) {
                if (lowest[i] == Integer.MAX_VALUE) continue;
                var p = new BlockPos(i % size.getX(), lowest[i], i / size.getX());
                columns.add(p);
                survey.putIfAbsent(ColumnPos.asLong(p.getX() >> 2, p.getZ() >> 2), p);
            }
            return new Footprint(List.copyOf(columns), List.copyOf(survey.values()));
        }
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos pivot) {
        // Neighbouring chunks can place the same piece concurrently. Never mutate its clip or origin.
        var clipped = placeSettings.copy().setBoundingBox(clip);
        supportFoundation(level, clip, pos -> level.setBlock(pos, Blocks.OXIDIZED_COPPER.defaultBlockState(), Block.UPDATE_CLIENTS));
        Runnable placeTemplate = () -> template.placeInWorld(level, templatePosition, pivot, clipped, random,
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (level instanceof TemplatePlacement region) {
            region.aquaticExpansion$placeStationTemplate(placeTemplate);
        } else {
            placeTemplate.run();
        }
    }

    private void supportFoundation(BlockGetter blocks, BoundingBox clip, Consumer<BlockPos> fillGap) {
        var cursor = new BlockPos.MutableBlockPos();
        int minY = Math.max(blocks.getMinBuildHeight(), clip.minY());
        for (var local : footprint(template).columns()) {
            var floor = templatePosition.offset(local.rotate(getRotation()));
            if (!clip.isInside(floor)) continue;
            cursor.set(floor).move(Direction.DOWN);
            while (cursor.getY() >= minY) {
                var state = blocks.getBlockState(cursor);
                if (foundationGap(state)) {
                    fillGap.accept(cursor);
                } else if (!state.is(Blocks.OXIDIZED_COPPER) && !(state.getBlock() instanceof FallingBlock)) {
                    break;
                }
                // Leave sand and gravel in place, supporting any gap below them before they can fall.
                cursor.move(Direction.DOWN);
            }
        }
    }

    private static boolean foundationGap(BlockState state) {
        return state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.BUBBLE_COLUMN)
                || state.is(Blocks.SEAGRASS) || state.is(Blocks.TALL_SEAGRASS)
                || state.is(Blocks.KELP) || state.is(Blocks.KELP_PLANT);
    }

    public static void finishPlacement(ServerLevel level, ChunkAccess chunk) {
        if (chunk.getAllReferences().keySet().stream().noneMatch(ResearchStationStructure.class::isInstance)) return;
        boolean hasIce = Arrays.stream(chunk.getSections()).anyMatch(section -> section.maybeHas(state -> state.is(BlockTags.ICE)));
        for (var start : level.structureManager().startsForStructure(chunk.getPos(), ResearchStationStructure.class::isInstance)) {
            for (var piece : start.getPieces()) {
                if (piece instanceof ResearchStationPiece station) {
                    station.finishFoundation(chunk);
                    if (hasIce) station.restoreAirAndWater(chunk);
                }
            }
        }
    }

    void finishFoundation(ChunkAccess chunk) {
        // At LIGHT all neighbouring features are finished. A late gravel deposit over a cavity can
        // otherwise fall out from under an existing copper pier. Support the gravel before it ticks.
        var at = chunk.getPos();
        var clip = new BoundingBox(at.getMinBlockX(), chunk.getMinBuildHeight(), at.getMinBlockZ(),
                at.getMaxBlockX(), chunk.getMaxBuildHeight() - 1, at.getMaxBlockZ());
        supportFoundation(chunk, clip, pos -> chunk.setBlockState(pos, Blocks.OXIDIZED_COPPER.defaultBlockState(), false));
    }

    void restoreAirAndWater(ChunkAccess chunk) {
        var chunkPos = chunk.getPos();
        for (var block : ((StructureTemplateAccess) template).aquaticExpansion$getPalettes().get(0).blocks()) {
            var state = block.state();
            if (!state.isAir() && !state.is(Blocks.WATER)) continue;
            var pos = templatePosition.offset(block.pos().rotate(getRotation()));
            if ((pos.getX() >> 4) == chunkPos.x && (pos.getZ() >> 4) == chunkPos.z
                    && chunk.getBlockState(pos).is(BlockTags.ICE)) {
                chunk.setBlockState(pos, state, false);
            }
        }
    }

    @Override
    protected void handleDataMarker(String marker, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox clip) {
        // The research station templates have no data markers.
    }
}
