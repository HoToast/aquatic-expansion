package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModFeatures;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeaPlatinumWorldgenGameTests {
    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void loadedPlacementAndHeightDistribution(GameTestHelper helper) {
        var level = helper.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var placed = placedFeature(level);
        var oreStep = GenerationStep.Decoration.UNDERGROUND_ORES.ordinal();
        var oceans = Set.of(Biomes.OCEAN, Biomes.DEEP_OCEAN, Biomes.WARM_OCEAN, Biomes.LUKEWARM_OCEAN,
                Biomes.DEEP_LUKEWARM_OCEAN, Biomes.COLD_OCEAN, Biomes.DEEP_COLD_OCEAN, Biomes.FROZEN_OCEAN,
                Biomes.DEEP_FROZEN_OCEAN);
        for (Map.Entry<ResourceKey<Biome>, Biome> entry : biomes.entrySet()) {
            var steps = entry.getValue().getGenerationSettings().features();
            boolean hasOre = steps.size() > oreStep && steps.get(oreStep).stream().anyMatch(placed::equals);
            helper.assertTrue(hasOre == oceans.contains(entry.getKey()), "Unexpected biome placement: " + entry.getKey());
        }
        helper.assertTrue(placed.value().feature().value().feature() == ModFeatures.SEA_PLATINUM_ORE.get(),
                "Placed feature must point to the registered sea platinum generator");
        var context = new PlacementContext(level, level.getChunkSource().getGenerator(), Optional.of(placed.value()));
        var random = RandomSource.create(98120);
        var modifiers = placed.value().placement();
        var origin = new BlockPos(0, 0, 0);
        helper.assertTrue(modifiers.get(0).getPositions(context, random, origin).count() == 6,
                "Count modifier must emit six attempts");

        int[] samples = new int[87];
        for (int attempt = 0; attempt < 20_000; attempt++) {
            int y = modifiers.get(2).getPositions(context, random, origin).findFirst().orElseThrow().getY();
            helper.assertTrue(y >= -54 && y <= 32, "Height provider produced out-of-range Y " + y);
            samples[y + 54]++;
        }
        int peak = 0;
        int shoulders = 0;
        int tails = 0;
        for (int y = -54; y <= 32; y++) {
            helper.assertTrue(samples[y + 54] > 0, "Height provider skipped Y " + y);
            if (Math.abs(y) <= 8) {
                peak += samples[y + 54];
            } else if (Math.abs(y) <= 16) {
                shoulders += samples[y + 54];
            } else {
                tails += samples[y + 54];
            }
        }
        helper.assertTrue(peak > 9_600 && peak < 10_400 && shoulders > 5_600 && shoulders < 6_400
                        && tails > 3_600 && tails < 4_400,
                "Height bands should receive approximately 50%, 30% and 20% of attempts");
        helper.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void veinSizeAndCandidateLimits(GameTestHelper helper) {
        var level = helper.getLevel();
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        var ocean = registry.getHolderOrThrow(Biomes.OCEAN);
        var plains = registry.getHolderOrThrow(Biomes.PLAINS);
        var placed = placedFeature(level);
        var configured = placed.value().feature().value();
        var generator = level.getChunkSource().getGenerator();
        var random = RandomSource.create(27401);

        for (int y : new int[]{-54, 0, 32}) {
            Block rock = y < 0 ? Blocks.DEEPSLATE : Blocks.STONE;
            Block ore = y < 0 ? ModBlocks.DEEPSLATE_SEA_PLATINUM_ORE.get() : ModBlocks.SEA_PLATINUM_ORE.get();
            for (int attempt = 0; attempt < 32; attempt++) {
                var fixture = new OreVolume(level, pos -> pos.getX() < 0 ? plains : ocean,
                        pos -> rock.defaultBlockState());
                boolean placedVein = configured.place(fixture.level(), generator, random, new BlockPos(0, y, 0));
                helper.assertTrue(placedVein && fixture.written.size() >= 2 && fixture.written.size() <= 7,
                        "Expected 2–7 replacements when rock is available");
                fixture.written.forEach((pos, state) -> helper.assertTrue(pos.getX() >= 0 && pos.getY() >= -54
                        && pos.getY() <= 32 && state.is(ore), "Out-of-range, non-ocean or wrong ore at " + pos));
            }
        }

        var solid = new OreVolume(level, pos -> ocean, pos -> Blocks.STONE.defaultBlockState());
        int[] sizes = new int[8];
        int total = 0;
        for (int i = 0; i < 4096; i++) {
            solid.written.clear();
            configured.place(solid.level(), generator, random, BlockPos.ZERO);
            int size = solid.written.size();
            helper.assertTrue(size >= 2 && size <= 7, "Unexpected vein size " + size);
            sizes[size]++;
            total += size;
        }
        double mean = total / 4096.0;
        helper.assertTrue(Math.abs(mean - 4.8) < 0.08 && sizes[2] > 0 && sizes[7] > 0,
                "Expected a 4.8 mean with both endpoints present, got " + mean);
        for (Block ore : List.of(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_IRON_ORE, ModBlocks.SEA_PLATINUM_ORE.get())) {
            var occupied = new OreVolume(level, pos -> ocean,
                    pos -> (pos.equals(BlockPos.ZERO) ? ore : Blocks.STONE).defaultBlockState());
            helper.assertTrue(!configured.place(occupied.level(), generator, random, BlockPos.ZERO)
                    && occupied.written.isEmpty(), "Existing ore must survive: " + ore);
        }

        var nonOcean = new OreVolume(level, pos -> plains, pos -> Blocks.STONE.defaultBlockState());
        helper.assertTrue(!configured.place(nonOcean.level(), generator, random, BlockPos.ZERO)
                && nonOcean.written.isEmpty(), "Plains must reject eligible rock");
        var pockets = new OreVolume(level, pos -> ocean, pos -> pos.equals(BlockPos.ZERO)
                ? Blocks.STONE.defaultBlockState() : Blocks.DIRT.defaultBlockState());
        helper.assertTrue(!configured.place(pockets.level(), generator, random, BlockPos.ZERO) && pockets.written.isEmpty(),
                "An isolated replaceable block does not form a two-block vein");
        for (ResourceKey<Level> dimension : List.of(Level.NETHER, Level.END)) {
            var other = level.getServer().getLevel(dimension);
            helper.assertTrue(other != null, "Missing test dimension " + dimension);
            var otherDimension = new OreVolume(other, pos -> ocean, pos -> Blocks.STONE.defaultBlockState());
            helper.assertTrue(!configured.place(otherDimension.level(), generator, random, BlockPos.ZERO)
                    && otherDimension.written.isEmpty(), "Feature must reject dimension " + dimension);
        }
        helper.succeed();
    }

    private static Holder<PlacedFeature> placedFeature(ServerLevel level) {
        return level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE)
                .getHolderOrThrow(ResourceKey.create(Registries.PLACED_FEATURE, SeaPlatinumGameTests.id("sea_platinum_ore")));
    }

    // A controlled rock volume exercises the registered feature's writes on either side of a biome boundary.
    private static final class OreVolume {
        private final Map<BlockPos, BlockState> written = new HashMap<>();
        private final WorldGenLevel level;

        OreVolume(ServerLevel dimension, Function<BlockPos, Holder<Biome>> biome, Function<BlockPos, BlockState> rock) {
            level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                    new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getLevel" -> dimension;
                        case "ensureCanWrite" -> true;
                        case "isOutsideBuildHeight" -> dimension.isOutsideBuildHeight((BlockPos) args[0]);
                        case "getBiome" -> biome.apply((BlockPos) args[0]);
                        case "getBlockState" -> written.getOrDefault(args[0], rock.apply((BlockPos) args[0]));
                        case "setBlock" -> {
                            written.put(((BlockPos) args[0]).immutable(), (BlockState) args[1]);
                            yield true;
                        }
                        default -> throw new UnsupportedOperationException(method.toString());
                    });
        }

        WorldGenLevel level() {
            return level;
        }
    }
}
