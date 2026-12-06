package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public class WhaleFallGameTest {
    @GameTest(template = "sea_platinum_test")
    public static void bonesAndWormsSettleTogetherInCarvedWater(GameTestHelper test) {
        var level = test.getLevel();
        var floor = test.absolutePos(new BlockPos(1, 1, 1));
        var worm = ModBlocks.OSEDAX_CLUSTER.get();
        for (String name : List.of("arched", "side_rest", "broken_back", "silt_exposed", "scattered")) {
            var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "whale_fall/" + name);
            var template = level.getServer().getStructureManager().get(id).orElseThrow();
            var settings = new StructurePlaceSettings().addProcessor(WhaleFallSeating.INSTANCE);
            var colony = template.filterBlocks(BlockPos.ZERO, settings, worm).stream()
                    .filter(info -> info.pos().getY() == 1).findFirst().orElseThrow();
            level.setBlock(floor, Blocks.GRAVEL.defaultBlockState(), 2);
            for (int y = 1; y <= 6; y++) level.setBlock(floor.above(y), Blocks.WATER.defaultBlockState(), 2);
            var origin = floor.above(5).subtract(colony.pos());
            settings.setBoundingBox(BoundingBox.fromCorners(floor, floor.above(6)));
            template.placeInWorld(level, origin, origin, settings, level.random, 2);
            var state = level.getBlockState(floor.above(2));
            test.assertTrue(level.getBlockState(floor.above()).is(Blocks.BONE_BLOCK) && state.is(worm)
                            && state.canSurvive(level, floor.above(2)) && state.getFluidState().is(FluidTags.WATER),
                    "Bone and colony did not settle three blocks onto the floor: " + name);
        }
        test.succeed();
    }
}
