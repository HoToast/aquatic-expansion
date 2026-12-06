package aquaticexpansion.gametest;

import net.minecraft.core.component.DataComponents;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CookedTropicalFishGameTest {
    private static final String TEMPLATE = "sea_urchin_contact";

    @GameTest(template = TEMPLATE)
    public static void cookedTropicalFishAppliesFoodAndAppearsInCreative(GameTestHelper test) {
        var level = test.getLevel();
        var item = ModItems.COOKED_TROPICAL_FISH.get();
        var itemId = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "cooked_tropical_fish");
        var stack = new ItemStack(item, 2);
        var properties = new ItemStack(item).get(DataComponents.FOOD);
        test.assertTrue(BuiltInRegistries.ITEM.get(itemId) == item && stack.getMaxStackSize() == 64
                        && properties.nutrition() == 4 && Math.abs(properties.saturation() - 4.8F) < 0.0001F
                        && properties.effects().isEmpty() && stack.getUseAnimation() == UseAnim.EAT,
                "Wrong registration, stack size or food properties");
        test.assertTrue(new ItemStack(Items.TROPICAL_FISH).get(DataComponents.FOOD).nutrition() == 1,
                "Vanilla raw tropical fish should remain unchanged");

        var diner = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var food = diner.getFoodData();
        diner.setItemInHand(InteractionHand.MAIN_HAND, stack);
        food.setFoodLevel(20);
        test.assertTrue(!stack.use(level, diner, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "Cooked tropical fish should require hunger");
        food.setFoodLevel(5);
        food.setSaturation(0);
        test.assertTrue(stack.use(level, diner, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "A hungry player could not start eating");
        stack.finishUsingItem(level, diner);
        test.assertTrue(food.getFoodLevel() == 9 && Math.abs(food.getSaturationLevel() - 4.8F) < 0.0001F
                        && stack.getCount() == 1 && diner.getActiveEffects().isEmpty(),
                "Eating should consume one fish and restore 4 food and 4.8 saturation without effects");
        food.setFoodLevel(18);
        food.setSaturation(17);
        stack.finishUsingItem(level, diner);
        test.assertTrue(food.getFoodLevel() == 20 && food.getSaturationLevel() == 20 && stack.isEmpty(),
                "Hunger and saturation must respect vanilla limits");

        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, level.registryAccess());
        var foodTab = BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.FOOD_AND_DRINKS);
        test.assertTrue(foodTab.getDisplayItems().stream().filter(display -> display.is(item)).count() == 1,
                "Expected exactly one cooked tropical fish in the Food and Drinks tab");
        var server = level.getServer();
        var command = server.getCommands().getDispatcher().parse("give @s " + itemId,
                server.createCommandSourceStack());
        test.assertTrue(!command.getReader().canRead() && command.getContext().getCommand() != null,
                "The give command did not resolve the new item ID");
        test.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "tropical_fish_cooking", timeoutTicks = 640)
    public static void oneRawTropicalFishCooksInEachVanillaBlock(GameTestHelper test) {
        var furnacePos = new BlockPos(3, 2, 4);
        var smokerPos = new BlockPos(6, 2, 4);
        var campfirePos = new BlockPos(9, 2, 4);
        test.setBlock(furnacePos, Blocks.FURNACE);
        test.setBlock(smokerPos, Blocks.SMOKER);
        // Retain the ejected item until the count, even when it slides off the campfire.
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                test.setBlock(campfirePos.offset(dx, -1, dz), Blocks.STONE);
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    test.setBlock(campfirePos.offset(dx, 0, dz), Blocks.GLASS);
                    test.setBlock(campfirePos.offset(dx, 1, dz), Blocks.GLASS);
                } else {
                    test.setBlock(campfirePos.offset(dx, 0, dz), Blocks.AIR);
                    test.setBlock(campfirePos.offset(dx, 1, dz), Blocks.AIR);
                }
            }
        }
        test.setBlock(campfirePos, Blocks.CAMPFIRE);
        var furnace = loadFurnace(test, furnacePos);
        var smoker = loadFurnace(test, smokerPos);
        var campfire = (CampfireBlockEntity) test.getBlockEntity(campfirePos);
        var raw = new ItemStack(Items.TROPICAL_FISH);

        checkRecipe(test, "from_smelting", 200);
        checkRecipe(test, "from_smoking", 100);
        var recipe = campfire.getCookableRecipe(raw).orElseThrow();
        checkRecipe(test, "from_campfire", 600);
        test.assertTrue(campfire.placeFood(null, raw, recipe.value().getCookingTime()) && raw.isEmpty(),
                "Campfire did not accept and consume one raw tropical fish");

        test.runAtTickTime(205, () -> {
            for (var cooker : List.of(furnace, smoker)) {
                var output = cooker.getItem(2);
                test.assertTrue(cooker.getItem(0).isEmpty() && output.is(ModItems.COOKED_TROPICAL_FISH.get())
                                && output.getCount() == 1,
                        "Furnace or smoker did not turn one raw tropical fish into one cooked fish");
            }
        });
        test.runAtTickTime(610, () -> {
            var drops = test.getLevel().getEntitiesOfClass(ItemEntity.class,
                    new AABB(test.absolutePos(campfirePos)).inflate(2));
            int cooked = drops.stream().map(ItemEntity::getItem)
                    .filter(output -> output.is(ModItems.COOKED_TROPICAL_FISH.get()))
                    .mapToInt(ItemStack::getCount).sum();
            test.assertTrue(cooked == 1 && campfire.getItems().stream().allMatch(ItemStack::isEmpty),
                    "Expected one cooked tropical fish and an empty campfire, found " + cooked
                            + " cooked fish, drops " + drops + ", slots " + campfire.getItems());
            test.succeed();
        });
    }

    private static AbstractFurnaceBlockEntity loadFurnace(GameTestHelper test, BlockPos pos) {
        var furnace = (AbstractFurnaceBlockEntity) test.getBlockEntity(pos);
        furnace.setItem(0, new ItemStack(Items.TROPICAL_FISH));
        furnace.setItem(1, new ItemStack(Items.COAL));
        return furnace;
    }

    private static void checkRecipe(GameTestHelper test, String suffix, int ticks) {
        var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "cooked_tropical_fish_" + suffix);
        var level = test.getLevel();
        var recipe = (AbstractCookingRecipe) level.getRecipeManager().byKey(id).orElseThrow().value();
        var advancementId = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, "recipes/food/" + id.getPath());
        var advancement = level.getServer().getAdvancements().get(advancementId);
        test.assertTrue(recipe.getCookingTime() == ticks && recipe.getExperience() == 0.35F
                        && advancement != null && advancement.value().criteria().containsKey("has_tropical_fish")
                        && advancement.value().rewards().recipes().equals(List.of(id)),
                "Wrong vanilla timing, XP or recipe-book unlock for " + id);
    }
}
