package aquaticexpansion.worldgen;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.block.NavalMineBlock;
import aquaticexpansion.gametest.TestBiomes;
import aquaticexpansion.registry.ModBlocks;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AbandonedMinefieldGameTests {
    private static final String TEMPLATE = "abandoned_minefield_test";
    private static final String BATCH = "abandoned_minefield";
    private static final int SIDE = 22;

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void minefieldRegistersWithMidnightPlacementAndSpacing(GameTestHelper test) {
        var registries = test.getLevel().registryAccess();
        var structures = registries.registryOrThrow(Registries.STRUCTURE);
        var structure = structures.get(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "abandoned_minefield"));
        test.assertTrue(structure instanceof AbandonedMinefieldStructure
                && structure.step() == GenerationStep.Decoration.TOP_LAYER_MODIFICATION, "Missing minefield structure or generation step");
        var habitats = registries.registryOrThrow(Registries.BIOME);
        test.assertTrue(structure.biomes().contains(habitats.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE))
                && !structure.biomes().contains(habitats.getHolderOrThrow(PelagicBiomes.PELAGIC_OCEAN))
                && !structure.biomes().contains(habitats.getHolderOrThrow(Biomes.DEEP_OCEAN)),
                "Minefield biome tag accepted the upper or ordinary ocean");
        var set = registries.registryOrThrow(Registries.STRUCTURE_SET)
                .get(ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "abandoned_minefields"));
        test.assertTrue(set.placement() instanceof RandomSpreadStructurePlacement spread
                        && spread.spacing() == 24 && spread.separation() == 8
                        && RandomSpreadStructurePlacement.CODEC.encodeStart(JsonOps.INSTANCE, spread)
                                .result().orElseThrow().getAsJsonObject().get("frequency").getAsFloat() == 0.5F,
                "Invalid minefield structure-set placement parameters");
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void minefieldClustersAreSeededIrregularAndBounded(GameTestHelper test) {
        var signatures = new HashSet<List<AbandonedMinefieldPiece.Anchor>>();
        for (int seed = 0; seed < 16; seed++) {
            var rng = RandomSource.create(seed);
            var pool = new ObjectArrayList<AbandonedMinefieldPiece.Anchor>();
            for (int x = 0; x < SIDE; x++) {
                for (int z = 0; z < SIDE; z++) {
                    int bed = (x / 3 + z / 4) % 4;
                    pool.add(new AbandonedMinefieldPiece.Anchor(new BlockPos(x, bed, z), rng.nextIntBetweenInclusive(4, 8)));
                }
            }
            Util.shuffle(pool, rng);
            int count = seed % 2 == 0 ? 8 : 20;
            var layout = AbandonedMinefieldPiece.arrange(pool, count, RandomSource.create(seed * 13L));
            var repeated = AbandonedMinefieldPiece.arrange(pool, count, RandomSource.create(seed * 13L));
            test.assertTrue(layout.size() == count && layout.equals(repeated), "Seeded layout or count mismatch at seed " + seed);
            var positions = layout.stream().map(anchor -> anchor.bed().above(anchor.length() + 1)).toList();
            assertDistances(test, positions);
            signatures.add(layout);
        }
        test.assertTrue(signatures.size() == 16, "Different seeds produced identical layouts");
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void minefieldKeepsEcologyAndUsesWorkingAnchoredMines(GameTestHelper test) {
        var level = test.getLevel();
        Fixture fixture = prepare(test, SIDE * SIDE);
        BlockPos spongePos = fixture.bed(4, 4).above();
        BlockPos wormPos = fixture.bed(16, 10).above();
        BlockPos fanPos = fixture.bed(10, 12).above();
        var sponge = ModBlocks.DEEP_SEA_SPONGE_CLUSTER.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        var worm = ModBlocks.OSEDAX_CLUSTER.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        var fan = ModBlocks.RED_DEEP_SEA_FAN.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        level.setBlock(spongePos, sponge, Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(wormPos, worm, Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(fanPos, fan, Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(fanPos.above(), fan.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), Block.UPDATE_KNOWN_SHAPE);
        var rock = fixture.bed(5, 7).above(3);
        level.setBlock(rock, Blocks.STONE.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
        List<Runnable> undo = new ArrayList<>();
        var piece = new AbandonedMinefieldPiece(fixture.box(), new ChunkPos(fixture.box().getCenter()), 93L, 14);
        try {
            TestBiomes.setRegion(level, fixture.min(), fixture.max(), PelagicBiomes.MIDNIGHT_ZONE, undo);
            test.assertTrue(piece.place(level, fixture.seaY()), "The sloped tagged tank should permit a minefield");
            var initial = mines(test, fixture);
            test.assertTrue(piece.place(level, fixture.seaY()) && initial.equals(mines(test, fixture)),
                    "Replaying placement generated duplicate mines");
            test.assertTrue(initial.size() == 14 && initial.keySet().stream().map(ChunkPos::new).distinct().count() >= 2,
                    "Expected 14 anchored mines crossing a chunk border");
            assertDistances(test, new ArrayList<>(initial.keySet()));
            for (var entry : initial.entrySet()) {
                BlockPos pos = entry.getKey();
                int length = entry.getValue();
                test.assertTrue(length >= 4 && length <= 8, "Bad length at " + pos + ": " + length);
                for (int i = 1; i <= length; i++) {
                    var chain = level.getBlockState(pos.below(i));
                    test.assertTrue(chain.getValue(ChainBlock.AXIS) == Direction.Axis.Y && chain.getValue(ChainBlock.WATERLOGGED),
                            "Invalid chain properties at " + pos.below(i));
                }
                BlockPos bed = pos.below(length + 1);
                test.assertTrue(level.getBlockState(bed).isFaceSturdy(level, bed, Direction.UP), "Floating chain at " + pos);
                test.assertTrue(AbandonedMinefieldPiece.floorBelowMine(level.getChunk(pos), pos.getX(), pos.getZ(),
                        level.getChunk(pos).getHeight(Heightmap.Types.OCEAN_FLOOR, pos.getX(), pos.getZ()))
                        == bed.getY(), "The sediment pass saw the chain as terrain");
            }
            test.assertTrue(level.getBlockState(spongePos).equals(sponge) && level.getBlockState(wormPos).equals(worm)
                            && level.getBlockState(fanPos).equals(fan) && level.getBlockState(fanPos.above()).is(fan.getBlock()),
                    "The layout replaced existing deep-sea decorations");
            test.assertTrue(level.getBlockState(rock).is(Blocks.STONE), "A suspended obstacle was removed");
            test.runAfterDelay(30, () -> {
                test.assertTrue(initial.equals(mines(test, fixture)), "A placed mine left its anchor");
                for (var pos : initial.keySet()) {
                    var mine = level.getBlockState(pos);
                    test.assertTrue(mine.getValue(NavalMineBlock.MODE) == NavalMineBlock.Mode.ANCHORED
                            && !mine.getValue(NavalMineBlock.LIT), "Mine armed during generation at " + pos);
                }
                var position = initial.keySet().iterator().next();
                var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "minefield_qa"));
                player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                player.gameMode.destroyBlock(position);
                test.assertTrue(level.getBlockState(position).getValue(NavalMineBlock.MODE) == NavalMineBlock.Mode.WARNING,
                        "A generated mine did not arm when mined");
                test.succeed();
            });
        } finally {
            undo.forEach(Runnable::run);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void minefieldAbandonsWrongBiomeAndTooFewColumns(GameTestHelper test) {
        var level = test.getLevel();
        Fixture fixture = prepare(test, SIDE * SIDE);
        List<Runnable> undo = new ArrayList<>();
        try {
            TestBiomes.setRegion(level, fixture.min(), fixture.max(), Biomes.DEEP_OCEAN, undo);
            var piece = new AbandonedMinefieldPiece(fixture.box(), new ChunkPos(fixture.box().getCenter()), 9L, 16);
            test.assertTrue(!piece.place(level, fixture.seaY()) && mines(test, fixture).isEmpty(),
                    "A minefield placed mines in an untagged deep ocean");
        } finally {
            undo.forEach(Runnable::run);
        }

        prepare(test, 7);
        undo.clear();
        try {
            TestBiomes.setRegion(level, fixture.min(), fixture.max(), PelagicBiomes.MIDNIGHT_ZONE, undo);
            var piece = new AbandonedMinefieldPiece(fixture.box(), new ChunkPos(fixture.box().getCenter()), 9L, 16);
            test.assertTrue(!piece.place(level, fixture.seaY()) && mines(test, fixture).isEmpty(),
                    "A site with seven clear columns left a partial layout");
            test.succeed();
        } finally {
            undo.forEach(Runnable::run);
        }
    }

    private static Fixture prepare(GameTestHelper test, int openColumns) {
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(2, 2, 2));
        int left = origin.getX() + Math.floorMod(5 - origin.getX(), 16);
        // Keep the fixture above the GameTest enclosure, whose ceiling would count as ocean floor.
        var tank = new Fixture(new BlockPos(left, level.getMaxBuildHeight() - 20, origin.getZ()));
        for (int x = 0; x < SIDE; x++) {
            for (int z = 0; z < SIDE; z++) {
                var bed = tank.bed(x, z);
                level.setBlock(bed, Blocks.DEEPSLATE.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
                var fill = x * SIDE + z < openColumns ? Blocks.WATER : Blocks.STONE;
                for (int y = bed.getY() + 1; y < level.getMaxBuildHeight(); y++) {
                    var block = y < tank.seaY() ? fill : Blocks.AIR;
                    level.setBlock(bed.atY(y), block.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        return tank;
    }

    private static Map<BlockPos, Integer> mines(GameTestHelper test, Fixture fixture) {
        Map<BlockPos, Integer> result = new TreeMap<>();
        var level = test.getLevel();
        for (BlockPos cursor : BlockPos.betweenClosed(fixture.min(), fixture.max())) {
            if (level.getBlockState(cursor).is(ModBlocks.NAVAL_MINE.get())) {
                int chain = 0;
                while (level.getBlockState(cursor.below(chain + 1)).is(Blocks.CHAIN)) chain++;
                result.put(cursor.immutable(), chain);
            }
        }
        return result;
    }

    private static void assertDistances(GameTestHelper test, List<BlockPos> positions) {
        for (BlockPos pos : positions) {
            int nearest = Integer.MAX_VALUE;
            for (BlockPos other : positions) {
                if (other.equals(pos)) continue;
                int dx = pos.getX() - other.getX();
                int dz = pos.getZ() - other.getZ();
                nearest = Math.min(nearest, dx * dx + dz * dz);
            }
            test.assertTrue(nearest >= 9 && nearest <= 25, "Nearest mine outside horizontal 3–5 blocks at " + pos);
        }
    }

    private record Fixture(BlockPos min) {
        BlockPos bed(int x, int z) {
            return min.offset(x, (x / 4 + z / 5) % 4, z);
        }

        int seaY() {
            return min.getY() + 15;
        }

        BlockPos max() {
            return min.offset(SIDE - 1, 14, SIDE - 1);
        }

        BoundingBox box() {
            return BoundingBox.fromCorners(min, max());
        }
    }
}
