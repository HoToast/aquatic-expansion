package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.block.OysterClusterBlock;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModFeatures;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasurePieces;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OysterShoreTest {
    private static final int SEA = 63;
    private static final int X = 8;
    private static final int Z = 8;

    private static WorldGenRegion coast(GameTestHelper test, int depth, Block floor, int shoreDistance, Block shore) {
        var level = test.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var ocean = biomes.getHolderOrThrow(Biomes.OCEAN);
        var beach = biomes.getHolderOrThrow(Biomes.STONY_SHORE);
        var chunks = new ArrayList<ChunkAccess>();
        for (int cz = -4; cz <= 4; cz++) for (int cx = -4; cx <= 4; cx++) {
            var chunk = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, level, biomes, null);
            chunk.fillBiomesFromNoise((qx, qy, qz, climate) -> qx < 4 ? ocean : beach,
                    level.getChunkSource().randomState().sampler());
            chunk.setStatus(ChunkStatus.BIOMES);
            chunks.add(chunk);
        }
        var region = new WorldGenRegion(level, chunks, ChunkStatus.FEATURES, 0) {
            @Override public int getSeaLevel() { return SEA; }
        };
        set(region, X, SEA - depth - 1, Z, floor);
        for (int y = SEA - depth; y < SEA; y++) set(region, X, y, Z, Blocks.WATER);
        if (shore != Blocks.AIR) set(region, X + shoreDistance, SEA - 1, Z, shore);
        return region;
    }

    private static void set(WorldGenRegion region, int x, int y, int z, Block block) {
        region.getChunk(x >> 4, z >> 4, ChunkStatus.EMPTY).setBlockState(new BlockPos(x, y, z), block.defaultBlockState(), false);
    }

    private static boolean tryColumn(WorldGenRegion region) {
        return OysterClusterFeature.placeInColumn(region, X, Z, RandomSource.create(42));
    }

    @GameTest(template = "sea_platinum_test", batch = "oyster_coast")
    public static void shallowStoneAndSubmergedTimber(GameTestHelper test) {
        var coast = coast(test, 16, Blocks.STONE, 64, Blocks.GRAVEL);
        var bottom = new BlockPos(X, SEA - 16, Z);
        boolean placed = ModFeatures.OYSTER_CLUSTER.get().place(NoneFeatureConfiguration.INSTANCE, coast,
                test.getLevel().getChunkSource().getGenerator(), RandomSource.create(42), bottom);
        var stoneOysters = coast.getBlockState(bottom);
        test.assertTrue(placed && stoneOysters.is(ModBlocks.OYSTER_CLUSTER.get())
                && stoneOysters.getValue(OysterClusterBlock.FACING) == Direction.UP
                && stoneOysters.getValue(OysterClusterBlock.WATERLOGGED), "Sixteen-block water and a coast 64 blocks away must qualify");
        test.assertTrue(tryColumn(coast(test, 1, Blocks.STONE, 16, Blocks.STONE)), "One-block water must qualify");

        var timber = coast(test, 5, Blocks.SAND, 16, Blocks.STONE);
        var target = new BlockPos(X, SEA - 5, Z);
        set(timber, X - 1, target.getY(), Z, Blocks.STRIPPED_OAK_LOG);
        test.assertTrue(tryColumn(timber) && timber.getBlockState(target).getValue(OysterClusterBlock.FACING) == Direction.EAST,
                "Submerged wood must allow side attachment over loose sediment");
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "oyster_coast")
    public static void rejectDeepOffshoreDryAndOccupiedSites(GameTestHelper test) {
        test.assertTrue(!tryColumn(coast(test, 17, Blocks.STONE, 16, Blocks.STONE)), "Seventeen-block water qualified");
        test.assertTrue(!tryColumn(coast(test, 4, Blocks.STONE, 65, Blocks.STONE)), "A shore 65 blocks away qualified");
        var diagonal = coast(test, 4, Blocks.STONE, 16, Blocks.AIR);
        set(diagonal, X + 64, SEA - 1, Z + 8, Blocks.STONE);
        test.assertTrue(!tryColumn(diagonal), "A sampled shore outside the circular radius qualified");
        test.assertTrue(!tryColumn(coast(test, 4, Blocks.STONE, 16, Blocks.AIR)), "Open water qualified");
        test.assertTrue(!tryColumn(coast(test, 4, Blocks.STONE, 16, Blocks.ICE)), "Offshore ice qualified as a shore");
        test.assertTrue(!tryColumn(coast(test, 0, Blocks.STONE, 16, Blocks.STONE)), "Exposed bed qualified");
        test.assertTrue(!tryColumn(coast(test, 4, Blocks.SAND, 16, Blocks.STONE)), "Uncovered sand qualified as a support");
        var brokenColumn = coast(test, 5, Blocks.STONE, 16, Blocks.STONE);
        set(brokenColumn, X, SEA - 2, Z, Blocks.AIR);
        test.assertTrue(!tryColumn(brokenColumn), "Discontinuous water column qualified");
        var occupied = coast(test, 4, Blocks.STONE, 16, Blocks.STONE);
        set(occupied, X, SEA - 4, Z, Blocks.SEAGRASS);
        test.assertTrue(!tryColumn(occupied) && occupied.getBlockState(new BlockPos(X, SEA - 4, Z)).is(Blocks.SEAGRASS),
                "Feature replaced existing marine life");
        test.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "oyster_coast")
    public static void respectStructureOnEitherSideOfChunkBorder(GameTestHelper test) {
        for (int pieceX : new int[]{15, 16}) {
            var region = coast(test, 4, Blocks.SAND, 16, Blocks.STONE);
            var target = new BlockPos(15, SEA - 4, Z);
            set(region, 15, target.getY() - 1, Z, Blocks.GRAVEL);
            for (int y = target.getY(); y < SEA; y++) set(region, 15, y, Z, Blocks.WATER);
            set(region, 16, target.getY(), Z, Blocks.OAK_LOG);
            set(region, 31, SEA - 1, Z, Blocks.STONE);
            var marker = new BlockPos(pieceX, target.getY(), Z);
            var chunkPos = new ChunkPos(marker);
            var chunk = region.getChunk(chunkPos.x, chunkPos.z, ChunkStatus.EMPTY);
            var structure = region.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(BuiltinStructures.BURIED_TREASURE).value();
            var pieces = new PiecesContainer(List.of(new BuriedTreasurePieces.BuriedTreasurePiece(marker)));
            chunk.setStartForStructure(structure, new StructureStart(structure, chunkPos, 0, pieces));
            chunk.addReferenceForStructure(structure, chunkPos.toLong());
            test.assertTrue(!OysterClusterFeature.placeInColumn(region, 15, Z, RandomSource.create(42))
                    && region.getBlockState(target).is(Blocks.WATER), "Structure piece at " + marker + " was used");
            chunk.setAllReferences(java.util.Map.of());
            test.assertTrue(OysterClusterFeature.placeInColumn(region, 15, Z, RandomSource.create(42)),
                    "This chunk-border site should otherwise be eligible");
        }
        test.succeed();
    }
}
