package aquaticexpansion.gametest;

import aquaticexpansion.AquaticExpansion;
import aquaticexpansion.config.WaterAmbientCapConfig;
import aquaticexpansion.registry.ModEffects;
import aquaticexpansion.registry.ModItems;
import aquaticexpansion.registry.ModPotions;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(AquaticExpansion.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReleaseIntegrationGameTests {
    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void waterAmbientCapConfiguration(GameTestHelper test) {
        try (var config = new WaterAmbientSpawnGameTest.SpawnConfigScope()) {
            config.setCap(true, WaterAmbientSpawnGameTest.defaultCap());
            test.assertTrue(MobCategory.WATER_AMBIENT.getMaxInstancesPerChunk() == 50,
                    "WATER_AMBIENT must use the default cap of 50");
            test.assertTrue(MobCategory.WATER_CREATURE.getMaxInstancesPerChunk() == 5
                    && MobCategory.UNDERGROUND_WATER_CREATURE.getMaxInstancesPerChunk() == 5
                    && MobCategory.AXOLOTLS.getMaxInstancesPerChunk() == 5
                    && MobCategory.CREATURE.getMaxInstancesPerChunk() == 10
                    && MobCategory.AMBIENT.getMaxInstancesPerChunk() == 15
                    && MobCategory.MONSTER.getMaxInstancesPerChunk() == 70
                    && MobCategory.MISC.getMaxInstancesPerChunk() == -1, "Other spawn categories must retain vanilla caps");
            test.assertTrue(WaterAmbientCapConfig.applyTo(27) == 27, "An altered original cap must be preserved");

            for (int configuredCap : List.of(32, 35, 42)) {
                config.setCap(true, configuredCap);
                test.assertTrue(MobCategory.WATER_AMBIENT.getMaxInstancesPerChunk() == configuredCap,
                        "An explicitly configured cap of " + configuredCap + " must still apply");
            }

            config.setCap(false, WaterAmbientSpawnGameTest.defaultCap());
            test.assertTrue(MobCategory.WATER_AMBIENT.getMaxInstancesPerChunk() == 20,
                    "Disabling the cap override must restore the vanilla cap");
        }
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void creativeTabContainsEveryAquaticPotionAndTippedArrow(GameTestHelper test) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.DEFAULT_FLAGS, false, test.getLevel().registryAccess());
        var tabId = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, AquaticExpansion.MOD_ID);
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(tabId);
        var forms = List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW);
        var stacks = tab.getDisplayItems().stream().filter(stack -> forms.contains(stack.getItem())).toList();
        var potions = ForgeRegistries.POTIONS.getEntries().stream()
                .filter(entry -> AquaticExpansion.MOD_ID.equals(entry.getKey().location().getNamespace()))
                .toList();

        test.assertTrue(stacks.size() == potions.size() * forms.size(), "Incorrect number of creative potion stacks");
        for (var potion : potions) {
            for (Item form : forms) {
                long count = stacks.stream()
                        .filter(stack -> stack.is(form) && PotionUtils.getPotion(stack) == potion.getValue())
                        .count();
                test.assertTrue(count == 1, "Expected one " + form + " for " + potion.getKey().location());
            }
        }
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void aquaticIngredientsBrewPotionFamilies(GameTestHelper test) {
        checkBrewing(test, ModItems.CUTTLEBONE.get(), ModPotions.RESISTANCE.get(),
                ModPotions.LONG_RESISTANCE.get(), ModPotions.STRONG_RESISTANCE.get(), 1800, 4800, 900);
        checkBrewing(test, ModItems.ANGLERFISH_LIVER.get(), ModPotions.HASTE.get(),
                ModPotions.LONG_HASTE.get(), ModPotions.STRONG_HASTE.get(), 3600, 9600, 1800);
        checkBrewing(test, ModItems.RAW_LIONFISH.get(), ModPotions.SPINES.get(),
                ModPotions.LONG_SPINES.get(), ModPotions.STRONG_SPINES.get(), 1800, 4800, 900);
        test.succeed();
    }

    private static void checkBrewing(GameTestHelper test, Item reagent, Potion base, Potion extended, Potion strong,
                                     int baseTicks, int extendedTicks, int strongTicks) {
        for (Item bottle : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) {
            checkBrew(test, bottle, Potions.AWKWARD, reagent, bottle, base, baseTicks, 0);
            checkBrew(test, bottle, base, Items.REDSTONE, bottle, extended, extendedTicks, 0);
            checkBrew(test, bottle, base, Items.GLOWSTONE_DUST, bottle, strong, strongTicks, 1);
        }
        checkBrew(test, Items.POTION, base, Items.GUNPOWDER, Items.SPLASH_POTION, base, baseTicks, 0);
        checkBrew(test, Items.SPLASH_POTION, base, Items.DRAGON_BREATH, Items.LINGERING_POTION, base, baseTicks, 0);
        for (Potion potion : List.of(base, extended, strong)) {
            var menu = new CraftingMenu(0, test.makeMockSurvivalPlayer().getInventory());
            var grid = new TransientCraftingContainer(menu, 3, 3);
            for (int slot = 0; slot < grid.getContainerSize(); slot++) {
                grid.setItem(slot, slot == 4 ? PotionUtils.setPotion(new ItemStack(Items.LINGERING_POTION), potion)
                        : new ItemStack(Items.ARROW));
            }
            var level = test.getLevel();
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
            ItemStack arrows = recipe.assemble(grid, level.registryAccess());
            test.assertTrue(arrows.is(Items.TIPPED_ARROW) && arrows.getCount() == 8
                    && PotionUtils.getPotion(arrows) == potion, "Tipped arrows lost their potion variant");
        }
    }

    private static void checkBrew(GameTestHelper test, Item inputBottle, Potion input, Item reagent, Item bottle,
                                  Potion expected, int duration, int amplifier) {
        ItemStack result = BrewingRecipeRegistry.getOutput(PotionUtils.setPotion(new ItemStack(inputBottle), input),
                new ItemStack(reagent));
        var effects = PotionUtils.getMobEffects(result);
        test.assertTrue(result.is(bottle) && PotionUtils.getPotion(result) == expected
                && effects.size() == 1 && effects.get(0).getDuration() == duration
                && effects.get(0).getAmplifier() == amplifier, "Incorrect brewing output for " + reagent + " / " + inputBottle);
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void aquaticFoodsApplyHungerSaturationAndEffects(GameTestHelper test) {
        var diner = test.makeMockSurvivalPlayer();
        var food = diner.getFoodData();
        food.setFoodLevel(5);
        food.setSaturation(0);
        new ItemStack(ModItems.RAW_LIONFISH.get()).finishUsingItem(test.getLevel(), diner);
        test.assertTrue(food.getFoodLevel() == 7 && Math.abs(food.getSaturationLevel() - 0.4F) < 0.001F,
                "Raw lionfish nutrition or saturation differs");
        var poison = diner.getEffect(MobEffects.POISON);
        var nausea = diner.getEffect(MobEffects.CONFUSION);
        test.assertTrue(poison != null && poison.getDuration() == 300 && poison.getAmplifier() == 0
                && nausea != null && nausea.getDuration() == 300 && nausea.getAmplifier() == 0,
                "Raw lionfish must apply 15 seconds of Poison I and Nausea I");

        food.setFoodLevel(5);
        food.setSaturation(0);
        new ItemStack(ModItems.COOKED_SEA_URCHIN.get()).finishUsingItem(test.getLevel(), diner);
        test.assertTrue(food.getFoodLevel() == 10 && Math.abs(food.getSaturationLevel() - 8.0F) < 0.001F,
                "Cooked sea urchin nutrition or saturation differs");
        var strength = diner.getEffect(MobEffects.DAMAGE_BOOST);
        test.assertTrue(strength != null && strength.getDuration() == 300 && strength.getAmplifier() == 0,
                "Cooked sea urchin must apply 15 seconds of Strength I");
        for (String retired : List.of("raw_king_crab_body", "cooked_king_crab_body")) {
            var id = ResourceLocation.fromNamespaceAndPath(AquaticExpansion.MOD_ID, retired);
            test.assertTrue(!BuiltInRegistries.ITEM.containsKey(id), "Retired crab body still registered: " + retired);
        }
        test.succeed();
    }

    @GameTest(template = SeaPlatinumGameTests.TEMPLATE)
    public static void spinesDoesNotRecurseAgainstAnotherHolder(GameTestHelper test) {
        var attacker = test.spawnWithNoFreeWill(EntityType.ZOMBIE, 2, 2, 2);
        var holder = test.spawnWithNoFreeWill(EntityType.ZOMBIE, 5, 2, 2);
        for (var zombie : List.of(attacker, holder)) {
            zombie.setNoGravity(true);
            zombie.addEffect(new MobEffectInstance(ModEffects.SPINES.get(), 100));
        }
        float attackHealth = attacker.getHealth();
        float holderHealth = holder.getHealth();
        test.runAtTickTime(2, () -> {
            test.assertTrue(holder.hurt(test.getLevel().damageSources().mobAttack(attacker), 4),
                    "Test melee attack did not hit");
            test.assertTrue(holder.getHealth() < holderHealth, "Test melee attack caused no damage");
        });
        test.runAtTickTime(4, () -> {
            test.assertTrue(attacker.getHealth() < attackHealth, "Melee did not trigger Spines");
            test.assertTrue(!attacker.hasEffect(MobEffects.POISON) && !attacker.hasEffect(MobEffects.CONFUSION),
                    "Spines applied a living-target debuff to an undead mob");
            float attackerAfter = attacker.getHealth();
            float holderAfter = holder.getHealth();
            test.runAtTickTime(18, () -> {
                test.assertTrue(attacker.getHealth() == attackerAfter && holder.getHealth() == holderAfter,
                        "The first Spines retaliation caused additional damage");
                test.succeed();
            });
        });
    }
}
