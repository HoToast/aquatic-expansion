package aquaticexpansion.worldgen;

import aquaticexpansion.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/** Fit bones and their attached colonies to flooded hollows carved after the start was chosen. */
public final class WhaleFallSeating extends StructureProcessor {
    public static final WhaleFallSeating INSTANCE = new WhaleFallSeating();

    private WhaleFallSeating() {}

    @Override
    public StructureBlockInfo processBlock(LevelReader level, BlockPos origin, BlockPos pivot,
            StructureBlockInfo local, StructureBlockInfo block, StructurePlaceSettings settings) {
        var clip = settings.getBoundingBox();
        if (clip != null && !clip.isInside(block.pos())) return null;
        var floor = block.pos().mutable().setY(origin.getY() - 1);
        // Vanilla processes the whole batch before writing it. All bones and worms in this
        // column therefore see the same substrate, including when a piece spans two chunks.
        while (floor.getY() > level.getMinBuildHeight()) {
            var state = level.getBlockState(floor);
            if (state.blocksMotion()) break;
            if (!state.getFluidState().is(FluidTags.WATER)) return block;
            floor.move(0, -1, 0);
        }
        int drop = origin.getY() - 1 - floor.getY();
        return drop == 0 ? block : new StructureBlockInfo(block.pos().below(drop), block.state(), block.nbt());
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return ModStructures.WHALE_FALL_SEATING.get();
    }
}
