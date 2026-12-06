package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModBlocks;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NetFenceGameTests {
    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void netFencePlacementAndConnection(GameTestHelper test) {
        var level = test.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        BlockPos center = new BlockPos(2, 2, 2);
        BlockPos east = center.east();
        BlockPos north = center.north();

        var placedStack = place(test, player, center, 2);
        test.assertTrue(placedStack.getCount() == 1, "Survival placement must consume one net fence");
        var isolated = test.getBlockState(center);
        var outline = isolated.getShape(level, test.absolutePos(center)).bounds();
        var collision = isolated.getCollisionShape(level, test.absolutePos(center)).bounds();
        test.assertTrue(!isolated.getValue(FenceBlock.EAST) && !isolated.getValue(FenceBlock.NORTH)
                && outline.getXsize() == 0.75 && outline.maxY == 1.0 && collision.maxY == 1.5,
                "Isolated net must match its outline and retain fence-height collision");

        test.setBlock(east, Blocks.WATER);
        place(test, player, east, 2);
        place(test, player, north, 2);
        var corner = test.getBlockState(center);
        var adjacent = test.getBlockState(east);
        test.assertTrue(corner.getValue(FenceBlock.EAST) && corner.getValue(FenceBlock.NORTH)
                        && adjacent.getValue(FenceBlock.WEST) && test.getBlockState(north).getValue(FenceBlock.SOUTH),
                "Neighboring fences must join in both directions");
        test.assertTrue(adjacent.getValue(FenceBlock.WATERLOGGED) && adjacent.getFluidState().is(Fluids.WATER),
                "A net placed in a source block must be waterlogged");
        test.assertTrue(corner.getCollisionShape(level, test.absolutePos(center)).bounds().maxX == 1.0,
                "A connected net must extend its collision to the block edge");

        test.setBlock(north, Blocks.AIR);
        test.setBlock(east, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH));
        test.assertTrue(!test.getBlockState(center).getValue(FenceBlock.NORTH)
                        && test.getBlockState(center).getValue(FenceBlock.EAST),
                "Removing a neighbor must update the connection and vanilla gates must join normally");
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void netFenceStraightAndBranchedOutline(GameTestHelper test) {
        var level = test.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        BlockPos center = new BlockPos(2, 2, 2);
        BlockPos absolute = test.absolutePos(center);
        place(test, player, center, 2);
        for (Direction direction : List.of(Direction.EAST, Direction.NORTH)) {
            var first = center.relative(direction);
            var second = center.relative(direction.getOpposite());
            var branch = center.relative(direction.getClockWise());
            place(test, player, first, 2);
            place(test, player, second, 2);
            var straight = test.getBlockState(center);
            var outline = straight.getShape(level, absolute).bounds();
            var spanAxis = direction.getAxis();
            var thicknessAxis = direction.getClockWise().getAxis();
            test.assertTrue(outline.maxY == 15.0 / 16.0 && outline.max(spanAxis) - outline.min(spanAxis) == 1.0
                            && outline.max(thicknessAxis) - outline.min(thicknessAxis) == 1.0 / 16.0,
                    "A straight net must have a continuous thin outline with no post");
            test.assertTrue(straight.getCollisionShape(level, absolute).bounds().maxY == 1.5,
                    "A straight net must still stop entities like a fence");

            place(test, player, branch, 2);
            test.assertTrue(test.getBlockState(center).getShape(level, absolute).bounds().maxY == 1.0,
                    "A T junction must regain the post");
            test.setBlock(branch, Blocks.AIR);
            test.setBlock(first, Blocks.AIR);
            test.assertTrue(test.getBlockState(center).getShape(level, absolute).bounds().maxY == 1.0,
                    "An end must regain the post");
            test.setBlock(second, Blocks.AIR);
        }
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void netFenceToolsAndDrops(GameTestHelper test) {
        var level = test.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        player.setOnGround(true);
        BlockPos relative = new BlockPos(2, 2, 2);
        BlockPos pos = test.absolutePos(relative);
        place(test, player, relative, 2);
        var state = test.getBlockState(relative);

        var sword = new ItemStack(Items.IRON_SWORD);
        var shears = new ItemStack(Items.SHEARS);
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        pick.enchant(TestSupport.enchantment(test.getLevel(), Enchantments.SILK_TOUCH), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        float bare = state.getDestroyProgress(player, level, pos);
        for (var tool : List.of(sword, shears, pick, new ItemStack(Items.DIAMOND_AXE),
                new ItemStack(Items.DIAMOND_SHOVEL), new ItemStack(Items.DIAMOND_HOE))) {
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            float progress = state.getDestroyProgress(player, level, pos);
            float expected = tool == sword || tool == shears ? bare * 6.0F : bare;
            test.assertTrue(Math.abs(progress - expected) < 0.0001F, "Wrong break speed for " + tool.getItem());
        }
        for (var tool : List.of(ItemStack.EMPTY, sword, shears, pick)) {
            placeIfMissing(test, player, relative);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            test.assertTrue(player.gameMode.destroyBlock(pos), "Survival tools and hands must break the net");
            var drops = drops(test, pos);
            test.assertTrue(drops.size() == 1 && drops.get(0).getItem().is(ModItems.NET_FENCE.get())
                    && drops.get(0).getItem().getCount() == 1, "A survival net must drop exactly one of itself");
            drops.forEach(Entity::discard);
        }
        test.assertTrue(shears.getDamageValue() == 1 && sword.getDamageValue() == 2,
                "Shears and sword must retain their normal block-breaking durability costs");

        int survived = 0;
        for (int roll = 0; roll < 48; roll++) {
            var loot = state.getDrops(new LootParams.Builder(level)
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                    .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                    .withParameter(LootContextParams.EXPLOSION_RADIUS, 3.0F));
            test.assertTrue(loot.isEmpty() || loot.size() == 1 && loot.get(0).is(ModItems.NET_FENCE.get())
                    && loot.get(0).getCount() == 1, "Explosion loot may only contain one net fence");
            survived += loot.size();
        }
        test.assertTrue(survived > 0 && survived < 48, "Explosion loot must apply survival chance");

        player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        try {
            var stack = place(test, player, relative, 2);
            test.assertTrue(stack.getCount() == 2, "Creative placement must preserve its stack");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            test.assertTrue(player.gameMode.destroyBlock(pos) && drops(test, pos).isEmpty(),
                    "Creative breaking must produce no items");
        } finally {
            player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        }
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void netFenceRecipeAndCreativeTab(GameTestHelper test) {
        var level = test.getLevel();
        var menu = new CraftingMenu(0, test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL).getInventory());
        var grid = new TransientCraftingContainer(menu, 3, 3);
        for (int slot = 0; slot < 9; slot++) {
            grid.setItem(slot, new ItemStack(slot % 2 == 0 ? Items.KELP : Items.STRING));
        }
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow();
        var result = recipe.value().assemble(grid.asCraftInput(), level.registryAccess());
        test.assertTrue(recipe.id().equals(SeaPlatinumGameTests.id("net_fence"))
                        && result.is(ModItems.NET_FENCE.get()) && result.getCount() == 16 && result.getMaxStackSize() == 64,
                "The kelp/string checkerboard must craft 16 net fences that stack to 64");
        grid.setItem(4, new ItemStack(Items.DRIED_KELP));
        test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "The recipe must require raw kelp");
        grid.setItem(4, new ItemStack(Items.STRING));
        test.assertTrue(!recipe.value().matches(grid.asCraftInput(), level), "The recipe must match the exact ingredient locations");

        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, level.registryAccess());
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.BUILDING_BLOCKS);
        test.assertTrue(tab.getDisplayItems().stream().filter(stack -> stack.is(ModItems.NET_FENCE.get())).count() == 1,
                "Building Blocks must contain one net fence entry");
        test.succeed();
    }

    private static ItemStack place(GameTestHelper test, FakePlayer player, BlockPos relative, int count) {
        test.setBlock(relative.below(), Blocks.STONE);
        BlockPos support = test.absolutePos(relative.below());
        var stack = new ItemStack(ModItems.NET_FENCE.get(), count);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, 0.5, 0), Direction.UP, support, false);
        test.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "The net fence item must be placeable");
        test.assertBlockPresent(ModBlocks.NET_FENCE.get(), relative);
        return stack;
    }

    private static void placeIfMissing(GameTestHelper test, FakePlayer player, BlockPos pos) {
        if (test.getBlockState(pos).isAir()) {
            place(test, player, pos, 2);
        }
    }

    private static List<ItemEntity> drops(GameTestHelper test, BlockPos pos) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1));
    }
}
