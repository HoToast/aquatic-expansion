package aquaticexpansion.gametest;

import aquaticexpansion.gametest.TestSupport;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DeepSeaDecorationGameTests {
    private static final String TEMPLATE = "sea_platinum_test";
    private static final BlockPos BASE = new BlockPos(2, 2, 2);

    private record Fan(Block live, Block dead) {}

    private static List<Fan> fans() {
        return List.of(new Fan(ModBlocks.RED_DEEP_SEA_FAN.get(), ModBlocks.DEAD_RED_DEEP_SEA_FAN.get()),
                new Fan(ModBlocks.ORANGE_DEEP_SEA_FAN.get(), ModBlocks.DEAD_ORANGE_DEEP_SEA_FAN.get()),
                new Fan(ModBlocks.MAGENTA_DEEP_SEA_FAN.get(), ModBlocks.DEAD_MAGENTA_DEEP_SEA_FAN.get()),
                new Fan(ModBlocks.YELLOW_DEEP_SEA_FAN.get(), ModBlocks.DEAD_YELLOW_DEEP_SEA_FAN.get()));
    }

    @GameTest(template = TEMPLATE)
    public static void seaFansWitherInPlaceWhenEitherHalfIsDrained(GameTestHelper test) {
        FakePlayer player = FakePlayerFactory.getMinecraft(test.getLevel());
        for (Fan fan : fans()) {
            prepare(test, false, false);
            test.assertTrue(!place(test, player, fan.live()), "Live fan must not be placeable in air");
            prepare(test, true, false);
            test.assertTrue(!place(test, player, fan.live()), "Live fan requires water in the upper half");
            prepare(test, false, true);
            test.assertTrue(!place(test, player, fan.live()), "Live fan requires water in the lower half");
            for (BlockPos relative : List.of(BASE, BASE.above())) {
                prepare(test, true, true);
                test.assertTrue(place(test, player, fan.live()), "Live fan must be placeable underwater");
                assertPair(test, fan.live());
                test.assertTrue(drain(test, relative).is(Items.WATER_BUCKET), "Bucket must drain the selected half");
                assertPair(test, fan.dead());
                test.assertTrue(!wet(test, relative) && wet(test, relative.equals(BASE) ? BASE.above() : BASE),
                        "Conversion must preserve the other half's water");
                test.assertTrue(drops(test).isEmpty(), "Withering must not drop an item");

                prepare(test, true, true);
                test.assertTrue(place(test, player, fan.live()), "Failed to place live fan for state update");
                var dry = test.getBlockState(relative).setValue(BlockStateProperties.WATERLOGGED, false);
                test.setBlock(relative, dry);
                assertPair(test, fan.dead());
                test.assertTrue(drops(test).isEmpty(), "A dry state update must not spawn loot");
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void seaFanHarvestPaysOnceFromEitherHalf(GameTestHelper test) {
        FakePlayer player = FakePlayerFactory.getMinecraft(test.getLevel());
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        for (Fan fan : fans()) {
            for (BlockPos relative : List.of(BASE, BASE.above())) {
                var silk = new ItemStack(Items.DIAMOND_PICKAXE);
                silk.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.SILK_TOUCH), 1);
                for (ItemStack tool : List.of(new ItemStack(Items.IRON_PICKAXE), silk)) {
                    prepare(test, true, true);
                    test.assertTrue(place(test, player, fan.live()), "Failed to place live fan");
                    breakBlock(test, player, relative, tool);
                    assertDrop(test, fan.dead());
                    test.assertTrue(wet(test, BASE) && wet(test, BASE.above()), "Breaking must preserve both water sources");
                    assertRemoved(test);
                }
                for (boolean wet : new boolean[]{false, true}) {
                    prepare(test, wet, wet);
                    test.assertTrue(place(test, player, fan.dead()), "Failed to place dead fan");
                    assertPair(test, fan.dead());
                    breakBlock(test, player, relative, ItemStack.EMPTY);
                    assertDrop(test, fan.dead());
                    assertRemoved(test);
                }
                player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
                try {
                    prepare(test, true, true);
                    test.assertTrue(place(test, player, fan.live()), "Failed to place creative fan");
                    breakBlock(test, player, relative, ItemStack.EMPTY);
                    assertRemoved(test);
                    test.assertTrue(drops(test).isEmpty(), "Creative mode must not drop any fan");
                } finally {
                    player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
                }
            }
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void spongeAndOsedaxUseDifferentDryingRules(GameTestHelper test) {
        FakePlayer player = FakePlayerFactory.getMinecraft(test.getLevel());
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        Block sponge = ModBlocks.DEEP_SEA_SPONGE_CLUSTER.get();
        Block worm = ModBlocks.OSEDAX_CLUSTER.get();
        prepare(test, false, false);
        test.assertTrue(!place(test, player, worm), "Osedax must not be placed in air");
        test.assertTrue(place(test, player, sponge) && !wet(test, BASE), "Sponge must be placeable dry");
        test.assertTrue(test.getLevel().getBlockEntity(test.absolutePos(BASE)) == null, "Sponge needs no block entity");
        breakBlock(test, player, BASE, ItemStack.EMPTY);
        assertDrop(test, sponge);

        prepare(test, true, true);
        test.assertTrue(place(test, player, sponge) && wet(test, BASE) && wet(test, BASE.above()),
                "Waterlogged sponge must leave nearby water alone");
        test.assertTrue(drain(test, BASE).is(Items.WATER_BUCKET), "Failed to drain sponge");
        test.assertBlockPresent(sponge, BASE);
        test.assertTrue(!wet(test, BASE) && wet(test, BASE.above()) && drops(test).isEmpty(),
                "Sponge must continue to exist after draining");

        prepare(test, true, false);
        test.assertTrue(place(test, player, worm) && wet(test, BASE), "Failed to place waterlogged Osedax");
        test.assertTrue(drain(test, BASE).is(Items.WATER_BUCKET), "Failed to drain Osedax");
        test.assertBlockPresent(Blocks.AIR, BASE);
        test.assertTrue(drops(test).isEmpty(), "Osedax must not drop anything when drained");

        prepare(test, true, false);
        test.assertTrue(place(test, player, worm), "Failed to place Osedax for a dry state update");
        test.setBlock(BASE, test.getBlockState(BASE).setValue(BlockStateProperties.WATERLOGGED, false));
        test.assertBlockPresent(Blocks.AIR, BASE);
        test.assertTrue(drops(test).isEmpty(), "Osedax must vanish without drops when its water state changes");

        prepare(test, true, false);
        test.assertTrue(place(test, player, worm), "Failed to place Osedax for harvest");
        breakBlock(test, player, BASE, ItemStack.EMPTY);
        assertDrop(test, worm);
        test.assertTrue(wet(test, BASE), "Breaking must leave the water source");
        test.succeed();
    }

    private static void prepare(GameTestHelper test, boolean lowerWet, boolean upperWet) {
        test.setBlock(BASE.below(), Blocks.STONE);
        test.setBlock(BASE, lowerWet ? Blocks.WATER : Blocks.AIR);
        test.setBlock(BASE.above(), upperWet ? Blocks.WATER : Blocks.AIR);
    }

    private static boolean place(GameTestHelper test, FakePlayer player, Block block) {
        var support = test.absolutePos(BASE.below());
        var stack = new ItemStack(block);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, .5, 0), Direction.UP, support, false);
        return stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
    }

    private static void breakBlock(GameTestHelper test, FakePlayer player, BlockPos relative, ItemStack tool) {
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        test.assertTrue(player.gameMode.destroyBlock(test.absolutePos(relative)), "Player must be able to break the decoration");
    }

    private static ItemStack drain(GameTestHelper test, BlockPos relative) {
        var state = test.getBlockState(relative);
        return ((SimpleWaterloggedBlock) state.getBlock()).pickupBlock(null, test.getLevel(), test.absolutePos(relative), state);
    }

    private static boolean wet(GameTestHelper test, BlockPos relative) {
        return test.getLevel().getFluidState(test.absolutePos(relative)).is(Fluids.WATER);
    }

    private static void assertPair(GameTestHelper test, Block block) {
        test.assertBlockPresent(block, BASE);
        test.assertBlockPresent(block, BASE.above());
        test.assertTrue(test.getBlockState(BASE).getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                && test.getBlockState(BASE.above()).getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER,
                "Fan halves must use the correct model states");
    }

    private static void assertRemoved(GameTestHelper test) {
        for (BlockPos pos : List.of(BASE, BASE.above())) {
            var state = test.getBlockState(pos);
            test.assertTrue(state.isAir() || state.is(Blocks.WATER), "Breaking one half must remove the whole fan");
        }
    }

    private static void assertDrop(GameTestHelper test, Block expected) {
        var drops = drops(test);
        test.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(expected.asItem())
                && drops.get(0).getItem().getCount() == 1, "Expected exactly one " + expected);
        drops.forEach(Entity::discard);
    }

    private static List<ItemEntity> drops(GameTestHelper test) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(test.absolutePos(BASE)).inflate(1).expandTowards(0, 1, 0));
    }
}

