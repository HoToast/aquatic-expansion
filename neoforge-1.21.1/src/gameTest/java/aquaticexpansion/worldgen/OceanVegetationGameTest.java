package aquaticexpansion.worldgen;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OceanVegetationGameTest {
    @GameTest(template = "sea_platinum_test", batch = "pelagic_worldgen")
    public static void kelpInPelagicLayers(GameTestHelper helper) {
        var level = helper.getLevel();
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        var sampler = level.getChunkSource().randomState().sampler();
        var upper = registry.getHolderOrThrow(PelagicBiomes.PELAGIC_OCEAN);
        var lower = registry.getHolderOrThrow(PelagicBiomes.MIDNIGHT_ZONE);
        var deepOcean = registry.getHolderOrThrow(Biomes.DEEP_OCEAN);
        var kelp = new ConfiguredFeature<>(Feature.KELP, NoneFeatureConfiguration.INSTANCE);
        for (int root : new int[]{-17, -16, -1, 0}) {
            var chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, level, registry, null);
            chunk.fillBiomesFromNoise((x, y, z, climate) -> x < 2 ? (y < 0 ? lower : upper) : deepOcean, sampler);
            chunk.setPersistedStatus(ChunkStatus.BIOMES);
            var region = TestSupport.worldGenRegion(level, chunk);
            // Fill both sides of the quart boundary before the feature primes the heightmap.
            for (int x = 7; x <= 8; x++) {
                var base = new BlockPos(x, root, 8);
                chunk.setBlockState(base.below(), Blocks.DEEPSLATE.defaultBlockState(), false);
                for (int y = root; y <= 12; y++) {
                    chunk.setBlockState(base.atY(y), Blocks.WATER.defaultBlockState(), false);
                }
            }
            for (int x = 7; x <= 8; x++) {
                var base = new BlockPos(x, root, 8);
                boolean allowed = x == 7 ? root >= -16 : root >= 0;
                // Vanilla counts its fallback tip attempt even if the region rejects the write.
                kelp.place(region, level.getChunkSource().getGenerator(), RandomSource.create(42), base.atY(20));
                int tips = 0;
                int stems = 0;
                for (int y = root; y <= 12; y++) {
                    var state = chunk.getBlockState(base.atY(y));
                    if (state.is(Blocks.KELP)) tips++;
                    if (state.is(Blocks.KELP_PLANT)) stems++;
                }
                helper.assertTrue(allowed ? tips == 1 && stems >= 1
                        && chunk.getBlockState(base).is(Blocks.KELP_PLANT) : tips == 0 && stems == 0,
                        "Unexpected kelp blocks at " + base);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "sea_platinum_test", batch = "pelagic_worldgen")
    public static void plantsAtTheWaterline(GameTestHelper helper) {
        var level = helper.getLevel();
        var generator = level.getChunkSource().getGenerator();
        var shortGrass = new ConfiguredFeature<>(Feature.SEAGRASS, new ProbabilityFeatureConfiguration(0));
        var tallGrass = new ConfiguredFeature<>(Feature.SEAGRASS, new ProbabilityFeatureConfiguration(1));
        var kelp = new ConfiguredFeature<>(Feature.KELP, NoneFeatureConfiguration.INSTANCE);
        var simpleGrass = new ConfiguredFeature<>(Feature.SIMPLE_BLOCK,
                new SimpleBlockConfiguration(BlockStateProvider.simple(Blocks.SEAGRASS)));
        for (int root : new int[]{-1, 0}) {
            for (ConfiguredFeature<?, ?> feature : List.of(shortGrass, tallGrass, kelp, simpleGrass)) {
                var chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, level,
                        level.registryAccess().registryOrThrow(Registries.BIOME), null);
                var biome = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                        .getHolderOrThrow(net.minecraft.world.level.biome.Biomes.OCEAN);
                chunk.fillBiomesFromNoise((x, y, z, climate) -> biome, level.getChunkSource().randomState().sampler());
                chunk.setPersistedStatus(ChunkStatus.BIOMES);
                var region = TestSupport.worldGenRegion(level, chunk);
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        chunk.setBlockState(new BlockPos(x, root - 1, z), Blocks.DEEPSLATE.defaultBlockState(), false);
                        for (int y = root; y <= 12; y++)
                            chunk.setBlockState(new BlockPos(x, y, z), Blocks.WATER.defaultBlockState(), false);
                    }
                }
                var random = RandomSource.create(42);
                // The ocean features receive a positive origin but resolve their own final substrate.
                var origin = new BlockPos(8, feature == simpleGrass ? root : 20, 8);
                feature.place(region, generator, random, origin);
                int stems = 0, tips = 0;
                for (BlockPos pos : BlockPos.betweenClosed(0, root, 0, 15, 12, 15)) {
                    var state = chunk.getBlockState(pos);
                    if (!state.is(Blocks.WATER)) {
                        helper.assertTrue(root == 0, "Generated partial plant at " + pos);
                        if (state.is(Blocks.KELP)) tips++;
                        else stems++;
                    }
                }
                if (root == 0) {
                    if (feature == kelp) helper.assertTrue(tips == 1 && stems >= 1, "Incomplete kelp at Y=0");
                    else helper.assertTrue(stems == (feature == tallGrass ? 2 : 1), "Incomplete grass at Y=0");
                }
            }
        }
        var pos = helper.absolutePos(BlockPos.ZERO).atY(-12);
        var before = new BlockState[]{level.getBlockState(pos.below()), level.getBlockState(pos), level.getBlockState(pos.above())};
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        try {
            level.setBlock(pos.below(), Blocks.DEEPSLATE.defaultBlockState(), 2);
            level.setBlock(pos.above(), Blocks.WATER.defaultBlockState(), 2);
            for (var item : List.of(Items.KELP, Items.SEAGRASS)) {
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                var stack = new ItemStack(item);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
                stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
                helper.assertTrue(level.getBlockState(pos).is(item == Items.KELP ? Blocks.KELP : Blocks.SEAGRASS),
                        "Player could not plant " + item + " below zero");
            }
            ((SeagrassBlock) Blocks.SEAGRASS).performBonemeal(level, level.random, pos, level.getBlockState(pos));
            helper.assertTrue(level.getBlockState(pos).is(Blocks.TALL_SEAGRASS)
                    && level.getBlockState(pos.above()).is(Blocks.TALL_SEAGRASS), "Manual tall seagrass failed");
        } finally {
            for (int i = 0; i < before.length; i++) level.setBlock(pos.offset(0, i - 1, 0), before[i], 2);
        }
        helper.succeed();
    }
}
