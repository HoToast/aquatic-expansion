package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.block.OysterClusterBlock;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OysterClusterTest {
    private static final String TEMPLATE = "sea_urchin_contact";
    private static final BlockPos BASE = new BlockPos(4, 3, 4);

    private static void click(Player player, ItemStack stack, BlockPos support, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(support).relative(face, 0.5), face, support, false);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    @GameTest(template = TEMPLATE)
    public static void attachAndEat(GameTestHelper test) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.getFoodData().setFoodLevel(5);
        var level = test.getLevel();
        var support = test.absolutePos(BASE);
        var block = ModBlocks.OYSTER_CLUSTER.get();
        var raw = ModItems.RAW_OYSTER.get();
        test.assertTrue(block.asItem() == raw && raw.getDescriptionId().equals("item.aquatic_expansion.raw_oyster"),
                "The block and the named food must share one placeable item");
        for (var base : List.of(Blocks.STONE, Blocks.OAK_LOG, Blocks.STRIPPED_BIRCH_LOG)) {
            level.setBlockAndUpdate(support, base.defaultBlockState());
            for (var face : Direction.values()) for (boolean wet : List.of(false, true)) {
                var target = support.relative(face);
                level.setBlockAndUpdate(target, (wet ? Blocks.WATER : Blocks.AIR).defaultBlockState());
                var stack = new ItemStack(raw, 2);
                click(player, stack, support, face);
                var placed = level.getBlockState(target);
                if (face == Direction.DOWN) {
                    test.assertTrue(!placed.is(block) && stack.getCount() == 2, "Oysters cannot hang from the underside");
                    player.stopUsingItem();
                } else {
                    test.assertTrue(placed.is(block) && placed.getValue(OysterClusterBlock.FACING) == face
                            && placed.getValue(OysterClusterBlock.OYSTERS) == 1 && placed.getValue(OysterClusterBlock.WATERLOGGED) == wet
                            && stack.getCount() == 1 && !player.isUsingItem(), "Incorrect placement or unintended eating on " + face);
                }
                level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
            }
        }
        for (var invalid : List.of(Blocks.SAND, Blocks.GRAVEL, Blocks.DIRT, Blocks.CLAY, Blocks.MUD, Blocks.BEDROCK, Blocks.OAK_PLANKS)) {
            level.setBlockAndUpdate(support, invalid.defaultBlockState());
            var stack = new ItemStack(raw, 2);
            click(player, stack, support, Direction.UP);
            test.assertTrue(!level.getBlockState(support.above()).is(block) && player.isUsingItem() && stack.getCount() == 2,
                    "An invalid base should allow a hungry player to eat: " + invalid);
            player.stopUsingItem();
        }
        for (var item : List.of(raw, ModItems.COOKED_OYSTER.get())) {
            var food = player.getFoodData();
            food.setFoodLevel(5);
            food.setSaturation(0);
            var stack = new ItemStack(item, 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            test.assertTrue(stack.use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(), "Eating did not start");
            stack.finishUsingItem(level, player);
            player.stopUsingItem();
            test.assertTrue(stack.getCount() == 1 && food.getFoodLevel() == (item == raw ? 7 : 9)
                    && Math.abs(food.getSaturationLevel() - (item == raw ? 0.4F : 4F)) < 0.0001F
                    && player.getActiveEffects().isEmpty(), "Wrong oyster food values or effects");
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void growOnlyInPlaceAndInWater(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(BASE);
        var block = ModBlocks.OYSTER_CLUSTER.get();
        var random = RandomSource.create(42);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            level.setBlockAndUpdate(pos.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.offset(x, 0, z), Blocks.WATER.defaultBlockState());
        }
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(OysterClusterBlock.WATERLOGGED, true));
        int last = 1;
        for (int i = 0; i < 256; i++) {
            var state = level.getBlockState(pos);
            state.randomTick(level, pos, random);
            int count = level.getBlockState(pos).getValue(OysterClusterBlock.OYSTERS);
            test.assertTrue(count == last || count == last + 1, "Each growth must add only one oyster");
            last = count;
            if (count == 3) {
                var wet = level.getBlockState(pos);
                test.assertTrue(block.pickupBlock(null, level, pos, wet).is(Items.WATER_BUCKET), "Cannot drain oyster cluster");
                var dry = level.getBlockState(pos);
                for (int tick = 0; tick < 100; tick++) dry.randomTick(level, pos, random);
                test.assertTrue(level.getBlockState(pos) == dry && !dry.isRandomlyTicking() && dry.getValue(OysterClusterBlock.OYSTERS) == 3,
                        "Dry cluster must retain its count");
                test.assertTrue(block.placeLiquid(level, pos, dry, Fluids.WATER.getSource(false)), "Cannot re-immerse three oysters");
            }
        }
        test.assertTrue(last == 4 && !level.getBlockState(pos).isRandomlyTicking()
                && !(level.getBlockState(pos).getBlock() instanceof BonemealableBlock), "Mature cluster should stop growing");
        for (var p : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 0, 2))) {
            if (!p.equals(pos)) test.assertTrue(level.getBlockState(p).is(Blocks.WATER), "Spread into adjacent water at " + p);
        }
        test.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void harvestAndDetach(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(BASE);
        var player = FakePlayerFactory.getMinecraft(level);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        var raw = ModItems.RAW_OYSTER.get();
        var block = ModBlocks.OYSTER_CLUSTER.get();
        var silk = new ItemStack(Items.DIAMOND_PICKAXE);
        silk.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.SILK_TOUCH), 1);
        for (int count = 1; count <= 4; count++) {
            var state = block.defaultBlockState().setValue(OysterClusterBlock.OYSTERS, count)
                    .setValue(OysterClusterBlock.FACING, Direction.NORTH).setValue(OysterClusterBlock.WATERLOGGED, true);
            for (int action = 0; action < 3; action++) {
                level.setBlockAndUpdate(pos.south(), Blocks.OAK_LOG.defaultBlockState());
                level.setBlockAndUpdate(pos, state);
                if (action == 2) level.setBlockAndUpdate(pos.south(), Blocks.DIRT.defaultBlockState());
                else {
                    player.setItemInHand(InteractionHand.MAIN_HAND, action == 0 ? ItemStack.EMPTY : silk);
                    test.assertTrue(player.gameMode.destroyBlock(pos), "Survival harvest failed");
                }
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5));
                test.assertTrue(drops.stream().allMatch(e -> e.getItem().is(raw))
                                && drops.stream().mapToInt(e -> e.getItem().getCount()).sum() == count
                                && level.getBlockState(pos).is(Blocks.WATER), "Wrong drops or lost fluid for " + count + " oysters");
                var harvested = drops.get(0).getItem().copy();
                drops.forEach(ItemEntity::discard);
                level.setBlockAndUpdate(pos.south(), Blocks.STONE.defaultBlockState());
                click(player, harvested, pos.south(), Direction.NORTH);
                test.assertTrue(level.getBlockState(pos).getValue(OysterClusterBlock.OYSTERS) == 1, "Harvest must replant a single oyster");
                level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
            }
        }
        var rule = level.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS);
        boolean saved = rule.get();
        try {
            rule.set(false, level.getServer());
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(OysterClusterBlock.OYSTERS, 4));
            level.removeBlock(pos.below(), false);
            test.assertTrue(level.getBlockState(pos).isAir() && level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).isEmpty(),
                    "Detachment must obey doTileDrops");
        } finally { rule.set(saved, level.getServer()); }
        test.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 640)
    public static void cookInAllThreeStations(GameTestHelper test) {
        var raw = ModItems.RAW_OYSTER.get();
        var cooked = ModItems.COOKED_OYSTER.get();
        var furnacePos = new BlockPos(2, 2, 3);
        var smokerPos = new BlockPos(5, 2, 3);
        var firePos = new BlockPos(9, 2, 4);
        test.setBlock(furnacePos, Blocks.FURNACE);
        test.setBlock(smokerPos, Blocks.SMOKER);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            test.setBlock(firePos.offset(x, -1, z), Blocks.STONE);
            test.setBlock(firePos.offset(x, 0, z), Math.abs(x) == 2 || Math.abs(z) == 2 ? Blocks.GLASS : Blocks.AIR);
        }
        test.setBlock(firePos, Blocks.CAMPFIRE);
        for (var p : List.of(furnacePos, smokerPos)) {
            var oven = (AbstractFurnaceBlockEntity) test.getBlockEntity(p);
            oven.setItem(0, new ItemStack(raw));
            oven.setItem(1, new ItemStack(Items.COAL));
        }
        var campfire = (CampfireBlockEntity) test.getBlockEntity(firePos);
        var stack = new ItemStack(raw);
        var recipe = campfire.getCookableRecipe(stack).orElseThrow();
        test.assertTrue(recipe.value().getCookingTime() == 600 && campfire.placeFood(null, stack, recipe.value().getCookingTime()), "Campfire rejected raw oyster");
        test.runAtTickTime(605, () -> {
            for (var p : List.of(furnacePos, smokerPos)) {
                var oven = (AbstractFurnaceBlockEntity) test.getBlockEntity(p);
                test.assertTrue(oven.getItem(0).isEmpty() && oven.getItem(2).is(cooked) && oven.getItem(2).getCount() == 1, "Wrong oven output");
            }
            int count = test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(test.absolutePos(firePos)).inflate(2))
                    .stream().map(ItemEntity::getItem).filter(s -> s.is(cooked)).mapToInt(ItemStack::getCount).sum();
            test.assertTrue(count == 1, "Campfire must yield one cooked oyster");
            test.succeed();
        });
    }
}
