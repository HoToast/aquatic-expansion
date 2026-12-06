package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.block.SeaFanBlock;
import aquaticexpansion.block.WaterloggedDecorationBlock;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public class DeepSeaWorldgenGameTest {
    @GameTest(template = "sea_platinum_test")
    public static void openFloorAndProtectedWater(GameTestHelper helper) {
        var level = helper.getLevel();
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        var ocean = registry.getHolderOrThrow(Biomes.DEEP_OCEAN);
        var river = registry.getHolderOrThrow(Biomes.RIVER);
        Block[] floors = {Blocks.MUD, Blocks.DIRT, Blocks.GRAVEL, Blocks.SAND, Blocks.CLAY,
                Blocks.TUBE_CORAL_BLOCK, Blocks.BRAIN_CORAL_BLOCK, Blocks.BUBBLE_CORAL_BLOCK,
                Blocks.FIRE_CORAL_BLOCK, Blocks.HORN_CORAL_BLOCK, Blocks.DEAD_TUBE_CORAL_BLOCK,
                Blocks.DEAD_BRAIN_CORAL_BLOCK, Blocks.DEAD_BUBBLE_CORAL_BLOCK, Blocks.DEAD_FIRE_CORAL_BLOCK,
                Blocks.DEAD_HORN_CORAL_BLOCK, Blocks.DEEPSLATE};
        var colors = new HashSet<Block>();
        int singles = 0;
        for (int i = 0; i < 320; i++) {
            var chunk = new ProtoChunk(new ChunkPos(i, 0), UpgradeData.EMPTY, level, registry, null);
            boolean inland = i % 5 == 0;
            chunk.fillBiomesFromNoise((x,y,z,sampler) -> inland ? river : ocean, level.getChunkSource().randomState().sampler());
            chunk.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.BIOMES);
            int base = i * 16;
            for (int dx = 0; dx < 16; dx++) {
                for (int z = 0; z < 16; z++) {
                    int x = base + dx;
                    int floor = z == 15 ? 14 : 8;
                    for (int y = floor; y <= 19; y++) {
                        Block block = y == floor ? floors[dx] : Blocks.WATER;
                        if (z == 0 && y == 18) block = Blocks.STONE;
                        if (z == 1 && y == 9 || z == 2 && y == 10) block = Blocks.SEAGRASS;
                        if (z == 3 && y == 17) block = Blocks.AIR;
                        if (z == 4 && y == 19) block = Blocks.ICE;
                        chunk.setBlockState(new BlockPos(x,y,z), block.defaultBlockState(), false);
                    }
                }
            }
            Heightmap.primeHeightmaps(chunk, java.util.EnumSet.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR));
            DeepSeaDecorations.generate(level, chunk, level.getBiomeManager().withDifferentSource((x,y,z) -> inland ? river : ocean), 20);
            for (int dx = 0; dx < 16; dx++) {
                for (int z = 0; z < 16; z++) {
                    var pos = new BlockPos(base + dx, z == 15 ? 15 : 9, z);
                    var state = chunk.getBlockState(pos);
                    if (z == 1 || z == 2) {
                        helper.assertTrue(chunk.getBlockState(z == 1 ? pos : pos.above()).is(Blocks.SEAGRASS), "Overwrote seagrass");
                    }
                    if (state.getBlock() instanceof SeaFanBlock || state.getBlock() instanceof WaterloggedDecorationBlock) {
                        helper.assertTrue(!inland && z != 0 && z != 1 && z != 3 && state.getValue(BlockStateProperties.WATERLOGGED),
                                "Decoration escaped open ocean");
                        if (state.getBlock() instanceof SeaFanBlock) {
                            helper.assertTrue(dx != 15 && z != 2 && z != 15 && chunk.getBlockState(pos.above()).is(state.getBlock()),
                                    "Invalid fan support, upper cell or height");
                            colors.add(state.getBlock());
                        } else singles++;
                    }
                }
            }
        }
        helper.assertTrue(colors.size() == 4 && singles > 0, "Expected all four live variants and single-block decorations");
        helper.succeed();
    }
}
