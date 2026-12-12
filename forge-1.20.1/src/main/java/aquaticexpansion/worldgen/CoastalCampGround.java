package aquaticexpansion.worldgen;

import aquaticexpansion.registry.ModStructures;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

public final class CoastalCampGround extends StructureProcessor {
    public static final CoastalCampGround INSTANCE = new CoastalCampGround();
    private static final List<Block> ROCK = List.of(Blocks.GRAVEL, Blocks.ANDESITE, Blocks.COBBLESTONE);
    private static final List<Block> SAND = List.of(Blocks.SAND, Blocks.CUT_SANDSTONE, Blocks.GRAVEL);
    private static final List<Block> WOODS = List.of(Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.PODZOL);
    private static final List<Block> FIELD = List.of(Blocks.DIRT_PATH, Blocks.COARSE_DIRT, Blocks.PACKED_MUD);

    private CoastalCampGround() {}

    @Override
    public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot,
            StructureBlockInfo local, StructureBlockInfo block, StructurePlaceSettings settings) {
        var clip = settings.getBoundingBox();
        var pos = block.pos();
        if (clip != null && !clip.isInside(pos)) return null;
        if (local.pos().getY() == 0 && block.state().is(Blocks.COARSE_DIRT)) {
            // Match the crew shelters and small fixtures to the same ground as the paths.
            var tread = material(level, pos);
            var floor = tread == Blocks.DIRT_PATH ? Blocks.COARSE_DIRT : tread;
            return new StructureBlockInfo(pos, floor.defaultBlockState(), null);
        }
        if (!block.state().is(Blocks.DIRT_PATH)) return block;

        // Path cells are outside the rigid tents. Dress the existing surface at its own Y.
        int surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, pos.getX(), pos.getZ()) - 1;
        if (Math.abs(surface - pos.getY()) > CoastalCampStructure.MAX_GRADE) return null;
        var ground = pos.atY(surface);
        if (!level.getBlockState(ground).isFaceSturdy(level, ground, Direction.UP)
                || !level.getFluidState(ground.above()).isEmpty() || level.getBlockEntity(ground) != null
                || (clip != null && !clip.isInside(ground))) return null;
        return new StructureBlockInfo(ground, material(level, ground).defaultBlockState(), null);
    }

    private static Block material(LevelReader level, BlockPos pos) {
        var biome = level.getBiome(pos);
        List<Block> palette = FIELD;
        if (biome.is(Biomes.STONY_SHORE)) palette = ROCK;
        else if (biome.is(Biomes.BEACH) || biome.is(Biomes.SNOWY_BEACH)) palette = SAND;
        else if (biome.is(Biomes.FOREST) || biome.is(Biomes.FLOWER_FOREST)
                || biome.is(Biomes.BIRCH_FOREST) || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)
                || biome.is(Biomes.JUNGLE) || biome.is(Biomes.SPARSE_JUNGLE) || biome.is(Biomes.BAMBOO_JUNGLE)) palette = WOODS;
        // Most of the tread is one material, with occasional blocks of the other two.
        int pick = (int) Math.floorMod(Mth.getSeed(pos.getX(), 0, pos.getZ()), 8L);
        return palette.get(pick < 5 ? 0 : pick < 7 ? 1 : 2);
    }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos origin, BlockPos pivot,
            List<StructureBlockInfo> original, List<StructureBlockInfo> processed, StructurePlaceSettings settings) {
        var clip = settings.getBoundingBox();
        var supports = new ArrayList<StructureBlockInfo>();
        for (int i = 0; i < original.size(); i++) {
            var local = original.get(i);
            var floor = processed.get(i);
            if (local.pos().getY() != 0 || local.state().is(Blocks.DIRT_PATH)) continue;
            // Place only a short footing under real floors, joining the ground before writing blocks.
            var pos = floor.pos().below();
            int depth = 0;
            while (depth < CoastalCampStructure.MAX_GRADE && (clip == null || clip.isInside(pos))
                    && level.getBlockState(pos).canBeReplaced() && level.getFluidState(pos).isEmpty()) {
                depth++;
                pos = pos.below();
            }
            if (depth == 0 || !level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP)) continue;
            var ground = level.getBlockState(pos);
            var footing = ground.is(Blocks.SAND) ? Blocks.SANDSTONE.defaultBlockState()
                    : ground.is(BlockTags.BASE_STONE_OVERWORLD) ? ground : Blocks.COARSE_DIRT.defaultBlockState();
            for (int dy = 1; dy <= depth; dy++) {
                supports.add(new StructureBlockInfo(pos.above(dy), footing, null));
            }
        }
        processed.addAll(0, supports);
        return processed;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ModStructures.COASTAL_CAMP_GROUND.get();
    }
}
